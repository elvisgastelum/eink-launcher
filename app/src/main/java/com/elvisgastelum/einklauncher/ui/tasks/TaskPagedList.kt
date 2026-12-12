package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.PagedTextEndInset
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.settings.SettingsHeader
import com.elvisgastelum.einklauncher.ui.settings.settingsHeaderHeightPx
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of a section header drawn by [TaskPagedList]. */
internal const val TASK_HEADER_TAG = "taskHeader"

/**
 * The paged task area shared by the Tasks and Completed screens. The area is measured, each row's height
 * comes from [taskRowHeightPx] at the area width, [taskPages] splits the rows, and only the rows of the
 * current [page] are composed through [row] (swipe up/down and the page dots turn pages through
 * [onPageChange]). With no [tasks] the [empty] slot is centred in the same area. [title] and [subtitle]
 * must give the strings [row] shows, so the measured heights match the drawn rows. The page is clamped, so
 * a list that shrinks never leaves the screen on a page that no longer exists. When the task [followId]
 * changes place or lands on another page (it was moved, or the area changed size and the rows split again),
 * the page that now holds it is shown at once and reported through [onPageChange]; otherwise the pages turn
 * as usual. A task for which [header] gives a text has that section header (a Checklist's group, a Shopping list's
 * aisle or In the cart) drawn over its row; the two are measured and paged as one, so a header never ends a page apart
 * from its first row. [trailing] gives the text a row shows at its end (as [TaskRow]'s `trailing`; the caller passes it
 * to the row too).
 */
@Composable
internal fun TaskPagedList(
    tasks: List<Task>,
    title: (Task) -> String,
    subtitle: (Task) -> String?,
    page: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    followId: Long? = null,
    trailing: (Task) -> String? = { null },
    empty: @Composable ColumnScope.() -> Unit = {},
    header: (Task) -> String? = { null },
    row: @Composable (Task) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    var area by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val titleStyle = EInkTheme.typography.appRow
    val subtitleStyle = EInkTheme.typography.value
    val gap = EInkTheme.spacing.M
    val verticalPadding = EInkTheme.spacing.S
    val minHeight = EInkTheme.sizes.MinTouchTarget
    // Measuring is costly, so it reruns only when a task, the width or a style it reads changes. The
    // title/subtitle lambdas are keyed through the strings they give, not by identity.
    val titles = tasks.map(title)
    val subtitles = tasks.map(subtitle)
    // Shopping (MVP-132): the trailing texts, keyed the same way.
    val trailings = tasks.map(trailing)
    val heights = remember(
        tasks, titles, subtitles, trailings, area.width, measurer, density, titleStyle, subtitleStyle, gap,
        verticalPadding, minHeight,
    ) {
        tasks.indices.map {
            taskRowHeightPx(
                measurer, density, titleStyle, subtitleStyle, gap, verticalPadding, minHeight,
                titles[it], subtitles[it], area.width, trailings[it],
            )
        }
    }
    val headers = tasks.map(header)
    val headerHeights = rememberHeaderHeights(measurer, headers, area.width)
    val pages = taskPages(heights.mapIndexed { index, height -> height + headerHeights[index] }, area.height)
    val followIndex = followId?.let { id -> tasks.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
    val followPage = followIndex?.let { index -> pages.indexOfFirst { index in it }.takeIf { it >= 0 } }
    // Where the followed task was when its page was last shown: a new place or page means it has to be shown again.
    val place = followIndex to followPage
    var followed by remember { mutableStateOf(place) }
    val current = followPage?.takeIf { place != followed } ?: Paging.clampPage(page, pages.size)
    SideEffect {
        if (place != followed) {
            followed = place
            if (followPage != null && followPage != page) onPageChange(followPage)
        }
    }
    PagedScreen(pages.size, current, onPageChange, modifier) { shown ->
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .padding(end = EInkTheme.sizes.Margin)
                .pagedText()
                .onSizeChanged { area = it },
        ) {
            if (tasks.isEmpty()) {
                // Gives up the dots' width at the start too, so the note stays centred on the screen.
                Column(
                    Modifier.fillMaxSize().padding(start = PagedTextEndInset),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { empty() }
            } else {
                val shownIndices = pages.getOrNull(shown).orEmpty()
                // PagedScreen reads this content's alignment lines (pagedText), and under a parent that does, a Column
                // whose child changes height or gains a header in place is not placed again: the rows under it keep
                // their old places and overlap. A new Column for each change of the shown rows' measured heights is
                // placed afresh, so every row stands under the one before it.
                key(shownIndices.map { headerHeights[it] to heights[it] }) {
                    Column {
                        shownIndices.forEach { index ->
                            headers[index]?.let { SettingsHeader(it, Modifier.testTag(TASK_HEADER_TAG)) }
                            row(tasks[index])
                        }
                    }
                }
            }
        }
    }
}

/**
 * The heights [settingsHeaderHeightPx] gives [headers] at [widthPx], 0 where a task has none. That function measures in
 * composition, so it cannot run inside remember: the last heights are kept instead and measured again only when the
 * headers, the width, the measurer, the density or the theme's type and text size change, as the rows' heights are.
 */
@Composable
private fun rememberHeaderHeights(measurer: TextMeasurer, headers: List<String?>, widthPx: Int): List<Int> {
    // The whole typography and the text size (which sets the gaps), so a header style or gap it reads is never missed.
    val inputs = listOf(headers, widthPx, measurer, LocalDensity.current, EInkTheme.typography, EInkTheme.spacing.textSize)
    val last = remember { MeasuredHeaders() }
    if (last.inputs != inputs) {
        last.heights = headers.map { text -> text?.let { settingsHeaderHeightPx(measurer, it, widthPx) } ?: 0 }
        last.inputs = inputs
    }
    return last.heights
}

/** The header heights [rememberHeaderHeights] measured last, with the inputs they were measured for. */
private class MeasuredHeaders {
    var inputs: List<Any?>? = null
    var heights: List<Int> = emptyList()
}
