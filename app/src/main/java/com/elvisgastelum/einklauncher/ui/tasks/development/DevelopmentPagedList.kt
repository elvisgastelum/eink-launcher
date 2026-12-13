package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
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
 * row's right end, and its height is measured in the width left of the badge.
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
    val followBlock = followId?.let { id ->
        blocks.indexOfFirst { block -> block.any { (entries[it] as? DevelopmentEntry.Item)?.task?.id == id } }.takeIf { it >= 0 }
    }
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
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Entry(
    entry: DevelopmentEntry,
    onTap: (Task, DevelopmentEntry.Item) -> Unit,
    onPick: (Task) -> Unit,
    onOpen: (Task) -> Unit,
    onOpenPage: (Task) -> Unit,
    onOpenBacklog: () -> Unit,
) {
    val content = EInkTheme.colors.content
    val padding = EInkTheme.spacing.S
    when (entry) {
        is DevelopmentEntry.Header -> Text(
            text = entry.label.uppercase(),
            style = EInkTheme.typography.sectionHeader,
            color = content,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() }
                .padding(top = padding, bottom = EInkTheme.spacing.XS),
        )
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
)

/** The pixel height [Entry] lays out for [entry] in an area [widthPx] wide (internal so a test can compare it with the drawn row). */
internal fun entryHeightPx(
    entry: DevelopmentEntry,
    measurer: TextMeasurer,
    density: Density,
    styles: EntryStyles,
    widthPx: Int,
): Int = with(density) {
    fun textHeight(text: String, style: TextStyle) = measurer.measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = widthPx.coerceAtLeast(0)),
        density = density,
    ).size.height
    when (entry) {
        is DevelopmentEntry.Header ->
            textHeight(entry.label.uppercase(), styles.header) + styles.padding.roundToPx() + styles.small.roundToPx()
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
    }
}
