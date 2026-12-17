package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.domain.tasks.EffortStats
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.tasks.LabelTabs
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.tasks.taskPages
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.ZoneId

/** Test tag of the Stats page's column. */
internal const val STATS_PAGE_TAG = "statsPage"

/** Test tag of each row of the Stats page. */
internal const val STATS_ROW_TAG = "statsRow"

/** The left text of the finished tasks' header. */
private const val FINISHED_LABEL = "FINISHED"

/** The right text of the finished tasks' header. */
private const val PLANNED_SPENT_LABEL = "PLANNED → SPENT"

/**
 * The Stats page of the Development project [projectId] named [projectName] (MVP-130): a crumb with the project's name,
 * "Stats" as the title with Back ([onBack]), the tabs This month and By epic, and under them the numbers of [tasks]
 * ([EffortStats]; the page only reads and writes nothing). The month is the one of [calendar]'s today, in [zone]. The
 * rows are as tall as they are measured ([statsHeightPx]) so as many as fit make a page, and a Group or the finished
 * tasks' header stays with the row under it. The tab and the page are kept across recreation, and a new tab starts at the
 * first page. There is no scrolling and no animation.
 */
@Composable
internal fun StatsPage(
    tasks: List<Task>,
    projectId: Long,
    projectName: String,
    calendar: TaskCalendar,
    zone: ZoneId,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val tab = StatsTab.entries[tabIndex.coerceIn(0, StatsTab.entries.lastIndex)]
    val entries = remember(tasks, projectId, calendar, zone, tab) {
        val rate = EffortStats.rate(tasks, projectId)
        when (tab) {
            StatsTab.THIS_MONTH -> monthEntries(EffortStats.thisMonth(tasks, projectId, calendar, zone), rate)
            // Epics come later (MVP-131): today every finished task is in the one group, no epic.
            StatsTab.BY_EPIC -> epicEntries(
                groups = EffortStats.byGroup<String?>(tasks, projectId, groups = listOf(null), groupOf = { null }),
                rate = rate,
            )
        }
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val styles = statsStyles()
    var area by remember { mutableStateOf(IntSize.Zero) }
    val heights = remember(entries, area.width, measurer, density, styles) {
        entries.map { statsHeightPx(it, measurer, density, styles, area.width) }
    }
    val blocks = remember(entries) {
        headerBlocks(entries) { it is StatsEntry.Group || it is StatsEntry.FinishedHeader }
    }
    val pages = taskPages(blocks.map { block -> block.sumOf { heights[it] } }, area.height)
    val current = Paging.clampPage(page = page, pageCount = pages.size)
    Column(
        modifier
            .fillMaxSize()
            .testTag(STATS_PAGE_TAG)
            .padding(top = space, bottom = space),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = space), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = projectName,
                style = EInkTheme.typography.sectionHeader,
                color = EInkTheme.colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            // The marker is never cut: the name gives way to it.
            Text(
                text = " ›",
                style = EInkTheme.typography.sectionHeader,
                color = EInkTheme.colors.content,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        TasksTitleRow(title = "Stats", actionLabel = "Back", onAction = onBack)
        LabelTabs(
            labels = StatsTab.entries.map { it.label },
            selected = tab.ordinal,
            onSelect = {
                tabIndex = it
                page = 0
            },
            modifier = Modifier.padding(horizontal = space),
        )
        PagedScreen(
            pageCount = pages.size,
            currentPage = current,
            onPageChange = { page = it },
            modifier = Modifier.weight(1f).padding(start = space),
        ) { shown ->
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
                        blocks[block].forEach { index -> StatsRow(entries[index]) }
                    }
                }
            }
        }
    }
}

