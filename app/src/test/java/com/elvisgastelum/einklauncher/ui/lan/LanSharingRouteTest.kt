package com.elvisgastelum.einklauncher.ui.lan

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.lan.LanFailure
import com.elvisgastelum.einklauncher.lan.LanNameStatus
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.lan.LanStopReason
import com.elvisgastelum.einklauncher.lan.WifiState
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.LocalLauncherGestureActions
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanSharingRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val fake = FakeLanSharing()
    private val dialog = FakePermissionDialog()
    private var backCalls = 0
    private var leftToRight = 0
    private var rightToLeft = 0
    private var view: android.view.View? = null
    private var shown by mutableStateOf(true)

    @After
    fun tearDown() = fake.close()

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(
                LocalLanSharing provides fake.deps,
                LocalActivityResultRegistryOwner provides dialog,
                LocalLauncherGestureActions provides LauncherGestureActions(
                    onSwipeLeftToRight = { leftToRight++ },
                    onSwipeRightToLeft = { rightToLeft++ },
                ),
            ) {
                EInkTheme {
                    view = LocalView.current
                    if (shown) LanSharingRoute(onBack = { backCalls++ })
                }
            }
        }
        compose.waitForIdle()
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun assertShown(vararg texts: String) = texts.forEach { compose.onNode(hasText(it)).assertIsDisplayed() }

    private fun assertNotShown(text: String) = assertFalse("\"$text\" is shown", exists(text))

    /** The text drawn inside the node tagged [tag] (its Text child; the tagged box itself carries none). */
    private fun textUnder(tag: String): List<String> = compose.onAllNodes(hasAnyAncestor(hasTestTag(tag)))
        .fetchSemanticsNodes()
        .filter { SemanticsProperties.Text in it.config }
        .flatMap { it.config[SemanticsProperties.Text] }
        .map { it.text }

    private fun tap(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    private fun answer(vararg granted: String) {
        compose.runOnIdle { dialog.answer(*granted) }
        compose.waitForIdle()
    }

    private fun dismiss() {
        compose.runOnIdle { dialog.dismiss() }
        compose.waitForIdle()
    }

    /** The owner has not ticked "don't ask again": Android would show its dialog again. */
    private fun androidWillAskAgain() {
        shadowOf(compose.activity.packageManager).setShouldShowRequestPermissionRationale(FINE, true)
    }

    private fun waitingForLocation() {
        fake.wifiNameAccess.asks = true
        fake.wifi.nameVisible = { fake.wifiNameAccess.allowed }
    }

    private val keepScreenOn get() = view!!.keepScreenOn

    private fun moveTo(state: Lifecycle.State) {
        compose.activityRule.scenario.moveToState(state)
        compose.waitForIdle()
    }

    /** Android's permission dialog is an activity over the launcher: it pauses the launcher. */
    private fun dialogCoversTheScreen() = moveTo(Lifecycle.State.STARTED)

    /** The owner answers, the result is delivered, then the launcher resumes: Android's order. */
    private fun dialogAnswers(vararg granted: String) {
        compose.runOnIdle { dialog.answer(*granted) }
        compose.waitForIdle()
        moveTo(Lifecycle.State.RESUMED)
    }

    private fun startSharing() {
        show()
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
    }

    private fun swipeSideways(leftToRight: Boolean) {
        compose.onNodeWithTag(LAN_SHARING_TAG).performTouchInput {
            val y = height / 2f
            val from = if (leftToRight) width * 0.2f else width * 0.8f
            val to = if (leftToRight) width * 0.8f else width * 0.2f
            swipe(Offset(from, y), Offset(to, y), durationMillis = 200)
        }
        compose.waitForIdle()
    }

    @Test
    fun needsAccessScreenShowsItsTextAndStartsNothing() {
        fake.access = false
        show()
        assertShown(
            "LAN sharing",
            "Back",
            "To show your files to a computer, the launcher needs All files access.",
            "Android opens a page with one switch. Turn it on, then come back.",
            "Allow access",
        )
        assertNotShown("This phone has no All files access page to open.")
        assertEquals(0, fake.server.starts)
        assertFalse(keepScreenOn)
    }

    @Test
    fun allowAccessOpensTheAccessPageOnce() {
        fake.access = false
        show()
        tap("Allow access")
        assertEquals(1, fake.accessPagesOpened)
        assertNotShown("This phone has no All files access page to open.")
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun allowAccessShowsALineWhenThePageIsUnavailable() {
        fake.access = false
        fake.accessPageAvailable = false
        show()
        tap("Allow access")
        assertEquals(1, fake.accessPagesOpened)
        assertShown("This phone has no All files access page to open.")
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun turningAccessOnInAndroidAndComingBackShowsReady() {
        fake.access = false
        show()
        fake.access = true
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        assertShown("Start sharing")
        assertNotShown("Allow access")
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun readyScreenShowsTheWifiNameAndHasNotStarted() {
        show()
        assertShown(
            "Share this phone's storage with a computer on the same Wi-Fi.",
            "WI-FI",
            "Home-5G",
            "Nothing listens on the network until you tap Start sharing.",
            "Start sharing",
        )
        assertEquals(0, fake.server.starts)
        assertFalse(fake.server.isRunning)
        assertFalse(keepScreenOn)
    }

    @Test
    fun readyScreenShowsConnectedWhenTheWifiNameIsHidden() {
        fake.wifi.flow.value = WifiState(null, setOf(FakeLanServer.HOST))
        show()
        assertShown("WI-FI", "Connected", "Start sharing")
        assertNotShown("Home-5G")
    }

    @Test
    fun startSharingShowsTheAddressAndPinAndLetsTheScreenSleep() {
        startSharing()
        assertShown(
            "ON YOUR COMPUTER, OPEN",
            "Sharing keeps running when the phone locks or you leave this screen.",
            "It stops when you tap Stop sharing, or after 30 minutes with no computer connected.",
            "Stop sharing",
        )
        assertNotShown("The screen stays on while sharing. Leaving this screen stops sharing.")
        compose.onNodeWithTag(LAN_ADDRESS_TAG).assertIsDisplayed()
        assertEquals(
            listOf("http://192.168.1.5:8080"),
            textUnder(LAN_ADDRESS_TAG),
        )
        val pin = compose.onNodeWithTag(LAN_PIN_TAG).fetchSemanticsNode().config
        assertEquals(listOf("482 913"), textUnder(LAN_PIN_TAG))
        assertEquals(listOf("PIN 4 8 2 9 1 3"), pin[SemanticsProperties.ContentDescription])
        assertNotShown("Start sharing")
        assertEquals(1, fake.server.starts)
        assertTrue(fake.server.isRunning)
        assertFalse(keepScreenOn)
        assertEquals(1, fake.keeps)
    }

    @Test
    fun readyScreenShowsTheNameSharingWillAnnounce() {
        fake.lanName.value = "my-phone"
        show()
        assertShown("NAME", "my-phone.local")
    }

    @Test
    fun anAnnouncedNameIsShownWithTheIpAddressUnderIt() {
        fake.server.nextStart = {
            FakeLanServer.running().copy(localHost = "hibreak.local", nameStatus = LanNameStatus.Announced)
        }
        startSharing()
        assertEquals(listOf("http://hibreak.local:8080"), textUnder(LAN_ADDRESS_TAG))
        assertShown("or http://192.168.1.5:8080")
    }

    @Test
    fun aNameAnotherDeviceUsesLeavesTheIpAddressAndSaysWhy() {
        fake.server.nextStart = {
            FakeLanServer.running().copy(localHost = "hibreak.local", nameStatus = LanNameStatus.InUse)
        }
        startSharing()
        assertEquals(listOf("http://192.168.1.5:8080"), textUnder(LAN_ADDRESS_TAG))
        assertShown("Another device on this Wi-Fi already uses hibreak.local. You can change the name in Settings.")
        assertNotShown("or http://192.168.1.5:8080")
    }

    @Test
    fun port80ShowsTheAddressWithoutAPort() {
        fake.server.nextStart = { FakeLanServer.running(port = 80) }
        startSharing()
        assertEquals(
            listOf("http://192.168.1.5"),
            textUnder(LAN_ADDRESS_TAG),
        )
    }

    @Test
    fun stopSharingReturnsToReady() {
        startSharing()
        fake.settle()
        tap("Stop sharing")
        assertShown("Start sharing", "Home-5G")
        assertFalse(fake.server.isRunning)
        assertEquals(1, fake.server.starts)
        assertFalse(keepScreenOn)
        assertNull(fake.controller.stopReason.value)
        assertNotShown("Sharing stopped after 30 minutes with no computer connected.")
    }

    @Test
    fun aDoubleTapDoesNotStopSharingRightAfterItStarted() {
        startSharing()
        tap("Stop sharing")
        assertShown("Stop sharing")
        assertTrue(fake.server.isRunning)
        assertEquals(1, fake.server.starts)
        assertEquals(0, fake.server.stops)
    }

    /** The Sharing screen appears 400 ms after Start; a Stop tap 500 ms after Start is deliberate, not a double tap. */
    @Test
    fun aStopTapHalfASecondAfterStartStopsSharingEvenWhenTheStartWasSlow() {
        show()
        fake.server.nextStart = {
            fake.clock += 400
            FakeLanServer.running()
        }
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()

        fake.clock = LAN_BUTTON_SETTLE_MILLIS
        tap("Stop sharing")

        assertShown("Start sharing")
        assertFalse(fake.server.isRunning)
        assertEquals(1, fake.server.stops)
        assertFalse(keepScreenOn)
    }

    @Test
    fun aDoubleTapOnStopSharingDoesNotStartItAgain() {
        startSharing()
        fake.settle()
        tap("Stop sharing")
        tap("Start sharing")

        assertShown("Start sharing")
        assertFalse(fake.server.isRunning)
        assertEquals(1, fake.server.starts)
    }

    /** Only the second tap of a double tap is dropped: the screen changing by itself drops nothing. */
    @Test
    fun startRightAfterTheWifiComesBackStartsSharing() {
        fake.wifi.flow.value = null
        show()
        assertShown("Open Wi-Fi settings")

        fake.wifi.flow.value = FakeLanSharing.HOME_WIFI
        compose.waitForIdle()
        tap("Start sharing")

        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertTrue(fake.server.isRunning)
    }

    @Test
    fun backActionCallsOnBack() {
        show()
        tap("Back")
        assertEquals(1, backCalls)
    }

    @Test
    fun systemBackCallsOnBack() {
        show()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, backCalls)
    }

    @Test
    fun leavingTheScreenKeepsSharing() {
        startSharing()
        val stops = fake.server.stops
        shown = false
        compose.waitForIdle()
        assertTrue(fake.server.isRunning)
        assertEquals(stops, fake.server.stops)
    }

    @Test
    fun comingBackShowsTheSameAddressAndPin() {
        startSharing()
        shown = false
        compose.waitForIdle()
        shown = true
        compose.waitForIdle()
        assertEquals(listOf("http://192.168.1.5:8080"), textUnder(LAN_ADDRESS_TAG))
        assertEquals(listOf("482 913"), textUnder(LAN_PIN_TAG))
        assertEquals(1, fake.server.starts)
    }

    @Test
    fun theLauncherGoingToTheBackgroundKeepsSharing() {
        startSharing()
        moveTo(Lifecycle.State.CREATED)
        assertTrue(fake.server.isRunning)
        moveTo(Lifecycle.State.RESUMED)
        assertTrue(fake.server.isRunning)
        assertNull(fake.controller.stopReason.value)
        assertEquals(listOf("http://192.168.1.5:8080"), textUnder(LAN_ADDRESS_TAG))
        assertEquals(listOf("482 913"), textUnder(LAN_PIN_TAG))
        assertEquals(1, fake.server.starts)
    }

    @Test
    fun goingToTheBackgroundNeverAsksTheServerToStop() {
        startSharing()
        moveTo(Lifecycle.State.CREATED)

        assertEquals(0, fake.server.stops)
        assertNull(fake.controller.stopReason.value)
    }

    /** A see-through app or an assistant over the launcher only pauses it; sharing goes on. */
    @Test
    fun anotherAppOverTheLauncherKeepsSharing() {
        startSharing()
        moveTo(Lifecycle.State.STARTED)
        assertTrue(fake.server.isRunning)

        moveTo(Lifecycle.State.RESUMED)
        assertTrue(fake.server.isRunning)
        assertEquals(1, fake.server.starts)
        assertEquals(0, fake.server.stops)
    }

    @Test
    fun aSidewaysSwipeLeftToRightKeepsSharingAndRunsItsSavedAction() {
        startSharing()
        swipeSideways(leftToRight = true)
        assertTrue(fake.server.isRunning)
        assertEquals(1, leftToRight)
        assertEquals(0, rightToLeft)
    }

    @Test
    fun aSidewaysSwipeRightToLeftKeepsSharingAndRunsItsSavedAction() {
        startSharing()
        swipeSideways(leftToRight = false)
        assertTrue(fake.server.isRunning)
        assertEquals(0, leftToRight)
        assertEquals(1, rightToLeft)
    }

    @Test
    fun aServiceAndroidRefusesStopsSharingAndSaysSo() {
        fake.keepSucceeds = false
        show()
        tap("Start sharing")
        assertFalse(fake.server.isRunning)
        assertShown("Start sharing", "Sharing stopped after an error. Try again.")
    }

    @Test
    fun anIdleStopShowsWhy() {
        startSharing()
        fake.controller.stopBecause(LanStopReason.Idle)
        compose.waitForIdle()
        assertFalse(fake.server.isRunning)
        assertShown("Start sharing", "Sharing stopped after 30 minutes with no computer connected.")
    }

    @Test
    fun wifiLostWhileSharingShowsNoWifiAndStops() {
        startSharing()
        fake.wifi.flow.value = null
        compose.waitForIdle()
        assertShown(
            "Connect to Wi-Fi to share. Mobile data is never used.",
            "Sharing stopped because the phone left Wi-Fi.",
            "Open Wi-Fi settings",
        )
        assertNotShown("Stop sharing")
        assertFalse(fake.server.isRunning)
        assertFalse(keepScreenOn)
    }

    @Test
    fun openWifiSettingsOpensThePageOnce() {
        fake.wifi.flow.value = null
        show()
        assertShown("Open Wi-Fi settings")
        tap("Open Wi-Fi settings")
        assertEquals(1, fake.wifiPagesOpened)
        assertNotShown("This phone has no Wi-Fi settings page to open.")
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun openWifiSettingsShowsALineWhenThePageIsUnavailable() {
        fake.wifi.flow.value = null
        fake.wifiPageAvailable = false
        show()
        tap("Open Wi-Fi settings")
        assertEquals(1, fake.wifiPagesOpened)
        assertShown("This phone has no Wi-Fi settings page to open.")
    }

    @Test
    fun wifiChangedWhileSharingShowsReadyWithTheReasonAndStops() {
        startSharing()
        fake.wifi.flow.value = WifiState("Office", setOf("10.0.0.2"))
        compose.waitForIdle()
        assertShown(
            "Sharing stopped because the phone moved to another Wi-Fi network.",
            "Office",
            "Start sharing",
        )
        assertFalse(fake.server.isRunning)
        assertFalse(keepScreenOn)
    }

    @Test
    fun aNewPinFromTheServerIsShown() {
        startSharing()
        fake.server.state.value = FakeLanServer.running(pin = "105726")
        compose.waitForIdle()
        assertEquals(
            listOf("105 726"),
            textUnder(LAN_PIN_TAG),
        )
        assertEquals(
            listOf("PIN 1 0 5 7 2 6"),
            compose.onNodeWithTag(LAN_PIN_TAG).fetchSemanticsNode().config[SemanticsProperties.ContentDescription],
        )
        assertTrue(fake.server.isRunning)
    }

    @Test
    fun noFreePortShowsReadyWithTheReason() {
        fake.server.nextStart = { LanServerState.Stopped(LanFailure.PortUnavailable) }
        show()
        tap("Start sharing")
        assertShown("Sharing could not start because no port was free. Try again.", "Start sharing")
        assertEquals(1, fake.server.starts)
        assertFalse(fake.server.isRunning)
        assertFalse(keepScreenOn)
    }

    @Test
    fun tooManyWrongPinsStopsSharingAndShowsWhy() {
        startSharing()

        // The server stops by itself at the 15th wrong PIN.
        fake.server.state.value = LanServerState.Stopped(LanFailure.TooManyWrongPins)

        assertShown("Sharing stopped after too many wrong PINs. Start again for a new PIN.", "Start sharing")
        assertFalse(keepScreenOn)
    }

    @Test
    fun accessTurnedOffWhileSharingShowsNeedsAccessAndStops() {
        startSharing()
        fake.access = false
        moveTo(Lifecycle.State.STARTED)
        moveTo(Lifecycle.State.RESUMED)
        assertShown("Allow access")
        assertFalse(fake.server.isRunning)
        assertFalse(keepScreenOn)
    }

    @Test
    fun startingAfterAccessWasTurnedOffStartsNothingAndShowsNeedsAccess() {
        show()
        fake.access = false
        tap("Start sharing")
        assertShown("Allow access")
        assertEquals(0, fake.server.starts)
        assertFalse(fake.server.isRunning)
    }

    @Test
    fun openingAsksForLocationOnceWithAndroidsOwnDialog() {
        waitingForLocation()
        show()
        assertEquals(listOf(listOf("android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION")), dialog.requests)
        assertShown("WI-FI", "Connected", "Start sharing")
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        assertEquals(1, dialog.requests.size)

        dialogCoversTheScreen()
        dialogAnswers()

        // Access going off and coming back re-runs the effect: it still asks once per visit.
        fake.access = false
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        assertShown("Allow access")
        fake.access = true
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        assertShown("Start sharing")
        assertEquals(1, dialog.requests.size)
    }

    @Test
    fun startTappedBeforeTheDialogCoversTheScreenStartsNothing() {
        waitingForLocation()
        show()
        tap("Start sharing")
        assertEquals(0, fake.server.starts)
        assertTrue(compose.onAllNodes(hasTestTag(LAN_PIN_TAG)).fetchSemanticsNodes().isEmpty())

        dialogCoversTheScreen()
        dialogAnswers()
        assertShown("Start sharing")

        fake.settle()
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertEquals(1, fake.server.starts)
    }

    @Test
    fun startWorksAgainAfterTheNextResumeEvenWithoutAnAnswer() {
        waitingForLocation()
        show()
        dialogCoversTheScreen()
        moveTo(Lifecycle.State.RESUMED)
        fake.settle()
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertEquals(1, fake.server.starts)
    }

    @Test
    fun onlyTheReadyScreensWatchAsksForTheWifiName() {
        show()
        assertTrue(fake.wifi.watches.isNotEmpty())
        assertTrue(fake.wifi.watches.all { it })
        val before = fake.wifi.watches.size

        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        val during = fake.wifi.watches.drop(before)
        assertTrue(during.isNotEmpty())
        assertTrue(during.none { it })

        fake.settle()
        tap("Stop sharing")
        assertTrue(fake.wifi.watches.last())
        assertShown("Home-5G")
    }

    @Test
    fun grantingShowsTheWifiNameWithoutLeavingTheScreen() {
        waitingForLocation()
        show()
        assertShown("Connected")
        fake.wifiNameAccess.allowed = true
        answer(FINE, COARSE)
        assertShown("Home-5G")
        assertNotShown("Connected")
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun refusingKeepsConnectedAndStartSharingWorksAtOnce() {
        waitingForLocation()
        show()
        answer()
        assertShown("WI-FI", "Connected")
        assertEquals(1, fake.wifiNameAccess.answers.size)
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertEquals(1, fake.server.starts)
    }

    @Test
    fun aRefusalAndroidWillAskAgainForIsPassedOn() {
        waitingForLocation()
        androidWillAskAgain()
        show()
        answer()
        assertEquals(listOf(true), fake.wifiNameAccess.answers)
    }

    @Test
    fun aRefusalAndroidWillNotAskAgainForIsPassedOn() {
        waitingForLocation()
        show()
        answer()
        assertEquals(listOf(false), fake.wifiNameAccess.answers)
    }

    @Test
    fun theDialogsPauseShowsNoStopReasonAndStartWorksRightAfterIt() {
        waitingForLocation()
        show()
        assertEquals(1, dialog.requests.size)
        dialogCoversTheScreen()
        assertEquals(0, fake.server.starts)
        dialogAnswers()
        assertNull(fake.controller.stopReason.value)
        assertShown("Connected")
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertEquals(1, fake.server.starts)
    }

    @Test
    fun grantingThroughTheDialogInAndroidsOrderShowsTheName() {
        waitingForLocation()
        show()
        dialogCoversTheScreen()
        fake.wifiNameAccess.allowed = true
        dialogAnswers(FINE, COARSE)
        assertShown("Home-5G")
        assertNotShown("Connected")
        assertNull(fake.controller.stopReason.value)
        assertEquals(1, dialog.requests.size)
    }

    @Test
    fun noDialogWhenLocationIsAlreadyAllowed() {
        fake.wifiNameAccess.asks = true
        fake.wifiNameAccess.allowed = true
        fake.wifi.nameVisible = { fake.wifiNameAccess.allowed }
        show()
        assertTrue(dialog.requests.isEmpty())
        assertShown("Home-5G")
    }

    @Test
    fun noDialogWhenAndroidNoLongerAsks() {
        fake.wifiNameAccess.asks = false
        fake.wifi.nameVisible = { fake.wifiNameAccess.allowed }
        show()
        assertTrue(dialog.requests.isEmpty())
        assertShown("Connected")
    }

    /** Checklist 15.28: location allowed in Android's settings while the screen stays open shows the name on return. */
    @Test
    fun allowingLocationInAndroidsSettingsAndComingBackShowsTheName() {
        fake.wifi.nameVisible = { fake.wifiNameAccess.allowed }
        show()
        assertShown("Connected")
        moveTo(Lifecycle.State.CREATED)
        fake.wifiNameAccess.allowed = true
        moveTo(Lifecycle.State.RESUMED)
        assertShown("Home-5G")
        assertNotShown("Connected")
        assertTrue(dialog.requests.isEmpty())
    }

    @Test
    fun noDialogOnTheAllFilesAccessScreenButAskedOnceAccessIsOn() {
        fake.access = false
        fake.wifiNameAccess.asks = true
        show()
        assertTrue(dialog.requests.isEmpty())
        fake.access = true
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        assertEquals(1, dialog.requests.size)
        assertShown("Start sharing")
    }

    /** Location is off or the name is hidden: Android returns `<unknown ssid>` although the access is allowed. */
    @Test
    fun allowedButNoNameFromAndroidKeepsConnected() {
        fake.wifiNameAccess.allowed = true
        fake.wifiNameAccess.asks = true
        fake.wifi.flow.value = WifiState(null, setOf(FakeLanServer.HOST))
        show()
        assertShown("Connected", "Start sharing")
        assertTrue(dialog.requests.isEmpty())
    }

    @Test
    fun startAsksForNotificationsOnceThenStartsWhenRefused() {
        fake.notificationAccess.asks = true
        show()
        tap("Start sharing")
        assertEquals(listOf(listOf(NOTIFICATIONS)), dialog.requests)
        assertEquals(0, fake.server.starts)

        answer()
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertTrue(fake.server.isRunning)
        assertEquals(1, fake.server.starts)
        assertEquals(1, fake.keeps)
        assertEquals(1, fake.notificationAccess.answers.size)
        assertEquals(1, dialog.requests.size)
    }

    @Test
    fun startStartsWhenNotificationsAreAllowedInTheDialog() {
        fake.notificationAccess.asks = true
        show()
        tap("Start sharing")
        assertEquals(0, fake.server.starts)

        fake.notificationAccess.allowed = true
        answer(NOTIFICATIONS)
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertTrue(fake.server.isRunning)
        assertEquals(1, fake.keeps)
    }

    @Test
    fun noNotificationDialogWhenNotificationsAreAllowed() {
        fake.notificationAccess.asks = false
        show()
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertTrue(dialog.requests.isEmpty())
        assertEquals(1, fake.server.starts)
    }

    @Test
    fun startIsIgnoredWhileTheNotificationDialogIsOpen() {
        fake.notificationAccess.asks = true
        show()
        tap("Start sharing")
        assertEquals(1, dialog.requests.size)

        fake.settle()
        tap("Start sharing")
        assertEquals(1, dialog.requests.size)
        assertEquals(0, fake.server.starts)
        assertFalse(fake.server.isRunning)
    }

    /** Android 17 or later before local network access is allowed, while Android may still ask for it. */
    private fun waitingForLocalNetwork() {
        fake.localNetworkAccess.allowed = false
        fake.localNetworkAccess.asks = true
    }

    @Test
    fun readyGivesTheReasonForLocalNetworkAccessBeforeStart() {
        waitingForLocalNetwork()
        show()
        assertShown(REASON_LINE, "Start sharing")
        assertTrue(dialog.requests.isEmpty())
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun startAsksForLocalNetworkAccessAndStartsOnlyOnceItIsAllowed() {
        waitingForLocalNetwork()
        show()
        tap("Start sharing")
        assertEquals(listOf(listOf(LOCAL_NETWORK)), dialog.requests)
        assertEquals(0, fake.server.starts)
        assertEquals(0, fake.keeps)

        fake.localNetworkAccess.allowed = true
        answer(LOCAL_NETWORK)
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertEquals(1, fake.server.starts)
        assertEquals(1, fake.keeps)
        // Allowed: there is no refusal to remember.
        assertTrue(fake.localNetworkAccess.answers.isEmpty())
        assertEquals(1, dialog.requests.size)
    }

    @Test
    fun localNetworkAndNotificationsAreAskedInOneDialogLocalNetworkFirst() {
        waitingForLocalNetwork()
        fake.notificationAccess.asks = true
        show()
        tap("Start sharing")
        assertEquals(listOf(listOf(LOCAL_NETWORK, NOTIFICATIONS)), dialog.requests)
        assertEquals(0, fake.server.starts)

        // Notifications refused: sharing starts all the same.
        fake.localNetworkAccess.allowed = true
        answer(LOCAL_NETWORK)
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertEquals(1, fake.server.starts)
        assertTrue(fake.localNetworkAccess.answers.isEmpty())
        assertEquals(1, fake.notificationAccess.answers.size)
    }

    @Test
    fun startIsIgnoredWhileTheLocalNetworkDialogIsOpen() {
        waitingForLocalNetwork()
        show()
        tap("Start sharing")
        fake.settle()
        tap("Start sharing")
        assertEquals(1, dialog.requests.size)
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun refusingLocalNetworkAccessStartsNothingAndOffersAndroidsSettings() {
        waitingForLocalNetwork()
        show()
        tap("Start sharing")
        answer()
        // Android will not ask again (no rationale): the refusal is passed on.
        assertEquals(listOf(false), fake.localNetworkAccess.answers)
        assertShown(LOCAL_NETWORK_REFUSED, LOCAL_NETWORK_SETTINGS_NOTE, "Open settings")
        assertNotShown("Start sharing")
        assertEquals(0, fake.server.starts)
        assertEquals(0, fake.keeps)
        assertFalse(fake.server.isRunning)

        tap("Open settings")
        assertEquals(1, fake.appSettingsOpened)
        assertEquals(0, fake.server.starts)
        assertNotShown("This phone has no settings page to open.")
    }

    @Test
    fun aDismissedLocalNetworkDialogRefusesNothingAndStartAsksAgain() {
        waitingForLocalNetwork()
        show()
        tap("Start sharing")
        // Home, or the activity recreated, before an answer: Android recorded no refusal, so none is shown.
        dismiss()
        assertTrue(fake.localNetworkAccess.answers.isEmpty())
        assertNotShown(LOCAL_NETWORK_REFUSED)
        assertShown(REASON_LINE, "Start sharing")
        assertEquals(0, fake.server.starts)

        fake.settle()
        tap("Start sharing")
        assertEquals(2, dialog.requests.size)
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun aLocalNetworkRefusalAndroidWillAskAgainForIsPassedOn() {
        shadowOf(compose.activity.packageManager).setShouldShowRequestPermissionRationale(LOCAL_NETWORK, true)
        waitingForLocalNetwork()
        show()
        tap("Start sharing")
        answer()
        assertEquals(listOf(true), fake.localNetworkAccess.answers)
        assertShown(LOCAL_NETWORK_REFUSED, "Open settings")
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun refusingLocalNetworkAccessWhileAllowingNotificationsStillStartsNothing() {
        waitingForLocalNetwork()
        fake.notificationAccess.asks = true
        show()
        tap("Start sharing")
        fake.notificationAccess.allowed = true
        answer(NOTIFICATIONS)
        assertShown(LOCAL_NETWORK_REFUSED, "Open settings")
        assertEquals(0, fake.server.starts)
        assertEquals(0, fake.keeps)
    }

    @Test
    fun whenAndroidNoLongerAsksStartShowsTheRefusedStateWithoutADialog() {
        fake.localNetworkAccess.allowed = false
        fake.localNetworkAccess.asks = false
        fake.notificationAccess.asks = true
        show()
        tap("Start sharing")
        assertTrue(dialog.requests.isEmpty())
        assertShown(LOCAL_NETWORK_REFUSED, "Open settings")
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun openSettingsShowsALineWhenThePageIsUnavailable() {
        waitingForLocalNetwork()
        fake.appSettingsAvailable = false
        show()
        tap("Start sharing")
        answer()
        tap("Open settings")
        assertShown("This phone has no settings page to open.")
        assertEquals(0, fake.server.starts)
    }

    @Test
    fun allowingInAndroidsSettingsAndComingBackShowsReadyWithoutStarting() {
        waitingForLocalNetwork()
        show()
        tap("Start sharing")
        answer()
        tap("Open settings")

        // Android's settings cover the launcher; the owner allows the permission there and comes back.
        dialogCoversTheScreen()
        fake.localNetworkAccess.allowed = true
        moveTo(Lifecycle.State.RESUMED)
        assertShown("Start sharing")
        assertNotShown(LOCAL_NETWORK_REFUSED)
        assertNotShown(REASON_LINE)
        assertEquals(0, fake.server.starts)

        fake.settle()
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertEquals(1, fake.server.starts)
        assertEquals(1, dialog.requests.size)
    }

    /** Start sharing reads the permission again whichever way it gets there, so a dialog's answer never bypasses it. */
    @Test
    fun localNetworkAccessGoneByTheNotificationAnswerStartsNothing() {
        fake.notificationAccess.asks = true
        show()
        tap("Start sharing")
        assertEquals(listOf(listOf(NOTIFICATIONS)), dialog.requests)

        fake.localNetworkAccess.allowed = false
        answer()
        assertShown(LOCAL_NETWORK_REFUSED, "Open settings")
        assertEquals(0, fake.server.starts)
        assertEquals(0, fake.keeps)
    }

    @Test
    fun comingBackAfterARefusalAsksAgainBeforeSharing() {
        waitingForLocalNetwork()
        show()
        tap("Start sharing")
        answer()
        assertShown("Open settings")

        shown = false
        compose.waitForIdle()
        shown = true
        compose.waitForIdle()
        assertShown(REASON_LINE, "Start sharing")
        assertEquals(0, fake.server.starts)

        fake.settle()
        tap("Start sharing")
        assertEquals(2, dialog.requests.size)
        assertEquals(0, fake.server.starts)
    }

    /** Android 16 and lower: AndroidLocalNetworkAccess reads as allowed there (see AndroidLocalNetworkAccessTest). */
    @Test
    fun noLocalNetworkLineOrDialogWhereAndroidDoesNotNeedIt() {
        show()
        assertNotShown(REASON_LINE)
        tap("Start sharing")
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertTrue(dialog.requests.isEmpty())
        assertEquals(1, fake.server.starts)
        assertEquals(1, fake.keeps)
    }

    /** Android 16 and lower: the notifications dialog alone, as before, and Android is never asked about local network. */
    @Test
    fun whereAndroidDoesNotNeedItOnlyNotificationsAreAsked() {
        fake.notificationAccess.asks = true
        show()
        tap("Start sharing")
        assertEquals(listOf(listOf(NOTIFICATIONS)), dialog.requests)

        answer()
        compose.onNodeWithTag(LAN_PIN_TAG).assertIsDisplayed()
        assertEquals(1, fake.server.starts)
        assertEquals(1, fake.notificationAccess.answers.size)
        assertTrue(fake.localNetworkAccess.answers.isEmpty())
    }

    private companion object {
        const val LOCAL_NETWORK = ACCESS_LOCAL_NETWORK
        const val REASON_LINE = "To share over Wi-Fi, allow nearby devices on your network to reach this phone."
        const val LOCAL_NETWORK_REFUSED =
            "Sharing needs the Nearby devices permission so computers on your Wi-Fi can reach this phone."
        const val LOCAL_NETWORK_SETTINGS_NOTE =
            "Android opens the launcher's settings. Under Permissions, allow Nearby devices, then come back."
        const val NOTIFICATIONS = android.Manifest.permission.POST_NOTIFICATIONS
        const val FINE = android.Manifest.permission.ACCESS_FINE_LOCATION
        const val COARSE = android.Manifest.permission.ACCESS_COARSE_LOCATION
    }
}
