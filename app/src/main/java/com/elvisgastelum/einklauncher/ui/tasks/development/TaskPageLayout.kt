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
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** The parts of a task page under its project line, in order. A part is never split across pages. */
internal enum class TaskPageBlock { TITLE, STATE, EFFORT, DUE_PRIORITY }

/** How many lines the task's text may take on its page. */
internal const val TASK_PAGE_TITLE_LINES = 3

/** Between the due date and the priority when they share a row. */
internal const val TASK_PAGE_VALUE_SEPARATOR = " · "

/**
 * How a task page fits its area. [stateColumns] and [effortColumns] are how many state cells and effort chips go in a
 * row: all of them, or three (rows of 3 + 2 and 3 + 3) when the widest label or chip would not fit its cell or a cell
 * would be under the touch minimum, and two, or one, when three would not fit either. [valuesInOneRow] is false when the due date and the priority need a row each.
 * [paged] is true when the parts take more than one page: they then end where the page dots begin. [pages] lists the
 * parts of each page.
 */
internal data class TaskPageLayout(
    val stateColumns: Int,
    val effortColumns: Int,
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

/**
 * Lays out a task page whose parts go in an area [areaWidthPx] by [areaHeightPx]: first at the whole width, and when the
 * parts take more than that one page, again at the width the page dots leave ([endInsetPx] less), paged by the parts'
 * measured heights. While the area is not measured yet everything is on one page.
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
            part(VALUES_HEADER, valueRows, widthPx),
        )
        // Each part with the gap after it, in an area that much taller: the last part's gap is never needed. An area
        // not measured yet stays 0, which puts every part on one page.
        val pages = taskPages(heights.map { it + blockGap }, if (areaHeightPx > 0) areaHeightPx + blockGap else 0)
            .map { page -> page.map { TaskPageBlock.entries[it] } }
        return TaskPageLayout(stateColumns, effortColumns, valuesInOneRow, paged, pages)
    }

    val whole = arrange(areaWidthPx, paged = false)
    if (whole.pages.size <= 1) whole else arrange(areaWidthPx - endInsetPx, paged = true)
}

private fun rowsOf(count: Int, columns: Int) = (count + columns - 1) / columns
