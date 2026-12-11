package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.clock.HOME_CLOCK_TIME_TAG
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val LONG_NOTE = "A footer note that is far too long to fit on one line of a small screen at any text size"

/** Home at 360x640 dp: measured rows per page, paging, no overlap, gestures and row taps. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class HomeScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val launched = mutableListOf<AppEntry>()
    private val longPressed = mutableListOf<AppEntry>()
    private var openSettings = 0
    private var pageFlips = 0
    private var doubleTaps = 0
    private var settings by mutableStateOf(LauncherSettings())

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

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

    private fun show(
        favorites: List<AppEntry>,
        textSize: TextSize = TextSize.M,
        layout: AppRowLayout = AppRowLayout.DEFAULT,
        bindDoubleTap: Boolean = false,
        footerNote: String = "",
    ) {
        settings = LauncherSettings(textSize = textSize, appRowLayout = layout, firstRunDone = true, footerNote = footerNote)
        val actions = if (bindDoubleTap) LauncherGestureActions(onDoubleTap = { doubleTaps++ }) else LauncherGestureActions()
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = settings.textSize) {
                ProvideLauncherGestures(actions) {
                    HomeScreen(
                        favorites = favorites,
                        settings = settings,
                        onLaunch = { launched += it },
                        onLongPress = { longPressed += it },
                        onOpenSettings = { openSettings++ },
                        onClockMinute = {},
                        onPageFlip = { pageFlips++ },
                    )
                }
            }
        }
        settle()
    }

    private fun rowNodes(): List<SemanticsNodeInteraction> {
        val all = compose.onAllNodes(hasText("App ", substring = true))
        return (0 until all.fetchSemanticsNodes().size).map { all[it] }
    }

    private fun visibleLabels(): List<String> = compose.onAllNodes(hasText("App ", substring = true))
        .fetchSemanticsNodes()
        .map { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") }

    private fun hasDots() = compose.onAllNodesWithTag("pageDots").fetchSemanticsNodes().isNotEmpty()

    private fun swipePage(up: Boolean) {
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput {
            val x = px(150f)
            val a = Offset(x, px(300f))
            val b = Offset(x, if (up) px(100f) else px(500f))
            swipe(a, b, durationMillis = 200)
        }
        settle()
    }

    private fun overlap(a: DpRect, b: DpRect) =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    private fun checkPageLayout(size: TextSize) {
        val root = compose.onNodeWithTag(HOME_SCREEN_TAG).getUnclippedBoundsInRoot()
        val dots = compose.onNodeWithTag("pageDots").getUnclippedBoundsInRoot()
        val boxes = mutableListOf<Pair<String, DpRect>>()
        rowNodes().forEach { n ->
            val b = n.getUnclippedBoundsInRoot()
            boxes += "row" to DpRect(b.left, b.top, b.right, b.bottom)
        }
        listOf(HOME_CLOCK_TIME_TAG, HOME_STATUS_DATE_TAG, HOME_ACTION_BUTTON_TAG, HOME_FOOTER_TAG).forEach { tag ->
            val nodes = compose.onAllNodesWithTag(tag).fetchSemanticsNodes()
            if (nodes.isNotEmpty()) {
                val b = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                boxes += tag to DpRect(b.left, b.top, b.right, b.bottom)
            }
        }
        boxes.forEach { (name, r) ->
            assertTrue("$size: $name inside root: $r vs $root", r.left >= root.left && r.top >= root.top && r.right <= root.right && r.bottom <= root.bottom)
        }
        val rowBoxes = boxes.filter { it.first == "row" }.map { it.second }
        rowBoxes.forEach { r ->
            assertEquals("$size: row height $r", rowBoxes.first().height, r.height)
        }
        rowBoxes.lastOrNull()?.let { assertTrue("$size: last row $it inside root bottom ${root.bottom}", it.bottom <= root.bottom) }
        boxes.filter { it.first == "row" }.forEach { (_, r) ->
            assertTrue("$size: row $r left of the page dots $dots", r.right <= dots.left)
        }
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            assertFalse("$size: ${boxes[i]} overlaps ${boxes[j]}", overlap(boxes[i].second, boxes[j].second))
        }
    }

    @Test
    fun `text size M shows between 4 and 6 rows on page 1 with the page dots`() {
        show(favorites(24))
        val rows = visibleLabels().size
        assertTrue("rows=$rows", rows in 4..6)
        assertTrue(hasDots())
    }

    @Test
    fun `every text size reaches all 24 favorites once without overlap or cut off`() {
        for (size in TextSize.entries) {
            val all = favorites(24)
            show(all, size, footerNote = LONG_NOTE)
            val seen = mutableListOf<String>()
            var guard = 0
            while (guard++ < 30) {
                val labels = visibleLabels()
                seen += labels
                checkPageLayout(size)
                if (seen.size >= 24) break
                swipePage(up = true)
            }
            assertEquals("$size", all.map { it.label }, seen)
            val opened = openSettings
            compose.onNodeWithTag(HOME_CLOCK_TIME_TAG).performTouchInput { longClick() }
            settle()
            assertEquals("$size: long press on the clock opens settings", opened + 1, openSettings)
            // The saved page now survives the recreate, so return to page 1 before the next size starts.
            repeat(8) { swipePage(up = false) }
            compose.activityRule.scenario.recreate()
            pageFlips = 0
        }
    }

    @Test
    fun `page flips count once per real page change and swipe up never opens settings`() {
        show(favorites(24))
        val first = visibleLabels()
        swipePage(up = false)
        assertEquals(0, pageFlips)
        assertEquals(first, visibleLabels())

        swipePage(up = true)
        assertEquals(1, pageFlips)
        assertTrue(visibleLabels() != first)
        swipePage(up = false)
        assertEquals(2, pageFlips)
        assertEquals(first, visibleLabels())

        val pages = compose.onAllNodesWithTag("pageDots").fetchSemanticsNodes().size
        assertTrue(pages > 0)
        repeat(10) { swipePage(up = true) }
        val flipsAtEnd = pageFlips
        val last = visibleLabels()
        swipePage(up = true)
        assertEquals(flipsAtEnd, pageFlips)
        assertEquals(last, visibleLabels())
        assertEquals(0, openSettings)
        assertTrue(launched.isEmpty() && longPressed.isEmpty())
    }

    @Test
    fun `at XL with custom bindings long press opens settings and double tap runs its binding`() {
        show(favorites(24), TextSize.XL, bindDoubleTap = true)
        compose.onNodeWithTag(HOME_CLOCK_TIME_TAG).performTouchInput { longClick() }
        settle()
        assertEquals(1, openSettings)

        // Empty space: the gap between the clock block and the first row, a strip at the bottom left of the
        // page dots, then the top right corner.
        val root = compose.onNodeWithTag(HOME_SCREEN_TAG).getBoundsInRoot()
        val dots = compose.onNodeWithTag("pageDots").getBoundsInRoot()
        val blockTag = if (compose.onAllNodesWithTag(HOME_STATUS_DATE_TAG).fetchSemanticsNodes().isNotEmpty()) HOME_STATUS_DATE_TAG else HOME_CLOCK_TIME_TAG
        val blockBottom = compose.onNodeWithTag(blockTag).getUnclippedBoundsInRoot().bottom
        val firstRowTop = rowNodes().first().getUnclippedBoundsInRoot().top
        val gapY = (blockBottom.value + firstRowTop.value) / 2f
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput {
            longClick(Offset(px(root.left.value + root.width.value / 2f), px(gapY)))
        }
        settle()
        assertEquals(2, openSettings)

        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput {
            longClick(Offset(px(dots.left.value - 4f), px(root.bottom.value - 2f)))
        }
        settle()
        assertEquals(3, openSettings)

        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput {
            longClick(Offset(px(root.right.value - 1f), px(root.top.value + 1f)))
        }
        settle()
        assertEquals(4, openSettings)

        compose.onNodeWithTag(HOME_CLOCK_TIME_TAG).performTouchInput { doubleClick() }
        settle()
        assertEquals(1, doubleTaps)
        assertEquals(4, openSettings)
        assertTrue(launched.isEmpty() && longPressed.isEmpty())
    }

    @Test
    fun `the saved page survives a restore without a page flip`() {
        val tester = StateRestorationTester(compose)
        val all = favorites(24)
        settings = LauncherSettings(textSize = TextSize.M, firstRunDone = true)
        tester.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = settings.textSize) {
                ProvideLauncherGestures(LauncherGestureActions()) {
                    HomeScreen(
                        favorites = all,
                        settings = settings,
                        onLaunch = { launched += it },
                        onLongPress = { longPressed += it },
                        onOpenSettings = { openSettings++ },
                        onClockMinute = {},
                        onPageFlip = { pageFlips++ },
                    )
                }
            }
        }
        settle()
        val first = visibleLabels()
        swipePage(up = true)
        swipePage(up = true)
        val page3 = visibleLabels()
        assertTrue(page3 != first)
        pageFlips = 0

        tester.emulateSavedInstanceStateRestore()
        settle()
        assertEquals(page3, visibleLabels())
        assertEquals(0, pageFlips)
    }

    @Test
    fun `tap launches once and long press opens the action menu for both layouts`() {
        for (layout in listOf(AppRowLayout.LEFT_WITH_CIRCLES, AppRowLayout.CENTERED)) {
            launched.clear()
            longPressed.clear()
            openSettings = 0
            val favs = favorites(24)
            show(favs, layout = layout)
            compose.onNodeWithText("App 01").performClick()
            settle()
            assertEquals(listOf(favs[0]), launched)
            assertTrue(longPressed.isEmpty())

            compose.onNodeWithText("App 02").performTouchInput { longClick() }
            settle()
            assertEquals(listOf(favs[1]), longPressed)
            assertEquals(1, launched.size)
            assertEquals(0, openSettings)
            compose.activityRule.scenario.recreate()
        }
    }

    @Test
    fun `empty favorites show the hint without swipe up text or page dots`() {
        show(emptyList())
        compose.onNodeWithText("No favorites yet").assertExists()
        assertTrue(compose.onAllNodes(hasText("Swipe up", substring = true, ignoreCase = true)).fetchSemanticsNodes().isEmpty())
        assertFalse(hasDots())
    }
}
