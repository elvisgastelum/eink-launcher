package com.elvisgastelum.einklauncher.ui.tasks.habits

import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitGroup
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private const val DAYS_IN_WEEK = 7

/** The seven weekdays in the order of the calendar's week: the locale's first day of the week first. */
internal fun weekDaysOf(calendar: TaskCalendar): List<DayOfWeek> =
    List(DAYS_IN_WEEK) { calendar.weekFields.firstDayOfWeek.plus(it.toLong()) }

/** The short names of [days] in week order, joined with ", " ("Mon, Wed, Sat"). */
private fun shortDays(days: Set<DayOfWeek>, calendar: TaskCalendar, locale: Locale): String =
    weekDaysOf(calendar).filter { it in days }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }

private fun times(count: Int, noun: String): String = if (count == 1) "$count $noun" else "$count ${noun}s"

/** The line under a habit's name: its times this week, its average a day, its weeks in a row or its day streak. */
internal fun habitLine(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar, locale: Locale): String {
    val schedule = habit.schedule
    return when {
        schedule is HabitSchedule.TimesAWeek ->
            "${HabitStats.timesThisWeek(habit, days, calendar)} of ${times(schedule.times, "time")} this week"
        habit.kind == HabitKind.COUNT -> {
            val format = DecimalFormat("0.#", DecimalFormatSymbols.getInstance(locale)).apply {
                roundingMode = RoundingMode.HALF_UP
            }
            "Average ${format.format(HabitStats.averageThisMonth(habit, days, calendar))} a day"
        }
        schedule is HabitSchedule.Days -> {
            val weeks = HabitStats.weeksInARow(habit, days, calendar)
            "${shortDays(schedule.days, calendar, locale)} · ${times(weeks, "week")} in a row"
        }
        else -> "${HabitStats.dayStreak(habit, days, calendar.today)}-day streak"
    }
}

/** The line above the list: today's name and how many of the habits due today are done. */
internal fun todayLine(habits: List<Habit>, history: HabitHistory, calendar: TaskCalendar, locale: Locale): String {
    val day = calendar.today.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
    val today = HabitStats.doneToday(habits, history, calendar)
    return if (today.due == 0) "$day · Nothing due today" else "$day · ${today.done} of ${today.due} done today"
}

/** The "How often" value: "Every day", the picked days ("Days" when none), or "n times a week". */
internal fun howOftenLabel(schedule: HabitSchedule, calendar: TaskCalendar, locale: Locale): String = when (schedule) {
    HabitSchedule.EveryDay -> "Every day"
    is HabitSchedule.Days -> if (schedule.days.isEmpty()) "Days" else shortDays(schedule.days, calendar, locale)
    is HabitSchedule.TimesAWeek -> "${times(schedule.times, "time")} a week"
}

/**
 * The line over the habits of a Habit tracker project that still stores [count] list items, open or done, from before
 * its type changed: the habit list shows none of them.
 */
internal fun hiddenItemsLine(count: Int): String =
    "${if (count == 1) "1 list item" else "$count list items"} hidden · Change type to see them"

/** The "Target a day" value of a count habit. */
internal fun targetLabel(target: Int): String = "$target a day"

/** The name of a group, as the pop-up lists it and the list's header shows it in capitals. */
internal fun groupLabel(group: HabitGroup?): String = when (group) {
    null -> "None"
    HabitGroup.MORNING -> "Morning"
    HabitGroup.EVENING -> "Evening"
}
