package com.elvisgastelum.einklauncher.ui.tasks

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** The choices of the Set date pop-up (screen C2), in the order it lists them. */
internal enum class DueDateChoice(val label: String) {
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    NEXT_MONDAY("Next Monday"),
    PICK("Pick a date…"),
    NONE("No date"),
    ;

    /** The date this choice sets, counted from [today]; null for No date. Pick a date… opens the month page instead. */
    fun dateFrom(today: LocalDate): LocalDate? = when (this) {
        TODAY -> today
        TOMORROW -> today.plusDays(1)
        NEXT_MONDAY -> nextMonday(today)
        NONE -> null
        PICK -> error("Pick a date… has no fixed date: it opens the month page")
    }
}

/** The Monday after [today]: a week ahead when today is a Monday, tomorrow when it is a Sunday. */
internal fun nextMonday(today: LocalDate): LocalDate = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))

/**
 * The choice the Set date pop-up underlines for a task due on [due]: No date without one, the first fixed choice
 * that gives that date (Tomorrow before Next Monday on a Sunday), and Pick a date… for any other date.
 */
internal fun currentDueDateChoice(due: LocalDate?, today: LocalDate): DueDateChoice {
    if (due == null) return DueDateChoice.NONE
    return DueDateChoice.entries.firstOrNull { it != DueDateChoice.PICK && it != DueDateChoice.NONE && it.dateFrom(today) == due }
        ?: DueDateChoice.PICK
}

/**
 * The cells of [month]'s grid in weeks that start on [firstDay]: null before the 1st, then every day, then null up to
 * the end of the last week. The size is always a multiple of 7.
 */
internal fun monthCells(month: YearMonth, firstDay: DayOfWeek): List<LocalDate?> {
    val leading = (month.atDay(1).dayOfWeek.value - firstDay.value + DAYS_IN_WEEK) % DAYS_IN_WEEK
    val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val trailing = (DAYS_IN_WEEK - (leading + days.size) % DAYS_IN_WEEK) % DAYS_IN_WEEK
    return List(leading) { null } + days + List(trailing) { null }
}

/** The one-letter weekday names over the grid columns, starting on [firstDay]: "M", "T", "W" … in [locale]. */
internal fun weekdayLetters(firstDay: DayOfWeek, locale: Locale): List<String> =
    (0 until DAYS_IN_WEEK).map { firstDay.plus(it.toLong()).getDisplayName(TextStyle.NARROW, locale) }

/** The month page's heading: "December 2026" (the stand-alone month name). */
internal fun monthTitle(month: YearMonth, locale: Locale): String =
    DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(month)

/** The month page's main button: "Set Sat, Dec 12", with the year when [date] is not in [today]'s year. */
internal fun setDateLabel(date: LocalDate, today: LocalDate, locale: Locale): String {
    val pattern = if (date.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy"
    return "Set " + DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

/** What a day cell says to accessibility services: "Saturday, December 12, 2026". */
internal fun dayDescription(date: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(date)

/** Columns of the month grid. */
internal const val DAYS_IN_WEEK = 7
