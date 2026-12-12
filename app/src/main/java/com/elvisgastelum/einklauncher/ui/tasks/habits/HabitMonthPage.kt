package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.habits.HabitShade
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.tasks.DAYS_IN_WEEK
import com.elvisgastelum.einklauncher.ui.tasks.TasksTitleRow
import com.elvisgastelum.einklauncher.ui.tasks.dayDescription
import com.elvisgastelum.einklauncher.ui.tasks.monthCells
import com.elvisgastelum.einklauncher.ui.tasks.monthTitle
import com.elvisgastelum.einklauncher.ui.tasks.weekdayLetters
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Test tag of the month page's column. */
internal const val HABIT_MONTH_PAGE_TAG = "habitMonthPage"

/** Test tag of each day of the month page's grid. */
internal const val HABIT_DAY_TAG = "habitDay"

/** The month page's note under its numbers. */
internal const val FIX_HINT = "Tap a past day to tick or untick it. Future days do nothing."

/**
 * A habit's month page, opened from its heat map: the month's name with "Back" ([onBack]), the habit's name, and the
 * month as a grid of days in the calendar's week, each as dark as the heat map draws it and today outlined. A tap on
 * today or an earlier day calls [onFix], which ticks or unticks it; a day after today does nothing. Under the grid:
 * the month's done days out of the habit's days so far, the missed ones (not for a number of times a week), and a note.
 *
 * The pages are the months from the habit's first day ([HabitStats.start]), or [month] when it is earlier, to today's,
 * oldest first: swipe up for the next month, down for the one before. [month] is the one shown, and [onMonthChange]
 * reports another.
 */
@Composable
internal fun HabitMonthPage(
    habit: Habit,
    history: HabitHistory,
    calendar: TaskCalendar,
    locale: Locale,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    onFix: (LocalDate) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    val days = history.of(habit.id)
    val today = calendar.today
    // From the habit's first month, or the month shown when that is earlier: unticking a day before the habit was made
    // moves its start later, and the month the user is on must not vanish under them.
    val first = minOf(YearMonth.from(HabitStats.start(habit, days)), month)
    val last = YearMonth.from(today)
    val pages = (ChronoUnit.MONTHS.between(first, last).toInt() + 1).coerceAtLeast(1)
    val shown = ChronoUnit.MONTHS.between(first, month).toInt().coerceIn(0, pages - 1)
    val shownMonth = first.plusMonths(shown.toLong())
    Column(
        modifier
            .fillMaxSize()
            .testTag(HABIT_MONTH_PAGE_TAG)
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow(monthTitle(shownMonth, locale), actionLabel = "Back", onAction = onBack)
        PagedScreen(
            pages,
            shown,
            { onMonthChange(first.plusMonths(it.toLong())) },
            Modifier.weight(1f).padding(start = space),
        ) { index ->
            val page = first.plusMonths(index.toLong())
            Column(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .padding(end = space)
                    .pagedText(),
            ) {
                Text(
                    text = habit.name,
                    style = EInkTheme.typography.value,
                    color = EInkTheme.colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = EInkTheme.spacing.S),
                )
                MonthGrid(habit, days, page, today, calendar, locale, onFix)
                val done = HabitStats.monthDone(habit, days, page, today)
                MonthValue("Done", doneOfDays(done), Modifier.padding(top = EInkTheme.spacing.S))
                if (habit.schedule !is HabitSchedule.TimesAWeek) {
                    MonthValue("Missed", missedLabel(HabitStats.missedDays(habit, days, page, today), locale))
                }
                Text(
                    text = FIX_HINT,
                    style = EInkTheme.typography.sectionHeader,
                    color = EInkTheme.colors.content,
                    modifier = Modifier.padding(top = EInkTheme.spacing.S),
                )
            }
        }
    }
}

/** The weekday letters and the days of [month], a week a row; the days of the months around it stay empty. */
@Composable
private fun MonthGrid(
    habit: Habit,
    days: Map<LocalDate, Int>,
    month: YearMonth,
    today: LocalDate,
    calendar: TaskCalendar,
    locale: Locale,
    onFix: (LocalDate) -> Unit,
) {
    val firstDay = calendar.weekFields.firstDayOfWeek
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        weekdayLetters(firstDay, locale).forEach { letter ->
            Text(
                text = letter,
                style = EInkTheme.typography.sectionHeader,
                color = EInkTheme.colors.content,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
    monthCells(month, firstDay).chunked(DAYS_IN_WEEK).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            week.forEach { day ->
                val cell = Modifier.weight(1f).heightIn(min = EInkTheme.sizes.MinTouchTarget)
                if (day == null) {
                    Box(cell)
                } else {
                    val shade = HabitStats.shade(habit, days, date = day, today = today)
                    DayCell(habit, day, days[day] ?: 0, shade, today, locale, onFix, cell)
                }
            }
        }
    }
}

/**
 * One day: filled as dark as its [shade] (a day before the habit's start is open), outlined in black when it is today,
 * and with no outline and a grey number when it is after today. Today and the days before it are checkboxes, on when
 * done and part-way for a count short of its target; a later day is disabled and does nothing.
 */
@Composable
private fun DayCell(
    habit: Habit,
    date: LocalDate,
    count: Int,
    shade: HabitShade,
    today: LocalDate,
    locale: Locale,
    onFix: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val colors = EInkTheme.colors
    val isFuture = date.isAfter(today)
    val fill = when (shade) {
        HabitShade.BLACK -> colors.content
        HabitShade.DARK -> lerp(colors.background, colors.content, DARK_SHADE)
        HabitShade.LIGHT -> lerp(colors.background, colors.content, LIGHT_SHADE)
        HabitShade.EMPTY, HabitShade.BLANK -> colors.background
    }
    val number = when {
        isFuture -> colors.divider
        shade == HabitShade.BLACK || shade == HabitShade.DARK -> colors.background
        else -> colors.content
    }
    val (line, lineColor) = when {
        date == today -> EInkTheme.sizes.Hairline to colors.content
        isFuture -> 0.dp to Color.Transparent
        else -> 1.dp to colors.divider
    }
    val description = dayDescription(date, locale)
    Box(
        modifier
            .then(if (isFuture) Modifier else Modifier.noMotionClickable(role = Role.Checkbox) { onFix(date) })
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (isFuture) {
                    disabled()
                } else {
                    toggleableState = when {
                        count >= habit.target -> ToggleableState.On
                        count > 0 -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    }
                }
            }
            .testTag(HABIT_DAY_TAG)
            .padding(EInkTheme.spacing.XS / 2)
            .background(fill)
            .border(line, lineColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = EInkTheme.typography.value,
            color = number,
            textAlign = TextAlign.Center,
        )
    }
}

/** A label at the start and its value at the end, one line, read out as one text. */
@Composable
private fun MonthValue(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = EInkTheme.spacing.XS)
            .clearAndSetSemantics { contentDescription = "$label: $value" },
    ) {
        Text(label, style = EInkTheme.typography.value, color = EInkTheme.colors.content)
        Text(
            text = value,
            style = EInkTheme.typography.value,
            color = EInkTheme.colors.content,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = EInkTheme.spacing.S),
        )
    }
}
