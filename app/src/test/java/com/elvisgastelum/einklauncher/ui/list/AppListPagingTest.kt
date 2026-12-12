package com.elvisgastelum.einklauncher.ui.list

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.paging.PAGE_DOTS_TAG
import com.elvisgastelum.einklauncher.ui.paging.assertTextClearsPageDots
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.pageDotTag
import com.elvisgastelum.einklauncher.ui.paging.shownPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class AppListPagingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var flips = 0
    private var closes = 0
    private val launcherSettings = "E-Ink Launcher Settings"
    private var settingsOpened = 0
    private var doubleTaps = 0
    private var keyboardShows = 0
    private var keyboardHides = 0
    private val keyboard = object : SoftwareKeyboardController {
        override fun show() {
            keyboardShows++
        }

        override fun hide() {
            keyboardHides++
        }
    }
    private val launched = mutableListOf<AppEntry>()
    private val longPressed = mutableListOf<AppEntry>()
    private val density get() = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    private fun app(index: Int): AppEntry {
        val name = "App %02d".format(index)
        return AppEntry(AppKey("com.example.app$index/.Main", 0), label = name, isSystemApp = false, isHidden = false)
    }

    private fun apps(count: Int = 40) = List(count, ::app)

    /** Eight apps per letter A..H, labelled "Ax 00", "Ax 01", ... so the index has several letters. */
    private fun lettered(): List<AppEntry> = ('A'..'H').flatMap { letter ->
        List(8) { n ->
            val label = "${letter}x %02d".format(n)
            AppEntry(AppKey("com.example.$letter$n/.Main", 0), label = label, isSystemApp = false, isHidden = false)
        }
    }

    private fun show(
        apps: List<AppEntry> = apps(),
        settings: LauncherSettings = LauncherSettings(),
    ) {
        compose.setContent { EInkTheme { list(apps, settings) } }
        settle()
    }

    @androidx.compose.runtime.Composable
    private fun list(apps: List<AppEntry>, settings: LauncherSettings) {
        CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
            ProvideLauncherGestures(
                LauncherGestureActions(
                    onDoubleTap = { doubleTaps++ },
                ),
            ) {
                AppListScreen(
                    apps = apps,
                    settings = settings,
                    onLaunch = { launched += it },
                    onLongPress = { longPressed += it },
                    onOpenSettings = { settingsOpened++ },
                    onPageFlip = { flips++ },
                    onClose = { closes++ },
                )
            }
        }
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
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    private fun exists(text: String): Boolean =
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun tagExists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Labels of the app rows on screen ("App NN" or "Lx NN"), in display order. */
    private fun shownLabels(pattern: Regex = Regex("App \\d\\d")): List<String> =
        compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
            .filter { pattern.matches(it) }
            .distinct()
            .sorted()

    private fun rowsOnFirstPage(): Int = shownLabels().size

    private fun pagesFor(count: Int, rows: Int) = (count + 1 + rows - 1) / rows

    private fun swipePage(gesture: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput(gesture)
        settle()
    }

    private fun swipeNext() = swipePage { swipeUp() }

    private fun goToLastPage(count: Int = 40, rows: Int) {
        repeat(pagesFor(count, rows) - 1) { swipeNext() }
    }

    private fun slide(dxDp: Int) = swipePage {
        val start = Offset(width * 0.4f, height * 0.5f)
        swipe(start, start + Offset(dxDp * density, 0f), durationMillis = 200)
    }

    private fun letterSlotCentre(letter: Char): Offset =
        compose.onNodeWithContentDescription("Jump to letter $letter").fetchSemanticsNode().boundsInRoot.center

    private fun tapLetterSlot(slot: Int) {
        val centre = letterSlotCentre('A' + slot)
        compose.onRoot().performTouchInput { click(centre) }
        settle()
    }

    /** Font weight of each index letter shown (A..H), read from its drawn text. */
    private fun indexLetterWeights(): Map<Char, FontWeight?> = ('A'..'H').mapNotNull { letter ->
        val node = compose.onAllNodes(
            hasAnyAncestor(hasTestTag(APP_LIST_LETTER_INDEX_TAG)) and hasText(letter.toString()) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().firstOrNull() ?: return@mapNotNull null
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        letter to results.firstOrNull()?.layoutInput?.style?.fontWeight
    }.toMap()

    private fun currentIndexLetters(): List<Char> =
        indexLetterWeights().filterValues { it == FontWeight.Black }.keys.toList()

    @Test
    fun firstPageShowsOnlyItsOwnRows() {
        show()
        assertTrue(exists("App 00"))
        val rows = rowsOnFirstPage()
        assertTrue(rows >= 1)
        assertFalse(exists("App %02d".format(rows)))
        assertFalse(exists("App 39"))
        assertFalse(exists(launcherSettings))
    }

    @Test
    fun noTapZonesAndNoPageText() {
        show()
        assertFalse(exists("1 / ${pagesFor(40, rowsOnFirstPage())}"))
        assertTrue(compose.onAllNodes(hasText(" / ", substring = true)).fetchSemanticsNodes().isEmpty())
        assertFalse(tagExists("app_list_tap_zone_top"))
        assertFalse(tagExists("app_list_tap_zone_bottom"))
    }

    @Test
    fun swipeUpGoesToNextPageAndSwipeDownGoesBack() {
        show()
        val rows = rowsOnFirstPage()
        swipeNext()
        assertFalse(exists("App 00"))
        assertTrue(exists(app(rows).label))
        assertEquals(1, flips)
        swipePage { swipeDown() }
        assertTrue(exists("App 00"))
        assertFalse(exists(app(rows).label))
        assertEquals(2, flips)
        assertEquals(0, closes)
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsNotFocused()
        assertEquals(0, keyboardShows)
    }

    @Test
    fun swipeDownOnFirstPageFocusesSearchAndOpensKeyboard() {
        show()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsNotFocused()
        swipePage { swipeDown() }
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
        assertTrue("keyboard shown $keyboardShows times", keyboardShows >= 1)
        assertEquals(0, closes)
        assertEquals(0, flips)
        assertTrue(exists("App 00"))
    }

    @Test
    fun nextOnLastPageDoesNothing() {
        show()
        val rows = rowsOnFirstPage()
        goToLastPage(rows = rows)
        val atLast = flips
        assertEquals(pagesFor(40, rows) - 1, atLast)
        swipeNext()
        assertEquals(atLast, flips)
        assertTrue(exists(launcherSettings))
        assertEquals(0, closes)
    }

    @Test
    fun leftToRightClosesWhileRightToLeftDoesNothingAndDoubleTapRuns() {
        show(apps(3))
        slide(60)
        assertEquals(1, closes)
        slide(-60)
        assertEquals(1, closes)
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { doubleClick(Offset(width * 0.3f, height * 0.9f)) }
        settle()
        assertEquals(1, doubleTaps)
        assertEquals(0, flips)
        assertTrue(exists("App 00"))
        assertEquals(0, launched.size)
    }

    @Test
    fun sidewaysSwipesDoNotPageOnALongList() {
        show()
        slide(60)
        slide(-60)
        assertEquals(1, closes)
        assertEquals(0, flips)
        assertTrue(exists("App 00"))
    }

    @Test
    fun lastPageEndsWithSettingsRow() {
        var current by mutableStateOf(apps())
        compose.setContent { EInkTheme { list(current, LauncherSettings()) } }
        settle()
        // Size the list so the last page holds apps and Settings, whatever rows fit above the search field.
        val rows = rowsOnFirstPage()
        current = apps(2 * rows - 1)
        settle()
        goToLastPage(2 * rows - 1, rows)
        compose.onNodeWithText(launcherSettings).performClick()
        settle()
        assertEquals(1, settingsOpened)
        assertTrue(exists(app(2 * rows - 2).label))
    }

    @Test
    fun launchingWithoutQueryKeepsPage() {
        show()
        val rows = rowsOnFirstPage()
        swipeNext()
        compose.onNodeWithText(app(rows).label).performClick()
        settle()
        assertEquals(1, launched.size)
        assertTrue(exists(app(rows).label))
        assertFalse(exists("App 00"))
        assertEquals(1, flips)
    }

    @Test
    fun appRowTapAndLongPress() {
        show()
        compose.onNodeWithText("App 00").performClick()
        settle()
        assertEquals(listOf(app(0)), launched)
        compose.onNodeWithText("App 01").performTouchInput { longClick() }
        settle()
        assertEquals(listOf(app(1)), longPressed)
        assertEquals(0, flips)
        assertEquals(0, doubleTaps)
    }

    @Test
    fun pageClampsWhenAppsShrink() {
        var current by mutableStateOf(apps())
        compose.setContent { EInkTheme { list(current, LauncherSettings()) } }
        settle()
        val rows = rowsOnFirstPage()
        val total = pagesFor(40, rows)
        goToLastPage(rows = rows)
        current = apps(20)
        settle()
        val expected = pagesFor(20, rows)
        assertTrue(expected < total)
        assertTrue(exists(launcherSettings))
        // The clamped page is the new last page: the apps after its first row, then Settings.
        assertEquals(List(20) { "App %02d".format(it) }.drop((expected - 1) * rows), shownLabels())
        assertEquals(total - 1, flips)
    }

    @Test
    fun pageClampsWhenRowCountChanges() {
        var height by mutableStateOf(300.dp)
        compose.setContent {
            EInkTheme { Box(Modifier.height(height)) { list(apps(), LauncherSettings()) } }
        }
        settle()
        val rows = rowsOnFirstPage()
        goToLastPage(rows = rows)
        val flipsBefore = flips
        height = 600.dp
        settle()
        assertTrue(exists(launcherSettings))
        assertFalse(exists("App 00"))
        assertEquals(flipsBefore, flips)
    }

    @Test
    fun firstFrameAlreadyShowsFinalRows() {
        compose.setContent { EInkTheme { list(apps(), LauncherSettings()) } }
        compose.mainClock.advanceTimeByFrame()
        val firstFrame = shownLabels()
        settle()
        assertEquals(shownLabels(), firstFrame)
        assertTrue(firstFrame.isNotEmpty())
        assertEquals("App 00", firstFrame.first())
    }

    @Test
    fun probesAreNotInSemanticsTree() {
        show()
        assertEquals(0, compose.onAllNodesWithText("Ag").fetchSemanticsNodes().size)
    }

    @Test
    fun restoredPageSurvivesEmptyAppsWhileLoading() {
        var current by mutableStateOf(apps())
        val tester = StateRestorationTester(compose)
        tester.setContent { EInkTheme { list(current, LauncherSettings()) } }
        settle()
        val rows = rowsOnFirstPage()
        swipeNext()
        assertEquals(app(rows).label, shownLabels().first())
        current = emptyList()
        settle()
        restoreSavedState(tester)
        settle()
        current = apps()
        settle()
        assertEquals(app(rows).label, shownLabels().first())
    }

    @Test
    fun twoFlipsBeforeRecompositionAreTwoChanges() {
        show()
        val rows = rowsOnFirstPage()
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeUp() }
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeUp() }
        settle()
        assertEquals(app(2 * rows).label, shownLabels().first())
        assertEquals(2, flips)
    }

    @Test
    fun pageSurvivesRecreation() {
        val tester = StateRestorationTester(compose)
        tester.setContent { EInkTheme { list(apps(), LauncherSettings()) } }
        settle()
        val rows = rowsOnFirstPage()
        swipeNext()
        restoreSavedState(tester)
        settle()
        assertEquals(app(rows).label, shownLabels().first())
        assertTrue(compose.onAllNodes(hasTestTag(APP_LIST_PAGE_TAG)).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun letterIndexIsShownWithoutQueryAndJumpsOnTap() {
        val all = lettered()
        show(all)
        val pattern = Regex("[A-H]x \\d\\d")
        compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).assertIsDisplayed()
        assertFalse(tagExists(APP_LIST_PAGE_DOTS_TAG))
        assertEquals(listOf('A'), currentIndexLetters())
        indexLetterWeights().filterKeys { it != 'A' }.forEach { (letter, weight) ->
            assertEquals("letter $letter weight: expected Bold but was $weight", FontWeight.Bold, weight)
        }
        val rows = shownLabels(pattern).size
        // Pick a letter whose first app sits mid-page, so the tapped letter differs from the page's first-row letter.
        val slot = ('A'..'H').indexOfFirst { letter ->
            val firstIndex = all.indexOfFirst { it.label.startsWith(letter) }
            firstIndex % rows != 0 && firstIndex / rows > 0
        }
        assertTrue("fixture has a mid-page letter on a later page", slot >= 0)
        val tapped = 'A' + slot
        tapLetterSlot(slot = slot)
        val first = shownLabels(pattern).first()
        val expectedPage = all.indexOfFirst { it.label.startsWith(tapped) } / rows
        assertEquals(all[expectedPage * rows].label, first)
        assertEquals(1, flips)
        assertEquals(listOf(tapped), currentIndexLetters())
        assertEquals(0, closes)
    }

    @Test
    fun slidingOverLetterIndexJumpsToEndLetter() {
        val all = lettered()
        show(all)
        val pattern = Regex("[A-H]x \\d\\d")
        val rows = shownLabels(pattern).size
        val centres = ('A'..'G').map { letterSlotCentre(it) }
        compose.onRoot().performTouchInput {
            down(centres.first())
            centres.drop(1).forEach { moveTo(it) }
            up()
        }
        settle()
        val endPage = all.indexOfFirst { it.label.startsWith("G") } / rows
        assertEquals(all[endPage * rows].label, shownLabels(pattern).first())
        assertEquals(0, closes)
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsNotFocused()
        assertEquals(0, keyboardShows)
        assertTrue(flips >= 1)
        val pages = listOf(0) + (0..6).map { all.indexOfFirst { a -> a.label.startsWith('A' + it) } / rows }
        assertEquals(pages.zipWithNext().count { (a, b) -> a != b }, flips)
    }

    @Test
    fun slideOverLetterIndexThatDriftsSidewaysTriggersNothing() {
        show(lettered())
        val b = letterSlotCentre('B')
        val d = letterSlotCentre('D')
        compose.onRoot().performTouchInput {
            down(b)
            moveTo(d)
            moveTo(d - Offset(80 * density, 0f))
            up()
        }
        settle()
        assertEquals(0, closes)
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsNotFocused()
        assertEquals(0, keyboardShows)
    }

    @Test
    fun indexIsATightColumnLevelWithTheFirstRow() {
        show(lettered())
        val slot = compose.onNodeWithContentDescription("Jump to letter A").fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithText(shownLabels(Regex("[A-H]x \\d\\d")).first(), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("A slot height: expected ${24 * density} but was ${slot.height}", 24 * density, slot.height, 1f)
        assertEquals(
            "A slot centre y ${slot.center.y} vs first row label centre y ${label.center.y}",
            label.center.y,
            slot.center.y,
            1f,
        )
    }

    @Test
    fun searchPageDotsAreAFortyEightDpStripFlushRightWithTheDotsSixteenDpIn() {
        show()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("App")
        settle()
        val screen = compose.onNodeWithTag(APP_LIST_SCREEN_TAG).fetchSemanticsNode().boundsInRoot
        val strip = compose.onNodeWithTag(PAGE_DOTS_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals("strip width: expected ${48 * density} but was ${strip.width}", 48 * density, strip.width, 1f)
        assertEquals("strip right edge: expected ${screen.right} but was ${strip.right}", screen.right, strip.right, 1f)
        val shown = compose.shownPageDots()
        assertTrue("the search result dots are drawn", shown.isNotEmpty())
        shown.forEach { page ->
            val dot = compose.onNodeWithTag(pageDotTag(page), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(
                "page dot $page right edge: expected ${screen.right - 16 * density} but was ${dot.right}",
                screen.right - 16 * density,
                dot.right,
                1f,
            )
        }
    }

    @Test
    fun tappingTheSearchPageDotsTurnsToTheNextPage() {
        show()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("App")
        settle()
        // Learn the second page's first result by swiping, then return to the first page.
        swipeNext()
        val expected = shownLabels().first()
        swipePage { swipeDown() }
        val flipsBefore = flips
        assertTrue("first page is shown again", exists("App 00"))
        compose.tapPageDots(::settle)
        assertEquals(expected, shownLabels().first())
        assertEquals(flipsBefore + 1, flips)
    }

    @Test
    fun typingHidesIndexAndShowsDotsThenClearingBringsIndexBack() {
        show()
        compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("App")
        settle()
        assertFalse(tagExists(APP_LIST_LETTER_INDEX_TAG))
        compose.onNodeWithTag(APP_LIST_PAGE_DOTS_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextReplacement("")
        settle()
        compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).assertIsDisplayed()
        assertFalse(tagExists(APP_LIST_PAGE_DOTS_TAG))
    }

    private fun rowAndLabel(text: String): Pair<androidx.compose.ui.geometry.Rect, androidx.compose.ui.geometry.Rect> =
        compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot to
            compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun leftRowsStartTheLabelAtTheRowStart() {
        show(settings = LauncherSettings(appRowLayout = AppRowLayout.LEFT))
        val (row, label) = rowAndLabel("App 00")
        assertEquals(row.left, label.left, 1f)
    }

    @Test
    fun centeredRowsCentreTheLabel() {
        show(settings = LauncherSettings(appRowLayout = AppRowLayout.CENTERED))
        assertTrue(exists("App 00"))
        val (row, label) = rowAndLabel("App 00")
        assertEquals(row.center.x, label.center.x, 1f)
    }

    @Test
    // Real font metrics: at S the line height, not 1.3 x the size, sets the row.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun rowsFollowTheMeasuredPitchAndFillThePageAtEveryTextSize() {
        // App list rows are 1.3 x their text size (24, 28, 32 and 40 sp), never shorter than their line height:
        // the line height sets S.
        val pitch = mapOf(TextSize.S to 32f, TextSize.M to 36.4f, TextSize.L to 41.6f, TextSize.XL to 52f)
        var size by mutableStateOf(TextSize.M)
        compose.setContent { EInkTheme(textSize = size) { list(apps(), LauncherSettings()) } }
        for (current in TextSize.entries) {
            size = current
            settle()
            val expected = pitch.getValue(current) * density
            val rows = shownLabels().map { compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }.sortedBy { it.top }
            assertTrue("rows at $current", rows.size >= 2)
            rows.forEach { assertEquals("row height at $current", expected, it.height, 1f) }
            rows.zipWithNext().forEach { (a, b) -> assertEquals("row pitch at $current", expected, b.top - a.top, 1f) }
            // The page holds as many rows as the pitch fits: one more would cross its bottom.
            val page = compose.onNodeWithTag(APP_LIST_PAGE_TAG).fetchSemanticsNode().boundsInRoot
            assertTrue("last row inside the page at $current", rows.last().bottom <= page.bottom + 1f)
            assertTrue("one more row would not fit at $current", rows.last().bottom + expected > page.bottom)
        }
    }

    @Test
    fun everythingFitsAtEveryTextSize() {
        var size by mutableStateOf(TextSize.M)
        compose.setContent { EInkTheme(textSize = size) { list(lettered(), LauncherSettings()) } }
        val screenWidth = 360 * density
        val screenHeight = 640 * density
        for (current in TextSize.entries) {
            size = current
            settle()
            val labels = shownLabels(Regex("[A-H]x \\d\\d"))
            assertTrue("rows at $current", labels.isNotEmpty())
            labels.forEach { label ->
                val bounds = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
                assertTrue("$label left at $current", bounds.left >= 0f)
                assertTrue("$label top at $current", bounds.top >= 0f)
                assertTrue("$label right at $current", bounds.right <= screenWidth)
                assertTrue("$label bottom at $current", bounds.bottom <= screenHeight)
            }
            compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).assertIsDisplayed()
            listOf(SEARCH_FIELD_TAG, APP_LIST_LETTER_INDEX_TAG).forEach { tag ->
                val bounds = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertTrue("$tag left at $current", bounds.left >= 0f)
                assertTrue("$tag top at $current", bounds.top >= 0f)
                assertTrue("$tag right at $current", bounds.right <= screenWidth)
                assertTrue("$tag bottom at $current", bounds.bottom <= screenHeight)
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun searchResultsEndClearOfThePageDotsOnEveryPageAtEveryTextSize() {
        var size by mutableStateOf(TextSize.M)
        compose.setContent { EInkTheme(textSize = size) { list(apps(80).map { it.copy(label = "${it.label} " + "W".repeat(60)) }, LauncherSettings()) } }
        settle()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("App")
        settle()
        for (current in TextSize.entries) {
            size = current
            settle()
            assertTrue("dots are shown at $current", compose.hasPageDots())
            val pages = compose.pageDotsPosition().second
            assertTrue("at least two pages at $current, not $pages", pages >= 2)
            repeat(pages) {
                compose.assertTextClearsPageDots()
                compose.tapPageDots(::settle)
            }
        }
    }

    @Test
    fun rowsUseTheAppListRoleAtSizeM() {
        show()
        val node = compose.onNode(
            hasText("App 00") and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val style = results.first().layoutInput.style
        assertEquals(28.sp, style.fontSize)
        assertEquals(FontWeight.Bold, style.fontWeight)
    }

    @Test
    fun rowsStartAtTheLeftMarginAndTheIndexSitsAtTheRightEdge() {
        show()
        val text = compose.onNodeWithText("App 00").fetchSemanticsNode().boundsInRoot
        assertEquals(16 * density, text.left, density)
        val index = compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals(360 * density, index.right, density)
    }

    @Test
    fun indexSitsAsDesign03DrawsItClearOfTheFieldTheRowsAndTheDots() {
        show(lettered())
        val screen = compose.onNodeWithTag(APP_LIST_SCREEN_TAG).fetchSemanticsNode().boundsInRoot
        val field = compose.onNodeWithTag(SEARCH_FIELD_TAG).fetchSemanticsNode().boundsInRoot
        val index = compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).fetchSemanticsNode().boundsInRoot
        val firstRow = compose.onNodeWithText("Ax 00").fetchSemanticsNode().boundsInRoot
        fun slot(letter: Char) =
            compose.onNodeWithContentDescription("Jump to letter $letter").fetchSemanticsNode().boundsInRoot
        fun glyph(letter: Char) = compose.onNode(
            hasAnyAncestor(hasTestTag(APP_LIST_LETTER_INDEX_TAG)) and hasText(letter.toString()) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNode().boundsInRoot
        // Design 03 (screens.html `.az`) at text size M, 0.72 CSS px per dp: a 15.5 px line plus a 1 px gap.
        val pitch = (15.5f + 1f) / 0.72f * density
        assertEquals("touch column width", 48 * density, index.width, 1f)
        assertEquals("touch column right edge", screen.right, index.right, 1f)
        ('A'..'H').forEach { letter ->
            assertEquals("$letter centre, 16 dp in from the right edge", screen.right - 16 * density, glyph(letter).center.x, density)
        }
        assertEquals("pitch", pitch, (slot('H').center.y - slot('A').center.y) / 7, 0.25f * density)
        assertEquals("A centred on the first row", firstRow.center.y, slot('A').center.y, density)
        assertEquals("index top, half a pitch above the first row's centre", firstRow.center.y - pitch / 2, slot('A').top, density)
        assertTrue("index top ${slot('A').top} below the search field ${field.bottom}", slot('A').top >= field.bottom)
        assertTrue("rows end ${firstRow.right} before the touch column ${index.left}", firstRow.right <= index.left + 0.5f)

        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("x")
        settle()
        assertFalse("the index hides while the dots show", tagExists(APP_LIST_LETTER_INDEX_TAG))
        val strip = compose.onNodeWithTag(APP_LIST_PAGE_DOTS_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals("dot strip left, where the index's column was", index.left, strip.left, 1f)
        assertEquals("dot strip right, where the index's column was", index.right, strip.right, 1f)
    }
}
