package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.paging.PAGE_DOTS_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_ROWS_TAG
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app picker shows the visible apps A-Z with the app list's letter index instead of page dots. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppPickerLetterIndexTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun app(label: String, hidden: Boolean = false) =
        AppEntry(AppKey("com.example.${label.replace(' ', '.')}/.Main", 0), label, isSystemApp = false, isHidden = hidden)

    private val twoLines = "with a rather long name that wraps onto two lines"
    private val threeLines = "with a really very long name that goes on and on and so wraps onto three lines of a phone"

    /**
     * Letters A to H, four apps each, in the catalog's A-Z order, plus a hidden one. Some labels wrap onto two or
     * three lines, so the pages hold different numbers of rows.
     */
    private val labels: List<String> = ('A'..'H').flatMap { letter ->
        (1..4).map { n ->
            when {
                letter == 'B' && n in 1..2 -> "$letter app $n $threeLines"
                letter in "CF" && n == 1 -> "$letter app $n $threeLines"
                letter in "BEG" && n <= 2 -> "$letter app $n $twoLines"
                letter == 'D' && n == 4 -> "$letter app $n $threeLines"
                else -> "$letter app $n"
            }
        }
    }
    private val apps = labels.map { app(it) } + app("Z hidden app", hidden = true)

    private var picked: AppEntry? = null

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun show(content: @Composable () -> Unit = {
        AppPickerScreen("Open app", apps, onPick = { picked = it }, onBack = {})
    }) {
        compose.mainClock.autoAdvance = false
        compose.setContent { EInkTheme { PopUpHost { content() } } }
        settle()
        repeat(5) { Thread.sleep(20); settle() }
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun tagExists(tag: String) = compose.onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    /** The rows on the current page, top to bottom, with their bounds. */
    private fun pageRows() = compose.onAllNodes(
        hasAnyAncestor(hasTestTag(SETTINGS_ROWS_TAG)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
    ).fetchSemanticsNodes().map { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text } to node
    }.sortedBy { it.second.boundsInRoot.top }

    private fun pageLabels() = pageRows().map { it.first }

    /** Every page's labels from the first to the last, turning with swipes. */
    private fun allPages(): List<List<String>> {
        val pages = mutableListOf(pageLabels())
        repeat(20) {
            compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).performTouchInput { swipeUp() }
            settle()
            val next = pageLabels()
            if (next == pages.last()) return pages
            pages += next
        }
        return pages
    }

    private fun tapLetter(letter: Char) {
        compose.onNode(hasContentDescription("Jump to letter $letter")).performClick()
        settle()
    }

    @Test
    fun showsTheLetterIndexAndNoPageDots() {
        show()
        compose.onNodeWithTag(APP_PICKER_LETTER_INDEX_TAG).assertIsDisplayed()
        assertFalse(tagExists(PAGE_DOTS_TAG))
    }

    @Test
    fun indexIsATightBoldColumnLevelWithTheFirstRow() {
        show()
        val letters = compose.onAllNodes(
            hasAnyAncestor(hasTestTag(APP_PICKER_LETTER_INDEX_TAG)) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().map { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            results.single().layoutInput.text.text to results.single().layoutInput.style.fontWeight
        }
        assertEquals("index letters", ('A'..'H').map { it.toString() }, letters.map { it.first })
        letters.forEach { (letter, weight) ->
            val expected = if (letter == "A") FontWeight.Black else FontWeight.Bold
            assertEquals("letter $letter weight: expected $expected but was $weight", expected, weight)
        }
        val density = compose.density
        val slotPx = with(density) { 24.dp.toPx() }
        val slots = ('A'..'H').map {
            compose.onNode(hasContentDescription("Jump to letter $it")).fetchSemanticsNode().boundsInRoot
        }
        slots.forEachIndexed { i, slot ->
            assertEquals("slot ${'A' + i} height: expected $slotPx but was ${slot.height}", slotPx, slot.height, 1f)
        }
        val firstLabel = compose.onNode(
            hasText(pageLabels().first()) and hasAnyAncestor(hasTestTag(SETTINGS_ROWS_TAG)) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNode().boundsInRoot
        assertEquals(
            "first slot centre y ${slots.first().center.y} vs first app row label centre y ${firstLabel.center.y}",
            firstLabel.center.y,
            slots.first().center.y,
            1f,
        )
    }

    @Test
    fun listsOnlyVisibleAppsAToZ() {
        show()
        val seen = mutableListOf<String>()
        repeat(10) {
            val onPage = labels.filter { exists(it) }
            seen += onPage.filterNot { it in seen }
            compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).performTouchInput { swipeUp() }
            settle()
        }
        assertEquals(labels, seen)
        assertFalse(exists("Z hidden app"))
        assertFalse(compose.onAllNodes(hasContentDescription("Jump to letter Z")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun keepsTheOrderItIsGivenInMinusHiddenApps() {
        val given = listOf(app("Zoom"), app("Éditeur"), app("Hidden one", hidden = true), app("Alpha"), app("Mango"))
        show { AppPickerScreen("Open app", given, onPick = {}, onBack = {}) }
        assertEquals(listOf("Zoom", "Éditeur", "Alpha", "Mango"), pageLabels())
    }

    @Test
    fun tappingEachLetterLandsOnThePageHoldingItsFirstApp() {
        show()
        val pages = allPages()
        assertTrue("rows should wrap so pages differ in size", pages.map { it.size }.distinct().size > 1)
        val firsts = ('A'..'H').associateWith { letter -> labels.first { it.startsWith("$letter ") } }
        assertTrue(
            "fixture needs a letter whose first app ends a page",
            pages.any { it.last() in firsts.values },
        )
        firsts.forEach { (letter, first) ->
            tapLetter(letter)
            val shown = pageLabels()
            assertTrue("letter $letter: '$first' not in $shown", first in shown)
            assertEquals("letter $letter", pages.first { first in it }, shown)
        }
    }

    /** Each text under [tag] (unmerged tree) with whether its layout overflowed its height, i.e. a line was cut. */
    private fun textOverflows(tag: String): List<Pair<String, Boolean>> = compose.onAllNodes(
        hasAnyAncestor(hasTestTag(tag)) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().map { node ->
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        layout.layoutInput.text.text to layout.didOverflowHeight
    }

    @Test
    fun everyRowEndsInsideTheRowsAreaOnEveryPage() {
        show()
        val pages = mutableListOf<List<String>>()
        repeat(20) {
            val rows = pageRows()
            val overflows = textOverflows(SETTINGS_ROWS_TAG)
            assertEquals("every row's text is laid out", rows.size, overflows.size)
            // A Column squeezes a row that does not fit, so a cut row is seen as a text with an overflowing layout.
            overflows.filter { it.second }.let { assertTrue("cut rows ${it.map { t -> t.first }}", it.isEmpty()) }
            if (rows.map { it.first } == pages.lastOrNull()) return
            pages += rows.map { it.first }
            compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).performTouchInput { swipeUp() }
            settle()
        }
    }

    @Test
    fun appRowsAreNotChoicesSoTheyCarryNoSelectedState() {
        show()
        val rows = pageRows()
        assertTrue(rows.isNotEmpty())
        rows.forEach { (text, node) ->
            assertFalse("'$text' has Selected", node.config.contains(SemanticsProperties.Selected))
        }
    }

    @Test
    fun swipingDownOnTheFirstPageChangesNothing() {
        show()
        assertTrue(exists("A app 1"))
        compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).performTouchInput { swipeDown() }
        settle()
        assertTrue(exists("A app 1"))
    }

    @Test
    fun tappingALetterJumpsToThePageHoldingItsFirstApp() {
        show()
        assertFalse("H must not fit on the first page", exists("H app 1"))
        tapLetter('H')
        assertTrue(exists("H app 1"))
        assertFalse(exists("A app 1"))
        tapLetter('A')
        assertTrue(exists("A app 1"))
        assertFalse(exists("H app 1"))
    }

    @Test
    fun swipingUpTurnsToTheNextPageAndDownBack() {
        show()
        compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).performTouchInput { swipeUp() }
        settle()
        assertFalse(exists("A app 1"))
        compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).performTouchInput { swipeDown() }
        settle()
        assertTrue(exists("A app 1"))
    }

    @Test
    fun tappingAnAppPicksIt() {
        show()
        compose.onNode(hasText("A app 2") and hasClickAction()).performClick()
        settle()
        assertEquals("A app 2", picked?.label)
    }

    @Test
    fun withoutAppsItSaysSoAndHasNoIndex() {
        show { AppPickerScreen("Open app", emptyList(), onPick = {}, onBack = {}) }
        assertTrue(exists("No apps."))
        assertFalse(tagExists(APP_PICKER_LETTER_INDEX_TAG))
    }
}
