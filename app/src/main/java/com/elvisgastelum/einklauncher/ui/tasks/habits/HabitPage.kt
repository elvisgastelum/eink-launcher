package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitHeatMap
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitRules
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** Test tag of the habit page's column. */
internal const val HABIT_PAGE_TAG = "habitPage"

/** Test tag of a count habit's "−" on its page. */
internal const val HABIT_LESS_TAG = "habitLess"

/** Test tag of a count habit's "+" on its page, and of a yes or no habit's "Done today". */
internal const val HABIT_MORE_TAG = "habitMore"

/**
 * A habit's page, opened from its row on the list: its name with "Back" ([onBack]), the line of how often and since when
 * ([habitPageLine]), and then, as the design draws it for each kind:
 * - a yes or no habit: its streak, its best one and this month's done days out of its days so far, the heat map with its
 *   key, the days done in the map's 26 weeks ("Done in 6 months") and the weekday done most often there; "Done today"
 *   at the bottom ticks or unticks today ([onTick]);
 * - a count habit: today's count out of the target with "−" ([onLess]) and "+" ([onTick]), the heat map with its key,
 *   this month's average, the days this month that met the target, and the streak with the best one.
 *
 * The heat map shows [HabitHeatMap.PAGE_WEEKS] weeks a page. The page shown is [back] pages before the latest (0, which
 * holds today); swiping down goes back in time, as the month pages do, and [onBackChange] reports it. The numbers above
 * the map stay the same on every page. A tap on the heat map opens the month page of its last day ([onOpenMonth]).
 */
@Composable
internal fun HabitPage(
    habit: Habit,
    history: HabitHistory,
    calendar: TaskCalendar,
    locale: Locale,
    back: Int,
    onBackChange: (Int) -> Unit,
    onOpenMonth: (YearMonth) -> Unit,
    onTick: () -> Unit,
    onLess: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    val days = history.of(habit.id)
    val today = calendar.today
    val count = history.count(habit.id, today)
    val pages = HabitHeatMap.pageCount(habit, days, calendar)
    // Oldest first, so the latest page is the last one and swiping down goes back in time.
    val shown = (pages - 1 - back).coerceIn(0, pages - 1)
    Column(
        modifier
            .fillMaxSize()
            .testTag(HABIT_PAGE_TAG)
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow(habit.name, actionLabel = "Back", onAction = onBack)
        PagedScreen(pages, shown, { onBackChange(pages - 1 - it) }, Modifier.weight(1f).padding(start = space)) { index ->
            val map = HabitHeatMap.page(habit, days, calendar, back = pages - 1 - index)
            val done = HabitStats.doneDays(habit, days, map.first, map.last)
            Column(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .padding(end = space)
                    .pagedText(),
            ) {
                Line(habitPageLine(habit, days, calendar, locale))
                if (habit.kind == HabitKind.COUNT) {
                    CountToday(count, habit.target, onLess = onLess, onMore = onTick)
                } else {
                    BigNumbers(habit, days, calendar, locale)
                }
                HabitHeatMapView(
                    map = map,
                    description = heatMapDescription(map, done, locale),
                    locale = locale,
                    onClick = { onOpenMonth(YearMonth.from(map.last)) },
                    modifier = Modifier.padding(top = EInkTheme.spacing.S).testTag(HABIT_HEAT_MAP_TAG),
                )
                HeatMapLegend(
                    kind = habit.kind,
                    hasDaysOff = habit.schedule is HabitSchedule.Days,
                    modifier = Modifier.padding(top = EInkTheme.spacing.XS, bottom = EInkTheme.spacing.S),
                )
                if (habit.kind == HabitKind.COUNT) {
                    val (now, best) = streaks(habit, days, calendar)
                    val unit = if (streakInWeeks(habit)) weeksLabel(best) else daysLabel(best)
                    KeyValue("This month", averageLabel(HabitStats.averageThisMonth(habit, days, calendar), locale))
                    KeyValue("Target met", doneOfDays(HabitStats.monthDone(habit, days, YearMonth.from(today), today)))
                    KeyValue("Streak · best", "$now · $unit")
                } else {
                    // The map's 26 weeks, on whichever page is shown.
                    KeyValue("Done in 6 months", daysLabel(done))
                    HabitStats.mostOften(habit, days, map.first, map.last, calendar)?.let {
                        KeyValue("Most often", mostOftenLabel(it, locale))
                    }
                }
            }
        }
        if (habit.kind == HabitKind.YES_NO) {
            val isDone = HabitRules.isDone(habit, count)
            Row(Modifier.fillMaxWidth().padding(horizontal = space), horizontalArrangement = Arrangement.End) {
                TextAction(
                    text = if (isDone) "✓ Done today" else "Done today",
                    onClick = onTick,
                    style = TextActionStyle.Main,
                    modifier = Modifier
                        .semantics { stateDescription = if (isDone) "Done" else "Not done" }
                        .testTag(HABIT_MORE_TAG),
                )
            }
        }
    }
}

/** One line of text in the value style. */
@Composable
private fun Line(text: String, modifier: Modifier = Modifier) {
    Text(text, style = EInkTheme.typography.value, color = EInkTheme.colors.content, modifier = modifier)
}

/** A label at the start and its value at the end, read out as one text. */
@Composable
private fun KeyValue(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = EInkTheme.spacing.XS)
            .clearAndSetSemantics { contentDescription = "$label: $value" },
    ) {
        Line(label, Modifier.weight(1f))
        Line(value, Modifier.padding(start = EInkTheme.spacing.S))
    }
}

/** A yes or no habit's three numbers: the streak, the best one, and this month's done days out of its days so far. */
@Composable
private fun BigNumbers(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar, locale: Locale) {
    val (now, best) = streaks(habit, days, calendar)
    val month = YearMonth.from(calendar.today)
    Row(
        Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BigNumber(if (streakInWeeks(habit)) "WEEK STREAK" else "STREAK", now.toString())
        BigNumber("BEST", best.toString())
        BigNumber(monthHeading(month, locale), monthRatio(HabitStats.monthDone(habit, days, month, calendar.today)))
    }
}

/** A small heading over a big number, read out as "heading: number". */
@Composable
private fun BigNumber(heading: String, value: String) {
    Column(Modifier.clearAndSetSemantics { contentDescription = "$heading: $value" }) {
        Text(heading, style = EInkTheme.typography.sectionHeader, color = EInkTheme.colors.content)
        Text(value, style = EInkTheme.typography.title, color = EInkTheme.colors.content)
    }
}

/** A count habit's count today out of its [target], big, with "−" (grey at 0) and "+". */
@Composable
private fun CountToday(count: Int, target: Int, onLess: () -> Unit, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$count / $target",
            style = EInkTheme.typography.title,
            color = EInkTheme.colors.content,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "Today: $count of $target" },
        )
        TextAction("−", onClick = onLess, enabled = count > 0, modifier = Modifier.testTag(HABIT_LESS_TAG))
        TextAction("+", onClick = onMore, style = TextActionStyle.Main, modifier = Modifier.testTag(HABIT_MORE_TAG))
    }
}
