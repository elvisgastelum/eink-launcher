package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.tasks.taskPages
import com.elvisgastelum.einklauncher.ui.tasks.taskRowHeightPx
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * The paged area of a Development project's list or Backlog page, as [com.elvisgastelum.einklauncher.ui.tasks.TaskPagedList]
 * pages the To-do list: the area is measured, each entry's height is computed at its width, [taskPages] splits the
 * [entryBlocks] (a header stays with the entry under it), and only the current page is composed; swipes and the page
 * dots turn pages. The page is clamped when the list shrinks. When the task [followId] lands on another page, that page
 * is shown. A row's box calls [onTap] with the next state or [onPick]; a tap on its text calls [onOpenPage] and a
 * long-press on it [onOpen]; the Backlog row calls [onOpenBacklog]. A task with planned effort shows it boxed at its
 * row's right end, and its height is measured in the width left of the badge. The Epics tab and an epic's page (MVP-131)
 * are lists of this kind too: a tap on an epic calls [onOpenEpic], "+ New epic" [onNewEpic], and the epic
 * [followEpicId] is followed as a task is.
 */
@Composable
internal fun DevelopmentPagedList(
    entries: List<DevelopmentEntry>,
    followId: Long?,
    onTap: (Task, DevelopmentEntry.Item) -> Unit,
    onPick: (Task) -> Unit,
    onOpen: (Task) -> Unit,
    onOpenPage: (Task) -> Unit,
    onOpenBacklog: () -> Unit,
    modifier: Modifier = Modifier,
    followEpicId: Long? = null,
    onOpenEpic: (Epic) -> Unit = {},
    onNewEpic: () -> Unit = {},
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val measurer = rememberTextMeasurer()
    var area by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val styles = entryStyles()
    val heights = remember(entries, area.width, measurer, density, styles) {
        entries.map { entryHeightPx(it, measurer, density, styles, area.width) }
    }
    val blocks = remember(entries) { entryBlocks(entries) }
    val pages = taskPages(blocks.map { block -> block.sumOf { heights[it] } }, area.height)
    fun blockOf(match: (DevelopmentEntry) -> Boolean): Int? =
        blocks.indexOfFirst { block -> block.any { match(entries[it]) } }.takeIf { it >= 0 }
    val followBlock = followId?.let { id -> blockOf { (it as? DevelopmentEntry.Item)?.task?.id == id } }
        ?: followEpicId?.let { id -> blockOf { (it as? DevelopmentEntry.EpicRow)?.epic?.id == id } }
    val followPage = followBlock?.let { block -> pages.indexOfFirst { block in it }.takeIf { it >= 0 } }
    // Where the followed task was when its page was last shown: a new place or page means it has to be shown again.
    val place = followBlock to followPage
    var followed by remember { mutableStateOf(place) }
    val current = followPage?.takeIf { place != followed } ?: Paging.clampPage(page, pages.size)
    SideEffect {
        if (place != followed) {
            followed = place
            if (followPage != null) page = followPage
        }
    }
    PagedScreen(pages.size, current, { page = it }, modifier) { shown ->
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .padding(end = EInkTheme.sizes.Margin)
                .pagedText()
                .onSizeChanged { area = it },
        ) {
            Column {
                pages.getOrNull(shown).orEmpty().forEach { block ->
                    blocks[block].forEach { index ->
                        Entry(
                            entry = entries[index],
                            onTap = onTap,
                            onPick = onPick,
                            onOpen = onOpen,
                            onOpenPage = onOpenPage,
                            onOpenBacklog = onOpenBacklog,
                            onOpenEpic = onOpenEpic,
                            onNewEpic = onNewEpic,
                        )
                    }
                }
            }
        }
    }
}

/** How many lines a group's name (an epic's) may take over its rows, so a long one never fills the page. */
internal const val GROUP_NAME_LINES = 2

