package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.permissions.PERMISSION_EXPLANATION_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SECTION_SCREEN_TAG
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ActionBindingPickerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)
    private fun app(name: String, hidden: Boolean = false) =
        AppEntry(key(name), label = "App $name", isSystemApp = false, isHidden = hidden)

    private lateinit var host: ActionsTestHost

    private fun start(service: Boolean = false, seed: suspend SettingsRepository.() -> Unit = {}) {
        host = ActionsTestHost(compose, tmp.root, listOf(app("a"), app("b"), app("hid")), FakeSystemActions(service))
        host.start()
        host.show(seed)
    }

    /** Whether a setting row shows [name] with [value] below it. */
    private fun shows(name: String, value: String) =
        host.compose.onAllNodes(hasText(name) and hasText(value)).fetchSemanticsNodes().isNotEmpty()

    @After
    fun tearDown() = host.stop()

    @Test
    fun pickerListsAllTenActions() {
        start()
        host.openSettingsRow("Double tap")
        host.compose.onNodeWithTag(ACTION_PICKER_SCREEN_TAG).assertIsDisplayed()
        val expected = listOf(
            "Refresh screen", "Open app", "App list", "Search", "Settings", "Tasks", "Recent apps",
            "Notifications panel", "Lock screen", "Nothing",
        )
        expected.forEach { label ->
            host.reveal(label)
            assertTrue("missing $label", host.exists(label))
        }
    }

    /** The tappable row showing exactly [label], paged into view. */
    private fun row(label: String): SemanticsNodeInteraction {
        host.reveal(label)
        return host.compose.onNode(hasText(label) and hasClickAction())
    }

    private val allLabels = listOf(
        "Refresh screen", "Open app", "App list", "Search", "Settings", "Tasks", "Recent apps",
        "Notifications panel", "Lock screen", "Nothing",
    )

    @Test
    fun onlyTheCurrentActionIsSelectedAndNothingSaysCurrent() {
        start()
        host.openSettingsRow("Double tap")
        allLabels.forEach { label ->
            val node = row(label)
            if (label == "Refresh screen") node.assertIsSelected() else node.assertIsNotSelected()
            assertFalse("\"$label\" must not say (current)", host.exists("$label (current)"))
        }
        assertFalse(host.compose.onAllNodes(hasText("(current)", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun theOpenAppRowNamesTheCurrentAppAndIsSelected() {
        start { setAction(ActionBinding.DOUBLE_TAP, LauncherAction.OpenApp(key("a"))) }
        host.openSettingsRow("Double tap")
        row("Open app \u00B7 App a").assertIsSelected()
        assertFalse(host.exists("Open app"))
        row("Refresh screen").assertIsNotSelected()
    }

    @Test
    fun onlyTheAccessibilityActionsShowTheServiceNote() {
        start()
        host.openSettingsRow("Double tap")
        val note = "Needs the accessibility service"
        allLabels.forEach { label ->
            host.reveal(label)
            val withNote = host.compose.onAllNodes(hasText(label) and hasText(note)).fetchSemanticsNodes().isNotEmpty()
            val expected = label in listOf("Recent apps", "Notifications panel", "Lock screen")
            assertEquals("note under \"$label\"", expected, withNote)
        }
    }

    @Test
    fun pickingAnActionPersistsAndReturnsToTheList() {
        start()
        host.openSettingsRow("Double tap")
        host.click("Settings")
        host.awaitStored { it.action(ActionBinding.DOUBLE_TAP) == LauncherAction.Settings }
        host.awaitUi { host.tagExists(SETTINGS_SECTION_SCREEN_TAG) }
        host.reveal("Double tap")
        assertTrue(shows("Double tap", "Settings"))
        assertFalse(host.tagExists(ACTION_PICKER_SCREEN_TAG))
        // The other gestures keep their defaults.
        assertEquals(LauncherAction.Tasks, host.storedAction(ActionBinding.SWIPE_LEFT_TO_RIGHT))
    }

    @Test
    fun openAppListsVisibleAppsOnlyAndPersistsThePickedApp() {
        start { setHidden(key("hid"), true) }
        host.openSettingsRow("Double tap")
        host.click("Open app")
        host.awaitUi { host.tagExists(APP_PICKER_SCREEN_TAG) }
        host.reveal("App a")
        assertTrue(host.exists("App a"))
        assertTrue(host.exists("App b"))
        assertFalse(host.exists("App hid"))
        host.click("App b")
        host.awaitStored { it.action(ActionBinding.DOUBLE_TAP) == LauncherAction.OpenApp(key("b")) }
        host.awaitUi { host.tagExists(SETTINGS_SECTION_SCREEN_TAG) }
        host.reveal("Double tap")
        assertTrue(shows("Double tap", "App b"))
    }

    @Test
    fun openAppRowShowsNotInstalledAfterTheAppIsUninstalled() {
        start { setAction(ActionBinding.DOUBLE_TAP, LauncherAction.OpenApp(key("a"))) }
        host.openSettings()
        host.reveal("Gestures")
        host.click("Gestures")
        host.reveal("Double tap")
        assertTrue(shows("Double tap", "App a"))
        host.uninstall(app("a"))
        host.awaitUi { shows("Double tap", "com.example.a (not installed)") }
        host.click("Double tap")
        host.awaitUi { host.tagExists(ACTION_PICKER_SCREEN_TAG) }
        host.reveal("Open app \u00B7 com.example.a (not installed)")
        assertTrue(host.exists("Open app \u00B7 com.example.a (not installed)"))
    }

    @Test
    fun appPickerBackReturnsToTheActionList() {
        start()
        host.openSettingsRow("Double tap")
        host.click("Open app")
        host.awaitUi { host.tagExists(APP_PICKER_SCREEN_TAG) }
        host.click("Back")
        host.awaitUi { host.tagExists(ACTION_PICKER_SCREEN_TAG) }
        assertFalse(host.tagExists(APP_PICKER_SCREEN_TAG))
    }

    @Test
    fun systemBackLeavesTheAppPickerThenTheActionPicker() {
        start()
        host.openSettingsRow("Double tap")
        host.click("Open app")
        host.awaitUi { host.tagExists(APP_PICKER_SCREEN_TAG) }
        host.pressBack()
        host.awaitUi { host.tagExists(ACTION_PICKER_SCREEN_TAG) }
        assertFalse(host.tagExists(APP_PICKER_SCREEN_TAG))
        host.pressBack()
        host.awaitUi { host.tagExists(SETTINGS_SECTION_SCREEN_TAG) }
        assertFalse(host.tagExists(ACTION_PICKER_SCREEN_TAG))
    }

    private fun serviceActionWithTheServiceOffSavesAndExplains(label: String, action: LauncherAction) {
        start(service = false)
        host.openSettingsRow("Double tap")
        host.click(label)
        host.awaitStored { it.action(ActionBinding.DOUBLE_TAP) == action }
        host.awaitUi { host.tagExists(PERMISSION_EXPLANATION_TAG) }
        host.compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()
        assertTrue(host.performed().isEmpty())
    }

    @Test
    fun recentAppsWithTheServiceOffSavesAndShowsTheExplanationPage() =
        serviceActionWithTheServiceOffSavesAndExplains("Recent apps", LauncherAction.RecentApps)

    @Test
    fun lockScreenWithTheServiceOffSavesAndShowsTheExplanationPage() =
        serviceActionWithTheServiceOffSavesAndExplains("Lock screen", LauncherAction.LockScreen)

    @Test
    fun notificationsPanelWithTheServiceOffSavesAndShowsTheExplanationPage() =
        serviceActionWithTheServiceOffSavesAndExplains("Notifications panel", LauncherAction.NotificationsPanel)

    @Test
    fun serviceActionsWithTheServiceOnSaveAndAskNothing() {
        start(service = true)
        host.openSettingsRow("Double tap")
        host.click("Lock screen")
        host.awaitStored { it.action(ActionBinding.DOUBLE_TAP) == LauncherAction.LockScreen }
        host.awaitUi { host.tagExists(SETTINGS_SECTION_SCREEN_TAG) }
        assertFalse(host.tagExists(PERMISSION_EXPLANATION_TAG))
        assertTrue(host.performed().isEmpty())
    }

    @Test
    fun otherActionsNeverOpenTheExplanationPage() {
        start(service = false)
        host.openSettingsRow("Double tap")
        host.click("Nothing")
        host.awaitStored { it.action(ActionBinding.DOUBLE_TAP) == LauncherAction.DoNothing }
        host.awaitUi { host.tagExists(SETTINGS_SECTION_SCREEN_TAG) }
        assertFalse(host.tagExists(PERMISSION_EXPLANATION_TAG))
    }

    private fun openPicker(seed: suspend SettingsRepository.() -> Unit = {}) {
        start(seed = seed)
        host.openSettingsRow("Double tap")
        host.compose.onNodeWithTag(ACTION_PICKER_SCREEN_TAG).assertIsDisplayed()
    }

    private fun openAppPicker(seed: suspend SettingsRepository.() -> Unit = {}) {
        openPicker(seed)
        host.click("Open app")
        host.awaitUi { host.tagExists(APP_PICKER_SCREEN_TAG) }
    }

    @Test
    fun actionPickerRightToLeftSwipeDoesNothing() {
        openPicker()
        host.swipeLeftOn(ACTION_PICKER_SCREEN_TAG)
        host.compose.onNodeWithTag(ACTION_PICKER_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun actionPickerLeftToRightSwipeIsBackAndSavesNothing() {
        openPicker { setAction(ActionBinding.SWIPE_LEFT_TO_RIGHT, LauncherAction.Search) }
        host.swipeRightOn(ACTION_PICKER_SCREEN_TAG)
        host.awaitUi { host.tagExists(SETTINGS_SECTION_SCREEN_TAG) }
        assertFalse(host.tagExists(ACTION_PICKER_SCREEN_TAG))
        assertFalse(host.tagExists(APP_LIST_SCREEN_TAG))
        assertEquals(ActionBinding.DOUBLE_TAP.default, host.storedAction(ActionBinding.DOUBLE_TAP))
    }

    @Test
    fun actionPickerDoubleTapIgnoresASavedBinding() {
        start { setAction(ActionBinding.DOUBLE_TAP, LauncherAction.AppList) }
        host.openSettingsRow("Double tap")
        host.doubleTapOn(ACTION_PICKER_SCREEN_TAG)
        host.compose.onNodeWithTag(ACTION_PICKER_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun appPickerRightToLeftSwipeDoesNothing() {
        openAppPicker()
        // Start left of the A-Z index at the right edge: the index keeps its own touches, as on the app list.
        host.swipeLeftOn(APP_PICKER_SCREEN_TAG, startFraction = 0.75f)
        host.compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun appPickerLeftToRightSwipeIsBackToTheActionPicker() {
        openAppPicker { setAction(ActionBinding.SWIPE_LEFT_TO_RIGHT, LauncherAction.Search) }
        host.swipeRightOn(APP_PICKER_SCREEN_TAG)
        host.awaitUi { host.tagExists(ACTION_PICKER_SCREEN_TAG) }
        assertFalse(host.tagExists(APP_PICKER_SCREEN_TAG))
        assertFalse(host.tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun appPickerDoubleTapIgnoresASavedBinding() {
        start { setAction(ActionBinding.DOUBLE_TAP, LauncherAction.AppList) }
        host.openSettingsRow("Double tap")
        host.click("Open app")
        host.awaitUi { host.tagExists(APP_PICKER_SCREEN_TAG) }
        host.doubleTapOn(APP_PICKER_SCREEN_TAG)
        host.compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(APP_LIST_SCREEN_TAG))
    }
}
