package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.EffortRules
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The task page's layout (MVP-128) on a 360 × 640 dp phone, with real text measuring: at XL every control stays a
 * 48 dp target on some page, and a state label never clips.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class DevelopmentTaskPageLayoutTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Three lines of title at XL on this screen. */
    private val longTitle = "Write the migration notes for the store version and the effort field"

    private val taps = mutableListOf<String>()

    private fun show(
        size: TextSize,
        title: String,
        priority: TaskPriority = TaskPriority.MEDIUM,
        undoBar: Boolean = false,
        timer: TaskPageTimer = TaskPageTimer(spent = "0 min", runningSince = null, running = false),
    ) {
        val task = Task(
            id = 1,
            text = title,
            priority = priority,
            dueDate = LocalDate.of(2026, 12, 11),
            order = 1,
            projectId = 2,
            state = DevelopmentState.IN_PROGRESS,
            effort = 13,
        )
        compose.setContent {
            EInkTheme(textSize = size) {
                DevelopmentTaskPage(
                    task = task,
                    projectName = "Work",
                    calendar = TaskCalendar(LocalDate.of(2026, 12, 10), WeekFields.of(Locale.US)),
                    locale = Locale.US,
                    onSetState = { taps += "state $it" },
                    onSetEffort = { taps += "effort $it" },
                    onPickDueDate = { taps += "due" },
                    onPickPriority = { taps += "priority" },
                    timer = timer,
                    onStartOrPause = { taps += "start" },
                    onAddMinutes = { taps += "minutes $it" },
                    onSetMinutes = { taps += "set" },
                    onBack = { taps += "back" },
                    bottomBar = if (undoBar) {
                        { UndoBar(undoLabel(title, DevelopmentState.IN_PROGRESS)) {} }
                    } else {
                        null
                    },
                )
            }
        }
        compose.waitForIdle()
    }

    private fun onPage(matcher: SemanticsMatcher) = matcher and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG))

    private fun found(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes()

    private fun minTargetPx() = with(compose.density) { 48.dp.toPx() }

    private fun swipeToNextPage() {
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
        }
        compose.waitForIdle()
    }

    /** The text layout of the state label [state] on the page. */
    private fun labelLayout(state: DevelopmentState): TextLayoutResult {
        val node = compose.onAllNodes(onPage(hasText(state.shortLabel())), useUnmergedTree = true).fetchSemanticsNodes()
            .single { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
        return textLayout(node)
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!.invoke(results)
        return results.single()
    }

    private fun assertShownInFull(state: DevelopmentState) {
        val label = state.shortLabel()
        val layout = labelLayout(state)
        assertEquals(label, 1, layout.lineCount)
        assertEquals(label, label.length, layout.getLineEnd(0, visibleEnd = true))
        assertTrue(label, layout.multiParagraph.intrinsics.maxIntrinsicWidth <= layout.size.width + 0.5f)
    }

    private fun stateCellBounds(state: DevelopmentState): Rect =
        found(onPage(hasText(state.shortLabel()) and hasClickAction())).single().boundsInRoot

    @Test
    fun atXlWithAThreeLineTitleAndTheUndoBarEveryControlIsA48DpTargetOnSomePage() {
        show(TextSize.XL, longTitle, undoBar = true)
        val controls = linkedMapOf<String, SemanticsMatcher>()
        DevelopmentState.entries.forEach { controls["state $it"] = onPage(hasText(it.shortLabel()) and hasClickAction()) }
        EffortRules.SCALE.forEach { controls["effort $it"] = onPage(hasTestTag(EFFORT_CHIP_TAG) and hasText("$it")) }
        controls["due"] = onPage(hasText("Fri, Dec 11") and hasClickAction())
        controls["priority"] = onPage(hasText("Medium") and hasClickAction())
        controls["back"] = onPage(hasText("Back") and hasClickAction())
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val bar = found(hasTestTag(UNDO_BAR_TAG)).single().boundsInRoot
        val tapped = linkedSetOf<String>()
        val dotsStrip = root.right - minTargetPx()
        var pagesWithNewControls = 0
        repeat(4) {
            // The project line's Back is on every page.
            assertEquals(1, found(controls.getValue("back")).size)
            if (controls.any { (name, matcher) -> name !in tapped && found(matcher).isNotEmpty() }) pagesWithNewControls++
            controls.forEach { (name, matcher) ->
                val nodes = found(matcher)
                if (name in tapped || nodes.isEmpty()) return@forEach
                val bounds = nodes.single().boundsInRoot
                assertTrue("$name is ${bounds.width} x ${bounds.height}", bounds.width >= minTargetPx() && bounds.height >= minTargetPx())
                assertTrue("$name at $bounds is off the page", bounds.left >= root.left && bounds.right <= root.right && bounds.top >= root.top)
                assertTrue("$name at $bounds is under the Undo bar at ${bar.top}", bounds.bottom <= bar.top)
                if (name != "back") assertTrue("$name at $bounds is under the page dots", bounds.right <= dotsStrip)
                compose.onNode(matcher).assertIsDisplayed().performClick()
                compose.waitForIdle()
                tapped += name
            }
            swipeToNextPage()
        }
        // Back is on every page; the rest are each on one page.
        assertEquals(controls.keys.sorted(), tapped.sorted())
        assertTrue("$pagesWithNewControls pages", pagesWithNewControls >= 2)
        // Each tap reached its control: a state sets that state, a chip that effort (13 is the task's: none).
        val expected = DevelopmentState.entries.map { "state $it" } +
            EffortRules.SCALE.map { "effort ${if (it == 13) null else it}" } + listOf("due", "priority", "back")
        assertEquals(expected.sorted(), taps.sorted())
    }

    @Test
    fun atXlOnA360DpScreenEveryStateLabelShowsInFullInARowOfThreeAndARowOfTwo() {
        show(TextSize.XL, "Plan")
        DevelopmentState.entries.forEach { assertShownInFull(it) }
        val tops = DevelopmentState.entries.map { stateCellBounds(it).top }
        assertEquals(listOf(tops[0], tops[0], tops[0]), tops.take(3))
        assertEquals(tops[3], tops[4])
        assertTrue(tops[3] > tops[0])
        DevelopmentState.entries.forEach {
            val bounds = stateCellBounds(it)
            assertTrue("$it", bounds.width >= minTargetPx() && bounds.height >= minTargetPx())
        }
    }

    /**
     * On one page, at the whole width. With the time spent part (MVP-129) a three-line title and the Undo bar take the
     * parts onto two pages at M, where the page dots' inset takes the states three to a row, as at XL.
     */
    @Test
    fun atMTheFiveStatesShareOneRowWithEveryLabelInFull() {
        show(TextSize.M, "Plan", undoBar = true)
        DevelopmentState.entries.forEach { assertShownInFull(it) }
        val tops = DevelopmentState.entries.map { stateCellBounds(it).top }
        assertEquals(List(5) { tops[0] }, tops)
    }

    @Test
    fun aShortPriorityWordIsStillA48DpTarget() {
        show(TextSize.M, "Plan", priority = TaskPriority.LOW)
        val bounds = found(onPage(hasText("Low") and hasClickAction())).single().boundsInRoot
        assertTrue("Low is ${bounds.width} x ${bounds.height}", bounds.width >= minTargetPx() && bounds.height >= minTargetPx())
    }

    @Test
    fun beforeItsAreaIsMeasuredEveryPartIsOnOnePageWithNoDots() {
        var layout: TaskPageLayout? = null
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                layout = taskPageLayout(
                    title = longTitle,
                    due = "Fri, Dec 11",
                    priority = "Medium",
                    measurer = rememberTextMeasurer(),
                    density = LocalDensity.current,
                    styles = taskPageStyles(),
                    areaWidthPx = 0,
                    areaHeightPx = 0,
                    endInsetPx = 32,
                )
            }
        }
        compose.waitForIdle()
        assertEquals(listOf(TaskPageBlock.entries.toList()), layout!!.pages)
        assertFalse(layout!!.paged)
    }

    @Test
    fun theUndoBarKeepsTheScreensBottomMargin() {
        show(TextSize.M, "Plan", undoBar = true)
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val bar = found(hasTestTag(UNDO_BAR_TAG)).single().boundsInRoot
        assertEquals(root.bottom - with(compose.density) { 16.dp.toPx() }, bar.bottom, 0.5f)
    }

    /**
     * At XL with a three-line title the Undo bar splits the parts [title, state] [effort, due · priority], and without it
     * [title, state, effort] [due · priority]. A tap that hides or shows the bar keeps the tapped part in view.
     */
    @Test
    fun whenTheUndoBarComesOrGoesThePageShownHoldsThePartJustTapped() {
        var barShown by mutableStateOf(true)
        val task = Task(id = 1, text = longTitle, dueDate = LocalDate.of(2026, 12, 11), order = 1, projectId = 2, state = DevelopmentState.IN_PROGRESS)
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                DevelopmentTaskPage(
                    task = task,
                    projectName = "Work",
                    calendar = TaskCalendar(LocalDate.of(2026, 12, 10), WeekFields.of(Locale.US)),
                    locale = Locale.US,
                    onSetState = { barShown = true },
                    onSetEffort = { barShown = false },
                    onPickDueDate = {},
                    onPickPriority = {},
                    timer = TaskPageTimer(spent = "0 min", runningSince = null, running = false),
                    onStartOrPause = {},
                    onAddMinutes = {},
                    onSetMinutes = {},
                    onBack = {},
                    bottomBar = if (barShown) {
                        { UndoBar(undoLabel(longTitle, DevelopmentState.IN_REVIEW)) {} }
                    } else {
                        null
                    },
                )
            }
        }
        compose.waitForIdle()
        val five = onPage(hasTestTag(EFFORT_CHIP_TAG) and hasText("5"))
        val review = onPage(hasText(DevelopmentState.IN_REVIEW.shortLabel()) and hasClickAction())
        assertTrue(found(five).isEmpty())
        swipeToNextPage()
        assertTrue(found(review).isEmpty())
        compose.onNode(five).performClick()
        compose.waitForIdle()
        assertTrue(found(hasTestTag(UNDO_BAR_TAG)).isEmpty())
        compose.onNode(five).assertIsDisplayed()
        // The state part is on that page too now; a state tap brings the bar back and the split back.
        compose.onNode(review).performClick()
        compose.waitForIdle()
        assertEquals(1, found(hasTestTag(UNDO_BAR_TAG)).size)
        compose.onNode(review).assertIsDisplayed()
    }

    @Test
    fun whenThreeCellsToARowStillCutALabelTheStatesTakeTwoToARow() {
        var layout: TaskPageLayout? = null
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                val density = LocalDensity.current
                // "Backlog" at XL is about 95 dp: a third of 250 dp cuts it, a half does not.
                layout = taskPageLayout(
                    title = "Plan",
                    due = "Fri, Dec 11",
                    priority = "Medium",
                    measurer = rememberTextMeasurer(),
                    density = density,
                    styles = taskPageStyles(),
                    areaWidthPx = with(density) { 250.dp.roundToPx() },
                    areaHeightPx = with(density) { 2000.dp.roundToPx() },
                    endInsetPx = with(density) { 32.dp.roundToPx() },
                )
            }
        }
        compose.waitForIdle()
        assertEquals(2, layout!!.stateColumns)
        assertEquals(3, layout!!.effortColumns)
    }

    /** The last row of the time spent part (MVP-130) fits whole on a page above the Undo bar and clear of the dots. */
    @Test
    fun atXlTheSpentEffortRowIsWhollyOnAPageAboveTheUndoBarAndNotCut() {
        show(
            TextSize.XL,
            longTitle,
            undoBar = true,
            timer = TaskPageTimer(
                spent = "16666 h 39 min",
                runningSince = "Running since 10:42",
                running = true,
                spentEffort = "≈ 13 pts",
            ),
        )
        val label = onPage(hasText(SPENT_EFFORT_LABEL))
        val value = onPage(hasText("≈ 13 pts"))
        repeat(6) { if (found(label).isEmpty()) swipeToNextPage() }
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val bar = found(hasTestTag(UNDO_BAR_TAG)).single().boundsInRoot
        val dotsStrip = root.right - minTargetPx()
        listOf(label, value).forEach { matcher ->
            val bounds = found(matcher).single().boundsInRoot
            assertTrue("$bounds is not whole on the page", bounds.left >= root.left && bounds.right <= root.right && bounds.top >= root.top)
            assertTrue("$bounds is under the Undo bar", bounds.bottom <= bar.top)
        }
        assertTrue("value is under the page dots", found(value).single().boundsInRoot.right <= dotsStrip)
        listOf(label, value).forEach { matcher ->
            val node = compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes()
                .single { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
            val layout = textLayout(node)
            assertEquals(1, layout.lineCount)
            assertFalse(layout.isLineEllipsized(0))
        }
    }
}