/** One row of the Stats page, in black: no scrolling, no animation, and a long name never pushes the numbers off. */
@Composable
internal fun StatsRow(entry: StatsEntry, modifier: Modifier = Modifier) {
    val content = EInkTheme.colors.content
    val styles = statsStyles()
    val tagged = modifier.fillMaxWidth().testTag(STATS_ROW_TAG)
    when (entry) {
        is StatsEntry.Group -> Text(
            text = entry.name.uppercase(),
            style = styles.header,
            color = content,
            modifier = tagged
                .semantics { heading() }
                .padding(top = styles.padding, bottom = styles.small),
        )
        is StatsEntry.Value -> Row(
            tagged.padding(vertical = styles.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = entry.label,
                style = styles.value,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(text = entry.value, style = styles.value, color = content, maxLines = 1, softWrap = false)
        }
        is StatsEntry.Finished -> Row(
            tagged.padding(vertical = styles.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = entry.title,
                style = styles.value,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // A small gap, so the title's last letter never touches the numbers.
            Text(
                text = entry.value,
                style = styles.value,
                color = content,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = styles.padding),
            )
        }
        is StatsEntry.FinishedHeader -> FinishedHeaderRow(tagged.padding(top = styles.padding, bottom = styles.small), styles)
        is StatsEntry.Note -> Text(
            text = entry.text,
            style = styles.note,
            color = content,
            modifier = tagged.padding(vertical = styles.padding),
        )
    }
}

/**
 * "FINISHED" at the left and "PLANNED → SPENT" at the right, both always in full: on one row when [finishedHeaderFitsOneRow]
 * says they fit the width, else one line under the other.
 */
@Composable
private fun FinishedHeaderRow(modifier: Modifier, styles: StatsStyles) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val content = EInkTheme.colors.content
    BoxWithConstraints(modifier) {
        if (finishedHeaderFitsOneRow(measurer, density, styles, constraints.maxWidth)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(FINISHED_LABEL, style = styles.header, color = content, maxLines = 1, softWrap = false)
                Text(PLANNED_SPENT_LABEL, style = styles.header, color = content, maxLines = 1, softWrap = false)
            }
        } else {
            Column(Modifier.fillMaxWidth()) {
                Text(FINISHED_LABEL, style = styles.header, color = content)
                Text(PLANNED_SPENT_LABEL, style = styles.header, color = content, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}

/** The theme inputs a Stats row's height depends on, so the heights are remembered until one changes. */
internal data class StatsStyles(
    val value: TextStyle,
    val header: TextStyle,
    val note: TextStyle,
    val small: Dp,
    val padding: Dp,
)

/** The [StatsStyles] [StatsRow] draws with, from the current theme. */
@Composable
internal fun statsStyles() = StatsStyles(
    value = EInkTheme.typography.value,
    header = EInkTheme.typography.sectionHeader,
    note = EInkTheme.typography.label,
    small = EInkTheme.spacing.XS,
    padding = EInkTheme.spacing.S,
)

/** True when "FINISHED" and "PLANNED → SPENT", in full, and a gap between them fit one row [widthPx] wide. */
internal fun finishedHeaderFitsOneRow(measurer: TextMeasurer, density: Density, styles: StatsStyles, widthPx: Int): Boolean {
    fun width(text: String) = measurer.measure(text, styles.header, maxLines = 1, softWrap = false, density = density).size.width
    return width(FINISHED_LABEL) + width(PLANNED_SPENT_LABEL) + with(density) { styles.padding.roundToPx() } <= widthPx
}

/** The pixel height [StatsRow] lays out for [entry] in an area [widthPx] wide (internal so a test can compare it with the drawn row). */
internal fun statsHeightPx(
    entry: StatsEntry,
    measurer: TextMeasurer,
    density: Density,
    styles: StatsStyles,
    widthPx: Int,
): Int = with(density) {
    fun textHeight(text: String, style: TextStyle) = measurer.measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = widthPx.coerceAtLeast(0)),
        density = density,
    ).size.height
    // One line, measured as it is drawn: the numbers whole, and the label cut with an ellipsis at the width they and the
    // [gap] leave. Both count, because a character from another font (an emoji in a name) can make its line taller.
    fun rowHeight(label: String, value: String, gap: Int = 0): Int {
        val numbers = measurer.measure(value, styles.value, maxLines = 1, softWrap = false, density = density).size
        val name = measurer.measure(
            text = label,
            style = styles.value,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            constraints = Constraints(maxWidth = (widthPx - numbers.width - gap).coerceAtLeast(0)),
            density = density,
        ).size
        return maxOf(name.height, numbers.height) + 2 * styles.small.roundToPx()
    }
    when (entry) {
        is StatsEntry.Group ->
            textHeight(entry.name.uppercase(), styles.header) + styles.padding.roundToPx() + styles.small.roundToPx()
        is StatsEntry.Value -> rowHeight(label = entry.label, value = entry.value)
        is StatsEntry.Finished -> rowHeight(label = entry.title, value = entry.value, gap = styles.padding.roundToPx())
        is StatsEntry.FinishedHeader -> {
            val lines = if (finishedHeaderFitsOneRow(measurer, density, styles, widthPx)) {
                textHeight(FINISHED_LABEL, styles.header)
            } else {
                textHeight(FINISHED_LABEL, styles.header) + textHeight(PLANNED_SPENT_LABEL, styles.header)
            }
            lines + styles.padding.roundToPx() + styles.small.roundToPx()
        }
        is StatsEntry.Note -> textHeight(entry.text, styles.note) + 2 * styles.padding.roundToPx()
    }
}
