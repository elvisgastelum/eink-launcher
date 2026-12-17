package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.EffortRules
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.TimerRules
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.PagedTextEndInset
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.tasks.dueLabel
import com.elvisgastelum.einklauncher.ui.theme.EInkRadii
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.util.Locale

/**
 * A Development task's page (MVP-128), shown instead of the list: the [projectName], followed by "› [epicName]" when
 * the task is in an epic (MVP-131), with Back ([onBack]), then the
 * task's text, its five state boxes (tap one to call [onSetState]), the planned effort chips 1 2 3 5 8 13 (a tap calls
 * [onSetEffort] with the points, a tap on the chosen one with null), and the due date ([onPickDueDate]) and priority
 * ([onPickPriority]) values. The optional [bottomBar] (the Undo bar) ends the page.
 *
 * Between the effort and the due date, the time spent (MVP-129, design page 02): the [timer]'s total in whole minutes,
 * "Running since h:mm" while it runs, then Start task or Pause ([onStartOrPause], filled), −5 and +5 ([onAddMinutes]
 * with the minutes to add) and Set… ([onSetMinutes]), outlined.
 *
 * Nothing scrolls or animates: when the parts do not fit, they page like the list ([PagedScreen]), each part whole on a
 * page, with the project line and Back on every page. The states and the chips go three to a row (or two, or one) when a
 * label or chip would not fit its share of one row, so every control stays a whole 48 dp target ([taskPageLayout]).
 */