/** One entry as the list draws it (internal so a test can compare it with [entryHeightPx]). */
@Composable
internal fun Entry(
    entry: DevelopmentEntry,
    onTap: (Task, DevelopmentEntry.Item) -> Unit,
    onPick: (Task) -> Unit,
    onOpen: (Task) -> Unit,
    onOpenPage: (Task) -> Unit,
    onOpenBacklog: () -> Unit,
    onOpenEpic: (Epic) -> Unit,
    onNewEpic: () -> Unit,
) {
    val content = EInkTheme.colors.content
    val padding = EInkTheme.spacing.S
    when (entry) {
        is DevelopmentEntry.Header -> if (entry.value == null) {
            Text(
                text = entry.label.uppercase(),
                style = EInkTheme.typography.sectionHeader,
                color = content,
                maxLines = GROUP_NAME_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { heading() }
                    .padding(top = padding, bottom = EInkTheme.spacing.XS),
            )
        } else {
            // The name is cut before its points, so a long one never pushes them off.
            Row(Modifier.fillMaxWidth().padding(top = padding, bottom = EInkTheme.spacing.XS)) {
                Text(
                    text = entry.label.uppercase(),
                    style = EInkTheme.typography.sectionHeader,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Text(
                    text = entry.value,
                    style = EInkTheme.typography.sectionHeader,
                    color = content,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = padding),
                )
            }
        }
        is DevelopmentEntry.Item -> {
            val done = entry.state == DevelopmentState.DONE
            StateTaskRow(
                text = entry.task.text,
                title = entry.title,
                subtitle = entry.subtitle,
                state = entry.state,
                onTap = { onTap(entry.task, entry) },
                onPick = { onPick(entry.task) },
                onOpen = { onOpen(entry.task) },
                onOpenPage = { onOpenPage(entry.task) },
                effort = entry.task.effort,
                grey = done || entry.task.priority == TaskPriority.LOW,
                struck = done,
                timerTag = entry.timerTag,
            )
        }
        is DevelopmentEntry.Note -> Column(Modifier.fillMaxWidth().padding(vertical = padding)) {
            Text(entry.note, style = EInkTheme.typography.body, color = content)
            Text(entry.prompt, style = EInkTheme.typography.body, color = EInkTheme.colors.divider)
        }
        is DevelopmentEntry.BacklogLink -> {
            val rule = EInkTheme.colors.divider
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = EInkTheme.sizes.MinTouchTarget)
                    // A thin rule above, drawn so it takes no height.
                    .drawBehind { drawRect(rule, size = Size(size.width, EInkSizes.Hairline.toPx())) }
                    .noMotionClickable(onClickLabel = "Open the Backlog", role = Role.Button, onClick = onOpenBacklog)
                    .testTag(BACKLOG_LINK_TAG)
                    .padding(vertical = padding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(backlogLinkLabel(entry.count), style = EInkTheme.typography.value, color = content, modifier = Modifier.weight(1f))
                Text("›", style = EInkTheme.typography.value, color = content)
            }
        }
        // Epics (MVP-131).
        is DevelopmentEntry.EpicRow -> Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = EInkTheme.sizes.MinTouchTarget)
                .noMotionClickable(onClickLabel = "Open the epic", role = Role.Button) { onOpenEpic(entry.epic) }
                .testTag(EPIC_ROW_TAG)
                .padding(vertical = padding),
        ) {
            Text(
                text = entry.epic.name,
                style = EInkTheme.typography.appRow,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ProgressBar(entry.progress)
            Text(entry.summary, style = EInkTheme.typography.value, color = content)
        }
        is DevelopmentEntry.NewEpic -> Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = EInkTheme.sizes.MinTouchTarget)
                .noMotionClickable(role = Role.Button, onClick = onNewEpic)
                .testTag(NEW_EPIC_TAG)
                .padding(vertical = padding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(NEW_EPIC_LABEL, style = EInkTheme.typography.appRow, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        is DevelopmentEntry.Goal -> Text(
            text = entry.text,
            style = EInkTheme.typography.body,
            color = content,
            maxLines = GOAL_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(vertical = EInkTheme.spacing.XS),
        )
        is DevelopmentEntry.Progress -> ProgressBar(entry)
        is DevelopmentEntry.Value -> StatsRow(StatsEntry.Value(label = entry.label, value = entry.value))
    }
}

/** The most lines of an epic's goal its page shows; the Edit page shows it whole. */
private const val GOAL_LINES = 5

/** The height of an epic's progress bar, its border included. */
private val ProgressHeight = 8.dp

/** An epic's progress: a black frame filled from the left by the part of the planned points that is done. */
@Composable
private fun ProgressBar(progress: DevelopmentEntry.Progress) {
    val content = EInkTheme.colors.content
    Box(
        Modifier
            .padding(vertical = EInkTheme.spacing.XS)
            .fillMaxWidth()
            .height(ProgressHeight)
            .border(EInkSizes.Hairline, content)
            // Hidden from accessibility: the numbers next to it say the same.
            .clearAndSetSemantics { testTag = EPIC_PROGRESS_TAG },
    ) {
        Box(Modifier.fillMaxWidth(progress.fraction).fillMaxHeight().background(content))
    }
}

