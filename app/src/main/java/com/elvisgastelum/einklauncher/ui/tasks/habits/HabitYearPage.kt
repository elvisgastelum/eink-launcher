package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitHeatMap
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.PagedTextEndInset
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDate
import java.util.Locale

/** Test tag of the year page's column. */
internal const val HABIT_YEAR_PAGE_TAG = "habitYearPage"

/** Test tag of one habit's block on the year page. */
internal const val HABIT_YEAR_ROW_TAG = "habitYearRow"

/** The biggest side of a square on the year page, in dp. */
private val YEAR_SQUARE = 8.dp

/** The gap between the squares on the year page. */
private val YEAR_GAP = 1.dp

/**
 * The year page of a Habit tracker project: the year as the title with Back ([onBack]), and under it each of the [habits]
 * (list order, [HabitRules.ofProject]) as its name with [yearSummary] at the right and its whole year as small squares.
 * The blocks are as tall as one another, so as many as fit the area make a page ([yearPages]); the [page] shown goes
 * through [onPageChange]. There is no scrolling and no animation.
 */
@Composable
internal fun HabitYearPage(
    habits: List<Habit>,
    history: HabitHistory,
    calendar: TaskCalendar,
    locale: Locale,
    page: Int,
    onPageChange: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    val spacing = EInkTheme.spacing
    val year = calendar.today.year
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val lineStyle = EInkTheme.typography.value
    var area by remember { mutableStateOf(IntSize.Zero) }
    // Every block is a name line over the squares, so the height depends on the style and the width only.
    val blockHeightPx = remember(measurer, density, lineStyle, spacing, area.width, habits.firstOrNull()?.id, year) {
        with(density) {
            val line = measurer.measure("Ag", lineStyle, maxLines = 1).size.height
            val columns = habits.firstOrNull()
                ?.let { HabitHeatMap.year(it, emptyMap(), calendar, year).weeks.size }
                ?: 1
            val grid = heatMapGridHeight(area.width.toDp(), columns, YEAR_SQUARE, YEAR_GAP)
            line + spacing.XS.roundToPx() + grid.roundToPx() + spacing.M.roundToPx()
        }
    }
    val perPage = if (area.height <= 0 || blockHeightPx <= 0) habits.size else area.height / blockHeightPx
    val pages = yearPages(habits.size, perPage)
    val current = Paging.clampPage(page, pages.size)
    Column(
        modifier
            .fillMaxSize()
            .testTag(HABIT_YEAR_PAGE_TAG)
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow(title = year.toString(), actionLabel = "Back", onAction = onBack)
        PagedScreen(pages.size, current, onPageChange, Modifier.weight(1f).padding(start = space)) { shown ->
            Box(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .padding(end = EInkTheme.sizes.Margin)
                    .pagedText()
                    .onSizeChanged { area = it },
            ) {
                if (habits.isEmpty()) {
                    // Gives up the dots' width at the start too, so the note stays centred on the screen.
                    Column(
                        Modifier.fillMaxSize().padding(start = PagedTextEndInset),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("No habits yet.", style = EInkTheme.typography.body, color = EInkTheme.colors.content)
                    }
                } else {
                    Column {
                        pages.getOrNull(shown)?.forEach { index ->
                            YearBlock(habits[index], history, calendar, locale)
                        }
                    }
                }
            }
        }
    }
}

/** One habit's block: its name with its [yearSummary], and its year of squares under them. */
@Composable
private fun YearBlock(habit: Habit, history: HabitHistory, calendar: TaskCalendar, locale: Locale) {
    val days = history.of(habit.id)
    val year = calendar.today.year
    val summary = yearSummary(habit, days, calendar, locale)
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(HABIT_YEAR_ROW_TAG)
            .padding(bottom = EInkTheme.spacing.M),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = habit.name,
                style = EInkTheme.typography.value,
                color = EInkTheme.colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = summary,
                style = EInkTheme.typography.value,
                color = EInkTheme.colors.content,
                modifier = Modifier.padding(start = EInkTheme.spacing.S),
            )
        }
        HabitHeatMapView(
            map = HabitHeatMap.year(habit, days, calendar, year),
            description = "${habit.name}, $year: $summary",
            locale = locale,
            modifier = Modifier.padding(top = EInkTheme.spacing.XS),
            maxSquare = YEAR_SQUARE,
            gap = YEAR_GAP,
            showMonths = false,
        )
    }
}

/**
 * Splits [count] habits into pages of [perPage] as index ranges, the last one possibly shorter. A [perPage] under 1 still
 * puts one on each page, and no habits make one empty page.
 */
internal fun yearPages(count: Int, perPage: Int): List<IntRange> {
    if (count <= 0) return listOf(IntRange.EMPTY)
    val size = perPage.coerceAtLeast(1)
    return (0 until count step size).map { start -> start until minOf(start + size, count) }
}

/**
 * The number at the end of a habit's year line: "N days" ("1 day") done this year for a yes or no habit, "X a day" on
 * average for a count habit.
 */
internal fun yearSummary(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar, locale: Locale): String {
    val first = LocalDate.of(calendar.today.year, 1, 1)
    return if (habit.kind == HabitKind.COUNT) {
        averageLabel(HabitStats.average(habit, days, first, calendar.today), locale)
    } else {
        daysLabel(HabitStats.doneDays(habit, days, first, calendar.today))
    }
}