@Composable
internal fun DevelopmentTaskPage(
    task: Task,
    projectName: String,
    epicName: String? = null,
    calendar: TaskCalendar,
    locale: Locale,
    onSetState: (DevelopmentState) -> Unit,
    onSetEffort: (Int?) -> Unit,
    onPickDueDate: () -> Unit,
    onPickPriority: () -> Unit,
    timer: TaskPageTimer,
    onStartOrPause: () -> Unit,
    onAddMinutes: (Int) -> Unit,
    onSetMinutes: () -> Unit,
    onBack: () -> Unit,
    bottomBar: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val styles = taskPageStyles()
    val due = dueLabel(task, calendar, locale) ?: "No date"
    val priority = priorityWord(task.priority)
    // The parts' area, below the project line: measured, then paged by the parts' heights.
    var area by remember { mutableStateOf(IntSize.Zero) }
    val endInset = with(density) { PagedTextEndInset.roundToPx() }
    val timerTexts = Triple(timer.spent, timer.runningSince, timer.spentEffort)
    val layout = remember(task.text, due, priority, area, styles, density, measurer, endInset, timerTexts) {
        taskPageLayout(
            title = task.text,
            due = due,
            priority = priority,
            measurer = measurer,
            density = density,
            styles = styles,
            areaWidthPx = area.width,
            areaHeightPx = area.height,
            endInsetPx = endInset,
            spent = timer.spent,
            runningSince = timer.runningSince,
            spentEffort = timer.spentEffort,
        )
    }
    // Each task's page opens on its first page.
    var page by rememberSaveable(task.id) { mutableIntStateOf(0) }
    // The part last tapped, until the next page turn. A tap can hide or bring back the Undo bar, which splits the parts
    // again: the page shown is then the one that holds that part, as the list follows the task just changed.
    var tapped by remember(task.id) { mutableStateOf<TaskPageBlock?>(null) }
    var split by remember { mutableStateOf(layout.pages) }
    val followPage = tapped?.let { part -> layout.pages.indexOfFirst { part in it }.takeIf { it >= 0 } }
    val current = if (layout.pages != split && followPage != null) followPage else page
    SideEffect {
        if (layout.pages != split) {
            split = layout.pages
            page = current
        }
    }
    // The Undo bar keeps the screen's bottom margin under it, as on the list.
    Column(modifier.fillMaxSize().testTag(TASK_PAGE_TAG).padding(bottom = space)) {
        PagedScreen(
            pageCount = layout.pages.size,
            currentPage = current,
            onPageChange = {
                tapped = null
                page = it
            },
            modifier = Modifier.weight(1f),
        ) { shown ->
            Column(Modifier.fillMaxSize().padding(start = space, top = space, end = space)) {
                Header(projectName = projectName, epicName = epicName, onBack = onBack)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = styles.blockGap)
                        .onSizeChanged { area = it },
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .then(if (layout.paged) Modifier.pagedText() else Modifier),
                        verticalArrangement = Arrangement.spacedBy(styles.blockGap),
                    ) {
                        layout.pages.getOrNull(shown).orEmpty().forEach { block ->
                            when (block) {
                                TaskPageBlock.TITLE -> Text(
                                    text = task.text,
                                    style = styles.title,
                                    color = EInkTheme.colors.content,
                                    maxLines = TASK_PAGE_TITLE_LINES,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TaskPageBlock.STATE -> StatePart(task, layout.stateColumns, styles) {
                                    tapped = block
                                    onSetState(it)
                                }
                                TaskPageBlock.EFFORT -> EffortPart(task, layout.effortColumns, styles) {
                                    tapped = block
                                    onSetEffort(it)
                                }
                                TaskPageBlock.TIME -> TimePart(
                                    timer = timer,
                                    rows = layout.timerRows,
                                    firstWidth = with(density) { layout.timerFirstWidthPx.toDp() },
                                    styles = styles,
                                    onButton = { index ->
                                        tapped = block
                                        when (index) {
                                            0 -> onStartOrPause()
                                            1 -> onAddMinutes(-TimerRules.STEP_MINUTES)
                                            2 -> onAddMinutes(TimerRules.STEP_MINUTES)
                                            else -> onSetMinutes()
                                        }
                                    },
                                )
                                TaskPageBlock.DUE_PRIORITY -> ValuesPart(
                                    due = due,
                                    priority = priority,
                                    oneRow = layout.valuesInOneRow,
                                    styles = styles,
                                    onPickDueDate = {
                                        tapped = block
                                        onPickDueDate()
                                    },
                                    onPickPriority = {
                                        tapped = block
                                        onPickPriority()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        bottomBar?.invoke()
    }
}

private fun priorityWord(priority: TaskPriority): String = when (priority) {
    TaskPriority.HIGH -> "High"
    TaskPriority.MEDIUM -> "Medium"
    TaskPriority.LOW -> "Low"
}

/** The project line and Back, on every page. */
@Composable
private fun Header(projectName: String, epicName: String?, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = EInkTheme.sizes.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val name: @Composable (String, Modifier) -> Unit = { text, modifier ->
            Text(
                text = text,
                style = EInkTheme.typography.sectionHeader,
                color = EInkTheme.colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier,
            )
        }
        // The names share the width left of Back, each cut with an ellipsis; the marker is never cut (MVP-131).
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            name(projectName, Modifier.weight(1f, fill = false))
            if (epicName != null) {
                name(" › ", Modifier.clearAndSetSemantics {})
                name(epicName, Modifier.weight(1f, fill = false))
            }
        }
        TextAction("Back", onClick = onBack)
    }
}

/** A part: its [header], then its rows, [TaskPageStyles.rowGap] apart, as [taskPageLayout] measures it. */
@Composable
private fun Part(header: String, styles: TaskPageStyles, rows: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(styles.rowGap)) {
        Text(text = header, style = styles.header, color = EInkTheme.colors.content)
        rows()
    }
}

/** Rows of [columns] equal cells; a short last row keeps the cells' width and leaves the rest empty. */
@Composable
private fun <T> Grid(items: List<T>, columns: Int, cell: @Composable (T, Modifier) -> Unit) {
    items.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { cell(it, Modifier.weight(1f)) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun StatePart(task: Task, columns: Int, styles: TaskPageStyles, onSetState: (DevelopmentState) -> Unit) {
    val shown = DevelopmentStateRules.stateOf(task)
    Part(STATE_HEADER, styles) {
        Grid(DevelopmentState.entries, columns) { state, modifier ->
            StateCell(state, selected = state == shown, styles = styles, onClick = { onSetState(state) }, modifier = modifier)
        }
    }
}

@Composable
private fun EffortPart(task: Task, columns: Int, styles: TaskPageStyles, onSetEffort: (Int?) -> Unit) {
    Part(EFFORT_HEADER, styles) {
        Grid(EffortRules.SCALE, columns) { points, modifier ->
            EffortChip(
                points = points,
                selected = points == task.effort,
                styles = styles,
                onClick = { onSetEffort(if (points == task.effort) null else points) },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ValuesPart(
    due: String,
    priority: String,
    oneRow: Boolean,
    styles: TaskPageStyles,
    onPickDueDate: () -> Unit,
    onPickPriority: () -> Unit,
) {
    Part(VALUES_HEADER, styles) {
        if (oneRow) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ValueButton(due, styles, onPickDueDate)
                Text(TASK_PAGE_VALUE_SEPARATOR, style = styles.value, color = EInkTheme.colors.content)
                ValueButton(priority, styles, onPickPriority)
            }
        } else {
            ValueButton(due, styles, onPickDueDate)
            ValueButton(priority, styles, onPickPriority)
        }
    }
}

/** One state's cell: its [StateBox] with the short label under it, a 48 dp radio target. */
@Composable
private fun StateCell(
    state: DevelopmentState,
    selected: Boolean,
    styles: TaskPageStyles,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .heightIn(min = styles.minTarget)
            .noMotionClickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StateBox(state)
        Text(
            text = state.shortLabel(),
            style = styles.label,
            color = EInkTheme.colors.content,
            textAlign = TextAlign.Center,
            maxLines = 1,
            textDecoration = if (selected) TextDecoration.Underline else null,
        )
    }
}

/** One planned effort chip in a 48 dp radio target: filled when chosen, outlined otherwise. */
@Composable
private fun EffortChip(
    points: Int,
    selected: Boolean,
    styles: TaskPageStyles,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = EInkTheme.colors
    val shape = RoundedCornerShape(EInkRadii.S)
    Box(
        modifier
            .heightIn(min = styles.minTarget)
            .testTag(EFFORT_CHIP_TAG)
            .noMotionClickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = points.toString(),
            style = styles.chip,
            color = if (selected) colors.background else colors.content,
            maxLines = 1,
            modifier = Modifier
                .background(if (selected) colors.content else colors.background, shape)
                .border(EInkSizes.Hairline, colors.content, shape)
                .padding(horizontal = styles.chipPaddingX, vertical = styles.chipPaddingY),
        )
    }
}

/**
 * What the task page's time spent part shows (MVP-129): the [spent] total, and [runningSince] while it [running]; and
 * (MVP-130) [spentEffort], the points those minutes are worth, as the last row, or null for none.
 */
internal data class TaskPageTimer(
    val spent: String,
    val runningSince: String?,
    val running: Boolean,
    val spentEffort: String? = null,
)

/**
 * The time spent part: the total, "Running since" while it runs, then its four buttons ([timerButtons]) in the [rows]
 * [taskPageLayout] packed them in, the first [firstWidth] wide, then the spent effort row when there is one.
 */
@Composable
private fun TimePart(
    timer: TaskPageTimer,
    rows: List<List<Int>>,
    firstWidth: Dp,
    styles: TaskPageStyles,
    onButton: (Int) -> Unit,
) {
    val labels = timerButtons(timer.running)
    Part(TIME_HEADER, styles) {
        Text(text = timer.spent, style = styles.total, color = EInkTheme.colors.content)
        if (timer.runningSince != null) {
            Text(text = timer.runningSince, style = styles.label, color = EInkTheme.colors.content)
        }
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(styles.buttonGap)) {
                row.forEach { index ->
                    TimerButton(
                        label = labels[index],
                        filled = index == 0,
                        styles = styles,
                        onClick = { onButton(index) },
                        modifier = if (index == 0) Modifier.width(firstWidth) else Modifier,
                    )
                }
            }
        }
        if (timer.spentEffort != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(styles.buttonGap)) {
                Text(
                    text = SPENT_EFFORT_LABEL,
                    style = styles.value,
                    color = EInkTheme.colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = timer.spentEffort,
                    style = styles.value,
                    color = EInkTheme.colors.content,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** A time spent button in a 48 dp target: filled (Start task, Pause) or outlined (−5, +5, Set…), drawn as a chip. */
@Composable
private fun TimerButton(
    label: String,
    filled: Boolean,
    styles: TaskPageStyles,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = EInkTheme.colors
    Box(
        modifier
            .heightIn(min = styles.minTarget)
            .widthIn(min = styles.minTarget)
            .noMotionClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = styles.chip,
            color = if (filled) colors.background else colors.content,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .background(if (filled) colors.content else colors.background)
                .then(if (filled) Modifier else Modifier.border(EInkSizes.Hairline, colors.content))
                .padding(horizontal = styles.chipPaddingX, vertical = styles.chipPaddingY),
        )
    }
}

/** A value that opens its choice: at least a 48 × 48 dp target, however short the word. */
@Composable
private fun ValueButton(text: String, styles: TaskPageStyles, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = styles.minTarget)
            .widthIn(min = styles.minTarget)
            .noMotionClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = text, style = styles.value, color = EInkTheme.colors.content)
    }
}