/** The theme inputs an entry's height depends on, so the heights are remembered until one changes. */
internal data class EntryStyles(
    val title: TextStyle,
    val subtitle: TextStyle,
    val header: TextStyle,
    val note: TextStyle,
    val small: Dp,
    val padding: Dp,
    val effort: TextStyle,
    val effortPadding: Dp,
    val minHeight: Dp,
    /** An epic's numbers are drawn as the Stats page's (MVP-131). */
    val stats: StatsStyles,
)

/** The [EntryStyles] [Entry] draws with, from the current theme. */
@Composable
internal fun entryStyles() = EntryStyles(
    title = EInkTheme.typography.appRow,
    subtitle = EInkTheme.typography.value,
    header = EInkTheme.typography.sectionHeader,
    note = EInkTheme.typography.body,
    small = EInkTheme.spacing.XS,
    padding = EInkTheme.spacing.S,
    effort = EInkTheme.typography.label,
    effortPadding = EInkTheme.spacing.XS,
    minHeight = EInkTheme.sizes.MinTouchTarget,
    stats = statsStyles(),
)

/** The pixel height [Entry] lays out for [entry] in an area [widthPx] wide (internal so a test can compare it with the drawn row). */
internal fun entryHeightPx(
    entry: DevelopmentEntry,
    measurer: TextMeasurer,
    density: Density,
    styles: EntryStyles,
    widthPx: Int,
): Int = with(density) {
    fun textHeight(text: String, style: TextStyle, maxLines: Int = Int.MAX_VALUE, width: Int = widthPx) = measurer.measure(
        text = text,
        style = style,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
        maxLines = maxLines,
        constraints = Constraints(maxWidth = width.coerceAtLeast(0)),
        density = density,
    ).size.height
    val progressHeight = ProgressHeight.roundToPx() + 2 * styles.small.roundToPx()
    when (entry) {
        is DevelopmentEntry.Header -> {
            val text = if (entry.value == null) {
                textHeight(entry.label.uppercase(), styles.header, maxLines = GROUP_NAME_LINES)
            } else {
                // One line, as drawn: the points whole, and the name in the width they leave.
                val points = measurer.measure(entry.value, styles.header, maxLines = 1, softWrap = false, density = density).size
                val left = widthPx - points.width - styles.padding.roundToPx()
                maxOf(points.height, textHeight(entry.label.uppercase(), styles.header, maxLines = 1, width = left))
            }
            text + styles.padding.roundToPx() + styles.small.roundToPx()
        }
        is DevelopmentEntry.Item -> {
            // The effort badge (and the gap before it) comes out of the width the title wraps in.
            val badge = entry.task.effort?.let {
                effortBadgeWidthPx(
                    measurer = measurer,
                    density = density,
                    style = styles.effort,
                    padding = styles.effortPadding,
                    gap = styles.padding,
                    points = it,
                )
            } ?: 0
            // The running task's minutes tag (MVP-129) too.
            val tag = entry.timerTag?.let {
                badgeWidthPx(
                    measurer = measurer,
                    density = density,
                    style = styles.effort,
                    padding = styles.effortPadding,
                    gap = styles.padding,
                    text = it,
                )
            } ?: 0
            taskRowHeightPx(
                measurer, density, styles.title, styles.subtitle, STATE_BOX_GAP, styles.padding, styles.minHeight,
                entry.title, entry.subtitle, widthPx - badge - tag,
            )
        }
        is DevelopmentEntry.Note ->
            textHeight(entry.note, styles.note) + textHeight(entry.prompt, styles.note) + 2 * styles.padding.roundToPx()
        is DevelopmentEntry.BacklogLink -> maxOf(
            styles.minHeight.roundToPx(),
            textHeight(backlogLinkLabel(entry.count), styles.subtitle) + 2 * styles.padding.roundToPx(),
        )
        // Epics (MVP-131).
        is DevelopmentEntry.EpicRow -> maxOf(
            styles.minHeight.roundToPx(),
            textHeight(entry.epic.name, styles.title, maxLines = 1) + progressHeight +
                textHeight(entry.summary, styles.subtitle) + 2 * styles.padding.roundToPx(),
        )
        is DevelopmentEntry.NewEpic -> maxOf(
            styles.minHeight.roundToPx(),
            textHeight(NEW_EPIC_LABEL, styles.title, maxLines = 1) + 2 * styles.padding.roundToPx(),
        )
        is DevelopmentEntry.Goal -> textHeight(entry.text, styles.note, maxLines = GOAL_LINES) + 2 * styles.small.roundToPx()
        is DevelopmentEntry.Progress -> progressHeight
        is DevelopmentEntry.Value ->
            statsHeightPx(StatsEntry.Value(label = entry.label, value = entry.value), measurer, density, styles.stats, widthPx)
    }
}
