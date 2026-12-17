package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.EffortRules
import com.elvisgastelum.einklauncher.ui.tasks.TASK_CHECKBOX_SIZE
import com.elvisgastelum.einklauncher.ui.tasks.taskPages
import com.elvisgastelum.einklauncher.ui.tasks.timer.spentText
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** The parts of a task page under its project line, in order. A part is never split across pages. */
internal enum class TaskPageBlock { TITLE, STATE, EFFORT, TIME, DUE_PRIORITY }

/** How many lines the task's text may take on its page. */
internal const val TASK_PAGE_TITLE_LINES = 3

/** Between the due date and the priority when they share a row. */
internal const val TASK_PAGE_VALUE_SEPARATOR = " · "

/**
 * How a task page fits its area. [stateColumns] and [effortColumns] are how many state cells and effort chips go in a
 * row: all of them, or three (rows of 3 + 2 and 3 + 3) when the widest label or chip would not fit its cell or a cell
 * would be under the touch minimum, and two, or one, when three would not fit either. The time spent buttons (MVP-129)
 * take their own width, the first one [timerFirstWidthPx] (Start task or Pause, whichever is wider), and go in
 * [timerRows] (their indexes in [timerButtons]), as many to a row as fit. [valuesInOneRow] is false when the due date
 * and the priority need a row each.
 * [paged] is true when the parts take more than one page: they then end where the page dots begin. [pages] lists the
 * parts of each page.
 */
internal data class TaskPageLayout(
    val stateColumns: Int,
    val effortColumns: Int,
    val timerRows: List<List<Int>>,
    val timerFirstWidthPx: Int,
    val valuesInOneRow: Boolean,
    val paged: Boolean,
    val pages: List<List<TaskPageBlock>>,
)

/** What a task page is drawn and measured with. */
internal data class TaskPageStyles(
    val title: TextStyle,
    val header: TextStyle,
    val label: TextStyle,
    val chip: TextStyle,
    val value: TextStyle,
    /** The time spent total (MVP-129). */
    val total: TextStyle,
    /** Between the time spent buttons in a row. */
    val buttonGap: Dp,
    /** Between the parts. */
    val blockGap: Dp,
    /** Between a part's header and its rows, and between its rows. */
    val rowGap: Dp,
    val chipPaddingX: Dp,
    val chipPaddingY: Dp,
    val box: Dp,
    val minTarget: Dp,
)

@Composable
internal fun taskPageStyles() = TaskPageStyles(
    title = EInkTheme.typography.title,
    header = EInkTheme.typography.sectionHeader,
    label = EInkTheme.typography.label,
    chip = EInkTheme.typography.action,
    value = EInkTheme.typography.value,
    total = EInkTheme.typography.title,
    buttonGap = EInkTheme.spacing.XS,
    blockGap = EInkTheme.spacing.M,
    rowGap = EInkTheme.spacing.S,
    chipPaddingX = EInkTheme.spacing.S,
    chipPaddingY = EInkTheme.spacing.XS,
    box = TASK_CHECKBOX_SIZE,
    minTarget = EInkTheme.sizes.MinTouchTarget,
)

internal const val STATE_HEADER = "STATE"
internal const val EFFORT_HEADER = "PLANNED EFFORT"
internal const val VALUES_HEADER = "DUE · PRIORITY"

// Time spent (MVP-129).
internal const val TIME_HEADER = "TIME SPENT"
internal const val START_TASK = "Start task"
internal const val PAUSE_TASK = "Pause"
internal const val MINUS_FIVE = "−5"
internal const val PLUS_FIVE = "+5"
internal const val SET_MINUTES = "Set…"

/** The time spent buttons, in order: Start task or Pause, then −5, +5 and Set…. */
internal fun timerButtons(running: Boolean): List<String> =
    listOf(if (running) PAUSE_TASK else START_TASK, MINUS_FIVE, PLUS_FIVE, SET_MINUTES)

/**
 * Lays out a task page whose parts go in an area [areaWidthPx] by [areaHeightPx]: first at the whole width, and when the
 * parts take more than that one page, again at the width the page dots leave ([endInsetPx] less), paged by the parts'
 * measured heights. While the area is not measured yet everything is on one page. The time spent part shows [spent]
 * and, while the timer runs, [runningSince] under it; its last row, under the buttons, is [spentEffort] when not null.
 */
