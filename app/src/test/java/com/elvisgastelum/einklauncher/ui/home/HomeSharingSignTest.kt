package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.lan.LanFailure
import com.elvisgastelum.einklauncher.lan.LanNameStatus
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.lan.LanStopReason
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.lan.FakeLanServer
import com.elvisgastelum.einklauncher.ui.lan.FakeLanSharing
import com.elvisgastelum.einklauncher.ui.lan.LocalLanSharing
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SIGN_TITLE = "LAN sharing is on"
private const val IP_ADDRESS = "http://192.168.1.5:8080"
private const val NAME_ADDRESS = "http://hibreak.local:8080"
private const val LONG_HOST = "a-very-long-phone-name-for-this-test.local"

/** Home's sharing sign (screen 29): shown while LAN sharing runs, Stop, the tap that opens LAN sharing, and the rows it costs. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class HomeSharingSignTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val lan = FakeLanSharing()
    private var openLanSharing = 0
    private var bodyRole: TextStyle? = null

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    @After
    fun tearDown() {
        lan.close()
    }

    @Test
    fun `no sign shows while sharing is off`() {
        show(favorites(3))
        assertTrue(compose.onAllNodes(hasText(SIGN_TITLE)).fetchSemanticsNodes().isEmpty())
        assertFalse(signShown())
    }

    @Test
    fun `while sharing runs the sign shows the title, the address and Stop as the main action, between the rows and the footer`() {
        show(favorites(3))
        startSharing()
        compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).assertIsDisplayed()
        compose.onNodeWithText(SIGN_TITLE).assertIsDisplayed()
        compose.onNodeWithText(IP_ADDRESS, useUnmergedTree = true).assertIsDisplayed()
        stopNode().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))

        val sign = signBounds()
        rowNodes().forEach {
            val row = it.getUnclippedBoundsInRoot()
            assertTrue("row ${row.bottom} ends above the sign ${sign.top}", row.bottom.value <= sign.top.value + 0.5f)
        }
        val button = compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).getUnclippedBoundsInRoot()
        assertTrue("sign ${sign.bottom} ends above the footer row ${button.top}", sign.bottom.value <= button.top.value + 0.5f)

        val home = compose.onNodeWithTag(HOME_SCREEN_TAG).getUnclippedBoundsInRoot()
        assertEquals("sign starts 16 dp in", home.left.value + 16f, sign.left.value, 0.5f)
        assertEquals("and ends 16 dp in", home.right.value - 16f, sign.right.value, 0.5f)
    }

    @Test
    fun `the sign shows the phone's name address while the name is announced`() {
        show(favorites(3))
        startSharing(host = "hibreak.local")
        compose.onNodeWithText(NAME_ADDRESS, useUnmergedTree = true).assertIsDisplayed()
        assertTrue(compose.onAllNodes(hasText(IP_ADDRESS), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `Stop on home stops sharing through the controller and the sign goes`() {
        show(favorites(3))
        startSharing()
        stopNode().performClick()
        settle()
        assertFalse(lan.server.isRunning)
        assertEquals(1, lan.server.stops)
        assertNull("the owner stopped it, so there is no reason", lan.controller.stopReason.value)
        assertFalse(signShown())
    }

    @Test
    fun `the sign goes however sharing stops`() {
        show(favorites(3))
        val ways = listOf<Pair<String, () -> Unit>>(
            "the notification's Stop" to { lan.controller.stop() },
            "the idle stop" to { lan.controller.stopBecause(LanStopReason.Idle) },
            "Wi-Fi dropping" to {
                lan.wifi.flow.value = null
                settle()
                lan.wifi.flow.value = FakeLanSharing.HOME_WIFI
            },
            "the server stopping on its own" to { lan.server.state.value = LanServerState.Stopped(LanFailure.NoWifi) },
        )
        ways.forEach { (name, stop) ->
            startSharing()
            assertTrue("the sign shows before $name", signShown())
            stop()
            settle()
            assertFalse("the sign is gone after $name", signShown())
        }
    }

    @Test
    fun `a tap on the sign outside Stop opens LAN sharing and keeps sharing`() {
        show(favorites(3))
        startSharing()
        compose.onNodeWithText(SIGN_TITLE).performClick()
        settle()
        assertEquals(1, openLanSharing)
        assertTrue(lan.server.isRunning)
        assertEquals(0, lan.server.stops)
    }

    @Test
    fun `Stop is off while a start or stop is under way`() {
        var stops = 0
        show(favorites(3), sharing = { HomeSharing(IP_ADDRESS, busy = true, onStop = { stops++ }) })
        stopNode().assertIsNotEnabled()
        stopNode().performClick()
        settle()
        assertEquals(0, stops)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a long address shrinks to fit one line`() {
        show(favorites(3))
        startSharing(host = LONG_HOST)
        val address = "http://$LONG_HOST:8080"
        val node = compose.onNodeWithText(address, useUnmergedTree = true)
        node.assertIsDisplayed()
        val layout = textLayout(node)
        assertEquals("one line", 1, layout.lineCount)
        assertFalse("nothing is cut off", layout.didOverflowWidth)
        val shrunk = layout.layoutInput.style.fontSize.value
        val body = checkNotNull(bodyRole).fontSize.value
        assertTrue("font $shrunk is smaller than the body size $body", shrunk < body)

        val sign = signBounds()
        val text = node.getUnclippedBoundsInRoot()
        assertTrue("address is inside the sign", text.left >= sign.left && text.right <= sign.right)
        assertTrue("and inside its height", text.top >= sign.top && text.bottom <= sign.bottom)
        val stop = stopNode().getUnclippedBoundsInRoot()
        assertTrue(
            "the address leaves Stop alone",
            text.right.value <= stop.left.value + 0.5f || text.top.value >= stop.bottom.value - 0.5f,
        )
    }

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a short address keeps the body size on the HiBreak`() {
        show(favorites(3))
        startSharing(host = "hibreak.local")
        val layout = textLayout(compose.onNodeWithText(NAME_ADDRESS, useUnmergedTree = true))
        assertEquals(1, layout.lineCount)
        assertEquals(checkNotNull(bodyRole).fontSize.value, layout.layoutInput.style.fontSize.value, 0.01f)
    }

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the sign leaves the nine favorites at text size M on the HiBreak in Left`() {
        show(favorites(18), layout = AppRowLayout.LEFT)
        assertEquals(9, rowNodes().size)
        assertEquals(0 to 2, compose.pageDotsPosition())

        startSharing()
        // Ten rows of about 42 dp still fit above the 68 dp sign and the gap above it at text size M,
        // so home keeps its nine.
        assertEquals(9, rowNodes().size)
        assertEquals(0 to 2, compose.pageDotsPosition())
        assertRowsClearTheSign()
        // The title and the address lines (24 dp each) with 8 dp above and below, moved 4 dp down so the title sits
        // on the baseline of Stop's 48 dp target at the top right.
        val sign = signBounds()
        assertEquals("the sign is 68 dp tall at text size M", 68f, (sign.bottom - sign.top).value, 0.5f)
        val title = compose.onNodeWithText("LAN sharing is on", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val stop = compose.onNodeWithText("Stop", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("Stop is on the title's line", title.top.value, stop.top.value, 0.5f)

        lan.controller.stop()
        settle()
        assertEquals(9, rowNodes().size)
        assertEquals(0 to 2, compose.pageDotsPosition())
    }

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the sign takes rows from each page at text size XL on the HiBreak in Centered and gives them back`() {
        show(favorites(16), layout = AppRowLayout.CENTERED, textSize = TextSize.XL)
        assertEquals(8, rowNodes().size)
        assertEquals(0 to 2, compose.pageDotsPosition())

        startSharing()
        // At text size XL eight rows fill the page, so the sign and the gap above it take rows from each page.
        assertEquals(6, rowNodes().size)
        assertEquals(0 to 3, compose.pageDotsPosition())
        assertRowsClearTheSign()

        lan.controller.stop()
        settle()
        assertEquals(8, rowNodes().size)
        assertEquals(0 to 2, compose.pageDotsPosition())
    }

    @Test
    fun `the sign shows during a favorite move and its tap does nothing then, but Stop still stops`() {
        val favorites = favorites(3)
        show(favorites, move = FavoriteMove(favorites[0].key, {}, {}, {}))
        startSharing()
        compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).assertIsDisplayed()

        val title = compose.onNodeWithText(SIGN_TITLE, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val center = Offset(
            px(((title.left + title.right) / 2).value),
            px(((title.top + title.bottom) / 2).value),
        )
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { click(center) }
        settle()
        assertEquals(0, openLanSharing)
        assertTrue(lan.server.isRunning)

        stopNode().performClick()
        settle()
        assertFalse(lan.server.isRunning)
        assertEquals(1, lan.server.stops)
    }

    private fun assertRowsClearTheSign() {
        val sign = signBounds()
        rowNodes().forEach {
            val row = it.getUnclippedBoundsInRoot()
            assertTrue("row bottom ${row.bottom} is above the sign top ${sign.top}", row.bottom.value <= sign.top.value + 0.5f)
        }
    }

    private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val action = node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action
        compose.runOnIdle { checkNotNull(action).invoke(results) }
        return results.single()
    }

    private fun startSharing(host: String? = null) {
        lan.controller.start()
        if (host != null) {
            lan.server.state.value = FakeLanServer.running().copy(localHost = host, nameStatus = LanNameStatus.Announced)
        }
        settle()
    }

    private fun signShown() = compose.onAllNodesWithTag(HOME_SHARING_SIGN_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun signBounds(): DpRect = compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).getUnclippedBoundsInRoot()

    private fun stopNode() = compose.onNode(hasText("Stop") and hasClickAction())

    private fun settle() {
        // Two rounds: a state change made by a gesture needs a second frame to reach the semantics tree.
        repeat(2) {
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
    }

    private fun px(dp: Float): Float = with(compose.density) { dp.dp.toPx() }

    private fun favorites(count: Int) = (1..count).map {
        AppEntry(AppKey("com.example.app$it/.Main", 0), label = "App %02d".format(it), isSystemApp = false, isHidden = false)
    }

    private fun rowNodes(): List<SemanticsNodeInteraction> {
        val all = compose.onAllNodes(hasText("App ", substring = true))
        return (0 until all.fetchSemanticsNodes().size).map { all[it] }
    }

    private fun show(
        favorites: List<AppEntry>,
        layout: AppRowLayout = AppRowLayout.LEFT,
        textSize: TextSize = TextSize.M,
        move: FavoriteMove? = null,
        sharing: @Composable () -> HomeSharing? = { rememberHomeSharing() },
    ) {
        val settings = LauncherSettings(textSize = textSize, appRowLayout = layout, firstRunDone = true)
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = textSize) {
                bodyRole = EInkTheme.typography.body
                CompositionLocalProvider(LocalLanSharing provides lan.deps) {
                    HomeScreen(
                        favorites = favorites,
                        settings = settings,
                        onLaunch = {},
                        onLongPress = {},
                        onOpenSettings = {},
                        onClockMinute = {},
                        onPageFlip = {},
                        onOpenLanSharing = { openLanSharing++ },
                        move = move,
                        sharing = sharing(),
                    )
                }
            }
        }
        settle()
    }
}
