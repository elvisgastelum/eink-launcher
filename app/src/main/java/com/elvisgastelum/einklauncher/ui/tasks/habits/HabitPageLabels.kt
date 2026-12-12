package com.elvisgastelum.einklauncher.ui.tasks.habits

import com.elvisgastelum.einklauncher.domain.habits.DoneDays
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.habits.HeatMap
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// The words of a habit's page and its month page (MVP-135).

/** "1 day" or "n days". */
internal fun daysLabel(count: Int): String = if (count == 1) "1 day" else "$count days"

/** "1 week" or "n weeks". */
internal fun weeksLabel(count: Int): String = if (count == 1) "1 week" else "$count weeks"

/** An average a day, to one decimal at most: "6.4 a day", "0 a day". */
internal fun averageLabel(average: Double, locale: Locale): String {
    val format = DecimalFormat("0.#", DecimalFormatSymbols.getInstance(locale)).apply {
        roundingMode = RoundingMode.HALF_UP
    }
    return "${format.format(average)} a day"
}

/** A day as "3 Jun", with the year when it is not [today]'s: "3 Jun 2025". */
internal fun shortDate(date: LocalDate, today: LocalDate, locale: Locale): String {
    val pattern = if (date.year == today.year) "d MMM" else "d MMM yyyy"
    return DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

/**
 * The line under a habit's name on its page: a count habit's target, how often, and the habit's first day ("8 a day ·
 * Every day · since 3 Jun").
 */
internal fun habitPageLine(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar, locale: Locale): String {
    val since = "since " + shortDate(HabitStats.start(habit, days), calendar.today, locale)
    val often = howOftenLabel(habit.schedule, calendar, locale)
    return if (habit.kind == HabitKind.COUNT) "${targetLabel(habit.target)} · $often · $since" else "$often · $since"
}

/**
 * True when the habit's streak counts weeks, as its line on the list does: picked days and a number of times a week
 * are met week by week; an every-day habit counts days.
 */
internal fun streakInWeeks(habit: Habit): Boolean = habit.schedule != HabitSchedule.EveryDay

/** The current streak and the best one, in days or weeks ([streakInWeeks]). */
internal fun streaks(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar): Pair<Int, Int> =
    if (streakInWeeks(habit)) {
        HabitStats.weeksInARow(habit, days, calendar) to HabitStats.bestWeeksInARow(habit, days, calendar)
    } else {
        HabitStats.dayStreak(habit, days, calendar.today) to HabitStats.bestDayStreak(habit, days, calendar.today)
    }

/** The name of [month] in capitals, as the habit page's third number is headed: "DECEMBER". */
internal fun monthHeading(month: YearMonth, locale: Locale): String =
    month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).uppercase(locale)

/** This month's done days out of the habit's days so far: "10/11". */
internal fun monthRatio(done: DoneDays): String = "${done.done}/${done.due}"

/** The month page's and a count habit's "n of m days": "10 of 11 days". */
internal fun doneOfDays(done: DoneDays): String = "${done.done} of ${daysLabel(done.due)}"

/** The month page's missed days, as "Mon 7, Wed 9"; "None" when there are none. */
internal fun missedLabel(days: List<LocalDate>, locale: Locale): String =
    if (days.isEmpty()) {
        "None"
    } else {
        days.joinToString(", ") { "${it.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${it.dayOfMonth}" }
    }

/** The weekday done most often, as a plural: "Sundays". */
internal fun mostOftenLabel(day: DayOfWeek, locale: Locale): String = day.getDisplayName(TextStyle.FULL, locale) + "s"

/** What a habit page's heat map reads out: its span and the days done in it, "15 Jun to 12 Dec 2026: 148 days done". */
internal fun heatMapDescription(map: HeatMap, done: Int, locale: Locale): String {
    val format = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    return "${format.format(map.first)} to ${format.format(map.last)}: ${daysLabel(done)} done"
}
