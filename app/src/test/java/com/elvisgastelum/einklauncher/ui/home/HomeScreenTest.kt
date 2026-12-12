package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.compose.ui.unit.Dp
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
import com.elvisgastelum.einklauncher.ui.paging.PAGE_DOTS_TAG
import com.elvisgastelum.einklauncher.ui.paging.assertTextClearsPageDots
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.shownPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDot
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** One unbreakable word: it wraps by letter, so every line runs to the end of the text area. */
private const val LONG_NAME = "WWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWW"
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
    private var openLanSharing = 0
    private var pageFlips = 0
    private var doubleTaps = 0
    private var settings by mutableStateOf(LauncherSettings())
    private var favoritesRole: TextStyle? = null
    private var footerGap: Dp? = null

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    /*
     * The HiBreak S is 720 x 1440 px at 276 dpi; the shell leaves 720 x 1325 px (417 x 768 dp) between the 60 px status
     * bar and the 55 px gesture strip. There the device check found the first favorite at y 370 and the home button at
     * y 1274, which left 890 px for favorites. The clock measures 10 px shorter here than on the phone, so these tests
     * take 10 px off the safe area (762 dp) to leave favorites the same 890 px.
     *
     * Favorites follow the measured standard (docs/design/redesign/README.md, "Spacing between items"): a row every
     * 1.3 x the favorites text size (28, 32, 36 and 44 sp at S, M, L and XL), never shorter than its line height,
     * and as many rows per page as that pitch fits, at most nine (owner, 2026-12-12).
     */

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `text size S shows 9 favorites about 36 dp apart on the HiBreak`() = assertRowsAtThePitch(TextSize.S, 36.4f, 9)

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `text size M shows 9 favorites about 42 dp apart on the HiBreak in Left`() =
        assertRowsAtThePitch(TextSize.M, 41.6f, 9, AppRowLayout.LEFT)

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `text size M shows 9 favorites about 42 dp apart on the HiBreak in Centered`() =
        assertRowsAtThePitch(TextSize.M, 41.6f, 9, AppRowLayout.CENTERED)

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `text size L shows 9 favorites about 47 dp apart on the HiBreak`() = assertRowsAtThePitch(TextSize.L, 46.8f, 9)

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `text size XL shows 8 favorites about 57 dp apart on the HiBreak`() =
        assertRowsAtThePitch(TextSize.XL, 57.2f, 8)

    private fun assertRowsAtThePitch(size: TextSize, pitch: Float, perPage: Int, layout: AppRowLayout = AppRowLayout.LEFT) {
        show(favorites(24), size, layout = layout)
        assertEquals("$size: favorites per page", perPage, visibleLabels().size)
        val onePx = 1f / compose.density.density
        val rows = rowNodes().map { it.getUnclippedBoundsInRoot() }
        rows.forEach { assertEquals("$size: row height", pitch, it.height.value, onePx) }
        rows.zipWithNext().forEach { (a, b) -> assertEquals("$size: rows are $pitch dp apart", pitch, (b.top - a.top).value, onePx) }
        // The rows fill their area up to nine: below nine one more would cross the gap above the bottom row;
        // at nine a tenth would still fit, and home stops there.
        val bottomRow = compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).getUnclippedBoundsInRoot().top - footerGap!!
        assertTrue("$size: the last row ends above the bottom row", rows.last().bottom <= bottomRow + onePx.dp)
        assertTrue("$size: at most 9 favorites on a page", perPage <= MAX_FAVORITES_PER_PAGE)
        if (perPage < MAX_FAVORITES_PER_PAGE) {
            assertTrue("$size: one more row would not fit", rows.last().bottom + pitch.dp > bottomRow)
        } else {
            assertTrue(
                "$size: a tenth row would fit, but home stops at nine",
                rows.last().bottom + pitch.dp <= bottomRow,
            )
        }
        checkPageLayout(size)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a centred favorite is tapped and long-pressed only on its name`() {
        show(favorites(3), layout = AppRowLayout.CENTERED)
        val screen = compose.onNodeWithTag(HOME_SCREEN_TAG).getUnclippedBoundsInRoot()
        val row = compose.onNodeWithText("App 01").getUnclippedBoundsInRoot()
        val label = compose.onNodeWithText("App 01", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("the target is as wide as the name", label.width.value, row.width.value, 0.5f)
        assertEquals("and centred", ((screen.left + screen.right) / 2).value, ((row.left + row.right) / 2).value, 0.5f)
        assertTrue("and as tall as the row pitch", row.height.value >= 41.6f - 0.5f)

        val beside = Offset(px((row.left - 24.dp).value), px(((row.top + row.bottom) / 2).value))
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { click(beside) }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { longClick(beside) }
        settle()
        assertTrue("a tap beside the name opens nothing", launched.isEmpty())
        assertTrue("a long press beside the name opens no app menu", longPressed.isEmpty())

        compose.onNodeWithText("App 01").performClick()
        settle()
        assertEquals(listOf("App 01"), launched.map { it.label })
        compose.onNodeWithText("App 01").performTouchInput { longClick() }
        settle()
        assertEquals(listOf("App 01"), longPressed.map { it.label })
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a left aligned favorite is tapped and long-pressed only on its name`() {
        show(favorites(3), layout = AppRowLayout.LEFT)
        val row = compose.onNodeWithText("App 02").getUnclippedBoundsInRoot()
        val label = compose.onNodeWithText("App 02", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("the target is as wide as the name", label.width.value, row.width.value, 0.5f)
        assertEquals("and starts at the margin", 16f, row.left.value, 0.5f)

        val beside = Offset(px((row.right + 24.dp).value), px(((row.top + row.bottom) / 2).value))
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { click(beside) }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { longClick(beside) }
        settle()
        assertTrue("a tap beside the name opens nothing", launched.isEmpty())
        assertTrue("a long press beside the name opens no app menu", longPressed.isEmpty())

        compose.onNodeWithText("App 02").performClick()
        settle()
        assertEquals(listOf("App 02"), launched.map { it.label })
    }

    /** Rebuilds the screen from its saved state. The rebuild only happens while the test clock runs on its own. */
    private fun restoreSavedState(tester: StateRestorationTester) {
        compose.mainClock.autoAdvance = true
        try {
            tester.emulateSavedInstanceStateRestore()
        } finally {
            compose.mainClock.autoAdvance = false
        }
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
        gestures: LauncherGestureActions? = null,
    ) {
        settings = LauncherSettings(textSize = textSize, appRowLayout = layout, firstRunDone = true, footerNote = footerNote)
        val actions = if (gestures != null) gestures else if (bindDoubleTap) LauncherGestureActions(onDoubleTap = { doubleTaps++ }) else LauncherGestureActions()
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = settings.textSize) {
                favoritesRole = EInkTheme.typography.favorites
                footerGap = EInkTheme.spacing.S
                ProvideLauncherGestures(actions) {
                    HomeScreen(
                        favorites = favorites,
                        settings = settings,
                        onLaunch = { launched += it },
                        onLongPress = { longPressed += it },
                        onOpenSettings = { openSettings++ },
                        onClockMinute = {},
                        onPageFlip = { pageFlips++ },
                        onOpenLanSharing = { openLanSharing++ },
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

    private fun hasDots() = compose.hasPageDots()

    @Test
    fun `sideways swipes open tasks and the app list, double tap and long press run their handlers and swipe down on the first page does nothing`() {
        var tasks = 0
        var apps = 0
        var taps = 0
        show(
            favorites(3),
            gestures = LauncherGestureActions(
                onOpenTasks = { tasks++ },
                onOpenAppList = { apps++ },
                onDoubleTap = { taps++ },
            ),
        )
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput {
            val y = px(450f)
            swipe(Offset(px(100f), y), Offset(px(220f), y), durationMillis = 200)
        }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput {
            val y = px(450f)
            swipe(Offset(px(220f), y), Offset(px(100f), y), durationMillis = 200)
        }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { doubleClick(Offset(px(180f), px(550f))) }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { longClick(Offset(px(180f), px(550f))) }
        settle()
        swipePage(up = false)
        assertEquals(1, tasks)
        assertEquals(1, apps)
        assertEquals(1, taps)
        assertEquals(1, openSettings)
        assertEquals(0, pageFlips)
    }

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
        val dots = compose.onNodeWithTag(PAGE_DOTS_TAG).getUnclippedBoundsInRoot()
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
            assertEquals("$size: row height $r", rowBoxes.first().height.value, r.height.value, 0.01f)
        }
        rowBoxes.lastOrNull()?.let { assertTrue("$size: last row $it inside root bottom ${root.bottom}", it.bottom <= root.bottom) }
        boxes.filter { it.first == "row" }.forEach { (_, r) ->
            assertTrue("$size: row $r left of the page dots $dots", r.right <= dots.left)
        }
        for (i in boxes.indices) for (j in i + 1 until boxes.size) {
            assertFalse("$size: ${boxes[i]} overlaps ${boxes[j]}", overlap(boxes[i].second, boxes[j].second))
        }
        checkCorners(size, root, rowBoxes)
    }

    /**
     * The home button sits in the bottom-right corner of the content below every row; the clock leaves the top right
     * free. The page dots stay level with the favorites, away from the corners, so the corners line up with the screen
     * edge margin whether or not they show.
     */
    private fun checkCorners(size: TextSize, root: DpRect, rows: List<DpRect>) {
        val margin = 16.dp
        val contentRight = root.right
        val button = compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).getUnclippedBoundsInRoot()
        assertEquals("$size: button at the right margin", (contentRight - margin).value, button.right.value, 0.5f)
        assertEquals("$size: button at the bottom margin", (root.bottom - margin).value, button.bottom.value, 0.5f)
        rows.forEach { assertTrue("$size: row $it above the button $button", it.bottom <= button.top) }
        compose.onAllNodesWithTag(HOME_FOOTER_TAG).fetchSemanticsNodes().firstOrNull()?.let {
            val footer = compose.onNodeWithTag(HOME_FOOTER_TAG).getUnclippedBoundsInRoot()
            assertEquals("$size: footer at the left margin", (root.left + margin).value, footer.left.value, 0.5f)
            assertTrue("$size: footer $footer left of the button $button", footer.right <= button.left)
        }
        val clock = compose.onNodeWithTag(HOME_CLOCK_TIME_TAG).getUnclippedBoundsInRoot()
        val freeCorner = contentRight - margin - 56.dp
        assertTrue("$size: clock $clock leaves the top right free from $freeCorner", clock.right <= freeCorner + 0.5.dp)
    }

    @Test
    fun `the top-right icon is a 48 dp LAN sharing action in the top-right corner`() {
        show(favorites(3))
        val icon = compose.onNodeWithContentDescription("LAN sharing")
        icon.assertExists()
        val root = compose.onNodeWithTag(HOME_SCREEN_TAG).getUnclippedBoundsInRoot()
        val bounds = icon.getUnclippedBoundsInRoot()
        assertEquals("right edge at the right margin", (root.right - 16.dp).value, bounds.right.value, 0.5f)
        assertEquals("top at the top margin", (root.top + 16.dp).value, bounds.top.value, 0.5f)
        assertTrue("at least 48 dp wide: $bounds", bounds.width.value >= 47.5f)
        assertTrue("at least 48 dp high: $bounds", bounds.height.value >= 47.5f)
        val firstRow = rowNodes().first().getUnclippedBoundsInRoot()
        assertTrue("icon $bounds above the first favorite $firstRow", bounds.bottom <= firstRow.top)
    }

    @Test
    fun `tapping the top-right icon opens LAN sharing once and nothing else`() {
        show(favorites(3))
        compose.onNodeWithTag(HOME_LAN_SHARING_TAG).performClick()
        settle()
        assertEquals(1, openLanSharing)
        assertEquals(0, openSettings)
        assertTrue(launched.isEmpty())
    }

    @Test
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `text size M shows 9 rows on the HiBreak with a footer note`() {
        // The note shares the bottom row with the home button, so it takes no favorite row.
        show(favorites(24), footerNote = LONG_NOTE)
        assertEquals(9, visibleLabels().size)
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("App 01", useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val style = results.single().layoutInput.style
        assertEquals("favorites are in the 32 Bold role", favoritesRole!!.fontSize, style.fontSize)
        assertEquals(FontWeight.Bold, style.fontWeight)
        assertTrue(hasDots())
        checkPageLayout(TextSize.M)
    }

    @Test
    fun `page dots show only when there is a second page`() {
        show(favorites(3), footerNote = LONG_NOTE)
        assertEquals(3, visibleLabels().size)
        assertFalse(hasDots())
        val root = compose.onNodeWithTag(HOME_SCREEN_TAG).getUnclippedBoundsInRoot()
        checkCorners(TextSize.M, root, rowNodes().map { it.getUnclippedBoundsInRoot() })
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

        val pages = compose.onAllNodesWithTag(PAGE_DOTS_TAG).fetchSemanticsNodes().size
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
        val dots = compose.onNodeWithTag(PAGE_DOTS_TAG).getBoundsInRoot()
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

        restoreSavedState(tester)
        settle()
        assertEquals(page3, visibleLabels())
        assertEquals(0, pageFlips)
    }

    @Test
    fun `tap launches once and long press opens the action menu for both layouts`() {
        for (layout in listOf(AppRowLayout.LEFT, AppRowLayout.CENTERED)) {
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
    fun `the dots stay below the clock block and keep their strip and every dot on a short last page`() {
        // 41 is prime, so whatever the rows per page, the last page holds fewer favorites than the others.
        show(favorites(41))
        val count = compose.pageDotsPosition().second
        assertTrue("41 favorites need several pages", count > 1)
        val firstRowTop = rowNodes().first().getUnclippedBoundsInRoot().top
        val shownOnFirstPage = compose.shownPageDots().size
        repeat(count) { page ->
            val strip = compose.onNodeWithTag(PAGE_DOTS_TAG).getUnclippedBoundsInRoot()
            assertTrue("page $page strip is ${strip.bottom - strip.top} tall", strip.bottom - strip.top >= 47.5.dp)
            assertTrue("page $page strip top ${strip.top} is above the rows at $firstRowTop", strip.top >= firstRowTop - 0.5.dp)
            assertEquals("page $page dots shown", shownOnFirstPage, compose.shownPageDots().size)
            compose.tapPageDots(::settle)
        }
    }

    @Test
    fun `tapping each dot on home opens its page`() {
        show(favorites(41))
        val count = compose.pageDotsPosition().second
        assertTrue("41 favorites need several pages", count >= 3)
        assertEquals((0 until count).toList(), compose.shownPageDots())
        pageFlips = 0
        for (target in (count - 1) downTo 0) {
            compose.tapPageDot(target, ::settle)
            assertEquals(target to count, compose.pageDotsPosition())
        }
        assertEquals(count, pageFlips)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `favorites at text size S end clear of the page dots on every page`() = assertFavoritesClearTheDots(TextSize.S)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `favorites at text size M end clear of the page dots on every page`() = assertFavoritesClearTheDots(TextSize.M)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `favorites at text size L end clear of the page dots on every page`() = assertFavoritesClearTheDots(TextSize.L)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `favorites at text size XL end clear of the page dots on every page`() = assertFavoritesClearTheDots(TextSize.XL)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `centred favorites at text size M end clear of the page dots on every page`() =
        assertFavoritesClearTheDots(TextSize.M, AppRowLayout.CENTERED)

    private fun assertFavoritesClearTheDots(size: TextSize, layout: AppRowLayout = AppRowLayout.LEFT) {
        // Long names fill each row to the end of its text area, where it must still clear the dots.
        val longNames = favorites(60).map { it.copy(label = LONG_NAME) }
        show(longNames, textSize = size, layout = layout)
        assertTrue("$size: dots are shown", hasDots())
        val pages = compose.pageDotsPosition().second
        assertTrue("$size: at least two pages, not $pages", pages >= 2)
        repeat(pages) {
            compose.assertTextClearsPageDots()
            compose.tapPageDots(::settle)
        }
    }

    @Test
    fun `empty favorites show the hint without swipe up text or page dots`() {
        show(emptyList())
        compose.onNodeWithText("No favorites yet").assertExists()
        // Centred on the screen, though the favorites' area ends where the page dots would begin.
        val screen = compose.onNodeWithTag(HOME_SCREEN_TAG).getUnclippedBoundsInRoot()
        val note = compose.onNodeWithText("No favorites yet").getUnclippedBoundsInRoot()
        assertEquals(((screen.left + screen.right) / 2).value, ((note.left + note.right) / 2).value, 0.5f)
        compose.onNodeWithText("Long-press an app in the list to add one.").assertExists()
        assertTrue(compose.onAllNodes(hasText("Swipe up", substring = true, ignoreCase = true)).fetchSemanticsNodes().isEmpty())
        assertFalse(hasDots())
    }
}
