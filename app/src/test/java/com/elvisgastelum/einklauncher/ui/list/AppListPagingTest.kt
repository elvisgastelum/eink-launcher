package com.elvisgastelum.einklauncher.ui.list

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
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
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class AppListPagingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var flips = 0
    private var closes = 0
    private var settingsOpened = 0
    private var searchFocused = 0
    private var ltr = 0
    private var rtl = 0
    private var doubleTaps = 0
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
        focusSearch: Boolean = false,
    ) {
        compose.setContent { EInkTheme { list(apps, settings, focusSearch) } }
        settle()
    }

    @androidx.compose.runtime.Composable
    private fun list(apps: List<AppEntry>, settings: LauncherSettings, focusSearch: Boolean = false) {
        ProvideLauncherGestures(
            LauncherGestureActions(
                onSwipeLeftToRight = { ltr++ },
                onSwipeRightToLeft = { rtl++ },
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
                focusSearch = focusSearch,
                onSearchFocused = { searchFocused++ },
                onClose = { closes++ },
            )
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

    private fun tapLetterSlot(slot: Int, count: Int) {
        compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).performTouchInput {
            click(Offset(width / 2f, (slot + 0.5f) * height / count))
        }
        settle()
    }

    private fun boldIndexLetters(): List<Char> = ('A'..'H').filter { letter ->
        compose.onAllNodes(
            hasAnyAncestor(hasTestTag(APP_LIST_LETTER_INDEX_TAG)) and hasText(letter.toString()) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().any { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            results.firstOrNull()?.layoutInput?.style?.fontWeight == FontWeight.Bold
        }
    }

    @Test
    fun firstPageShowsOnlyItsOwnRows() {
        show()
        assertTrue(exists("App 00"))
        val rows = rowsOnFirstPage()
        assertTrue(rows >= 1)
        assertFalse(exists("App %02d".format(rows)))
        assertFalse(exists("App 39"))
        assertFalse(exists("Settings"))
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
    }

    @Test
    fun swipeDownOnFirstPageClosesOnceWithoutFlip() {
        show()
        swipePage { swipeDown() }
        assertEquals(1, closes)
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
        assertTrue(exists("Settings"))
        assertEquals(0, closes)
    }

    @Test
    fun sidewaysSwipesAndDoubleTapRunBindingsWithoutPaging() {
        show(apps(3))
        slide(60)
        slide(-60)
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { doubleClick(Offset(width * 0.3f, height * 0.9f)) }
        settle()
        assertEquals(1, ltr)
        assertEquals(1, rtl)
        assertEquals(1, doubleTaps)
        assertEquals(0, flips)
        assertEquals(0, closes)
        assertTrue(exists("App 00"))
        assertEquals(0, launched.size)
    }

    @Test
    fun sidewaysSwipesDoNotPageOnALongList() {
        show()
        slide(60)
        slide(-60)
        assertEquals(1, ltr)
        assertEquals(1, rtl)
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
        compose.onNodeWithText("Settings").performClick()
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
        assertTrue(exists("Settings"))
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
        assertTrue(exists("Settings"))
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
        tester.emulateSavedInstanceStateRestore()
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
        tester.emulateSavedInstanceStateRestore()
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
        assertEquals(listOf('A'), boldIndexLetters())
        val rows = shownLabels(pattern).size
        // Pick a letter whose first app sits mid-page, so the tapped letter differs from the page's first-row letter.
        val slot = ('A'..'H').indexOfFirst { letter ->
            val firstIndex = all.indexOfFirst { it.label.startsWith(letter) }
            firstIndex % rows != 0 && firstIndex / rows > 0
        }
        assertTrue("fixture has a mid-page letter on a later page", slot >= 0)
        val tapped = 'A' + slot
        tapLetterSlot(slot = slot, count = 8)
        val first = shownLabels(pattern).first()
        val expectedPage = all.indexOfFirst { it.label.startsWith(tapped) } / rows
        assertEquals(all[expectedPage * rows].label, first)
        assertEquals(1, flips)
        assertEquals(listOf(tapped), boldIndexLetters())
        assertEquals(0, closes)
    }

    @Test
    fun slidingOverLetterIndexJumpsToEndLetter() {
        val all = lettered()
        show(all)
        val pattern = Regex("[A-H]x \\d\\d")
        val rows = shownLabels(pattern).size
        compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).performTouchInput {
            val x = width / 2f
            down(Offset(x, 0.5f * height / 8))
            for (slot in 1..6) moveTo(Offset(x, (slot + 0.5f) * height / 8))
            up()
        }
        settle()
        val endPage = all.indexOfFirst { it.label.startsWith("G") } / rows
        assertEquals(all[endPage * rows].label, shownLabels(pattern).first())
        assertEquals(0, closes)
        assertTrue(flips >= 1)
        val pages = listOf(0) + (0..6).map { all.indexOfFirst { a -> a.label.startsWith('A' + it) } / rows }
        assertEquals(pages.zipWithNext().count { (a, b) -> a != b }, flips)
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
    fun focusSearchFocusesFieldAndReportsOnce() {
        show(focusSearch = true)
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
        assertEquals(1, searchFocused)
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
}