internal fun taskPageLayout(
    title: String,
    due: String,
    priority: String,
    measurer: TextMeasurer,
    density: Density,
    styles: TaskPageStyles,
    areaWidthPx: Int,
    areaHeightPx: Int,
    endInsetPx: Int,
    spent: String = spentText(0),
    runningSince: String? = null,
    spentEffort: String? = null,
): TaskPageLayout = with(density) {
    val minTarget = styles.minTarget.roundToPx()
    val rowGap = styles.rowGap.roundToPx()
    val blockGap = styles.blockGap.roundToPx()

    fun measure(text: String, style: TextStyle, widthPx: Int? = null, maxLines: Int = Int.MAX_VALUE) = measurer.measure(
        text = text,
        style = style,
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
        constraints = if (widthPx == null) Constraints() else Constraints(maxWidth = widthPx.coerceAtLeast(0)),
        density = density,
    ).size

    // All the cells in one row when the widest fits its share of the width and that share is a touch target; else three
    // to a row, else two, else one.
    fun columns(count: Int, widestPx: Int, widthPx: Int): Int = listOf(count, 3, 2).firstOrNull { columns ->
        val cell = widthPx / columns
        cell >= minTarget && widestPx <= cell
    } ?: 1

    // A part: its header, then its rows, each [rowGap] under the one before.
    fun part(header: String, rows: List<Int>, widthPx: Int) =
        measure(header, styles.header, widthPx).height + rows.sumOf { rowGap + it }

    fun arrange(widthPx: Int, paged: Boolean): TaskPageLayout {
        val labels = DevelopmentState.entries.map { it.shortLabel() }
        val stateColumns = columns(labels.size, labels.maxOf { measure(it, styles.label).width }, widthPx)
        val stateRow = maxOf(minTarget, styles.box.roundToPx() + measure(labels.first(), styles.label, maxLines = 1).height)
        val chipPadding = 2 * styles.chipPaddingX.roundToPx()
        val scale = EffortRules.SCALE
        val effortColumns = columns(scale.size, scale.maxOf { measure("$it", styles.chip).width + chipPadding }, widthPx)
        val chipRow = maxOf(minTarget, measure("${scale.last()}", styles.chip).height + 2 * styles.chipPaddingY.roundToPx())
        // Time spent: each button as wide as its chip, at least a touch target; the first as wide as the wider of Start
        // task and Pause, so both share one layout.
        fun buttonWidth(vararg labels: String) =
            maxOf(minTarget, labels.maxOf { measure(it, styles.chip).width } + chipPadding)
        val timerFirstWidth = buttonWidth(START_TASK, PAUSE_TASK)
        val timerWidths = listOf(timerFirstWidth) + timerButtons(running = false).drop(1).map { buttonWidth(it) }
        val timerRows = flowRows(widths = timerWidths, widthPx = widthPx, gap = styles.buttonGap.roundToPx())
        val buttonRow = maxOf(
            minTarget,
            (timerButtons(running = false) + PAUSE_TASK).maxOf { measure(it, styles.chip).height } +
                2 * styles.chipPaddingY.roundToPx(),
        )
        val timeRows = listOf(measure(spent, styles.total, widthPx).height) +
            listOfNotNull(runningSince?.let { measure(it, styles.label, widthPx).height }) +
            List(timerRows.size) { buttonRow } +
            // The spent effort row: one line, as tall as the taller of its label and value.
            listOfNotNull(
                spentEffort?.let {
                    maxOf(
                        measure(SPENT_EFFORT_LABEL, styles.value, maxLines = 1).height,
                        measure(it, styles.value, maxLines = 1).height,
                    )
                },
            )
        val dueSize = measure(due, styles.value)
        val prioritySize = measure(priority, styles.value)
        val separator = measure(TASK_PAGE_VALUE_SEPARATOR, styles.value)
        val valuesInOneRow =
            maxOf(minTarget, dueSize.width) + separator.width + maxOf(minTarget, prioritySize.width) <= widthPx
        val valueRows = if (valuesInOneRow) {
            listOf(maxOf(minTarget, dueSize.height, separator.height, prioritySize.height))
        } else {
            listOf(due, priority).map { maxOf(minTarget, measure(it, styles.value, widthPx).height) }
        }
        val heights = listOf(
            measure(title, styles.title, widthPx, TASK_PAGE_TITLE_LINES).height,
            part(STATE_HEADER, List(rowsOf(labels.size, stateColumns)) { stateRow }, widthPx),
            part(EFFORT_HEADER, List(rowsOf(scale.size, effortColumns)) { chipRow }, widthPx),
            part(TIME_HEADER, timeRows, widthPx),
            part(VALUES_HEADER, valueRows, widthPx),
        )
        // Each part with the gap after it, in an area that much taller: the last part's gap is never needed. An area
        // not measured yet stays 0, which puts every part on one page.
        val pages = taskPages(heights.map { it + blockGap }, if (areaHeightPx > 0) areaHeightPx + blockGap else 0)
            .map { page -> page.map { TaskPageBlock.entries[it] } }
        return TaskPageLayout(
            stateColumns = stateColumns,
            effortColumns = effortColumns,
            timerRows = timerRows,
            timerFirstWidthPx = timerFirstWidth,
            valuesInOneRow = valuesInOneRow,
            paged = paged,
            pages = pages,
        )
    }

    val whole = arrange(areaWidthPx, paged = false)
    if (whole.pages.size <= 1) whole else arrange(areaWidthPx - endInsetPx, paged = true)
}

private fun rowsOf(count: Int, columns: Int) = (count + columns - 1) / columns

/** Items [widths] wide, [gap] apart, in rows no wider than [widthPx]: their indexes per row; one too wide is alone. */
internal fun flowRows(widths: List<Int>, widthPx: Int, gap: Int): List<List<Int>> {
    val rows = mutableListOf<MutableList<Int>>()
    var used = 0
    widths.forEachIndexed { index, width ->
        val row = rows.lastOrNull()
        if (row != null && used + gap + width <= widthPx) {
            row += index
            used += gap + width
        } else {
            rows += mutableListOf(index)
            used = width
        }
    }
    return rows
}
