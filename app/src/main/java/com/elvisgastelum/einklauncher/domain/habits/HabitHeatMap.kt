package com.elvisgastelum.einklauncher.domain.habits

import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** One square of a heat map: its [date], its [shade] and whether it is today, which the map outlines. */
data class HeatDay(val date: LocalDate, val shade: HabitShade, val isToday: Boolean)

/**
 * A habit's heat map: one column per week, oldest first, each holding its seven days in the calendar's week order
 * ([weeks]). It covers the days from [first] to [last]; the other days of its columns, and the days after today, are BLANK.
 * [months] holds each month that starts in the map's span, with the column of its first day, in order: where the month
 * labels go.
 */
data class HeatMap(
    val first: LocalDate,
    val last: LocalDate,
    val weeks: List<List<HeatDay>>,
    val months: List<Pair<Int, YearMonth>>,
)

/**
 * The heat maps of a habit's page and of the year, from its stored [days] (date to count) and the [TaskCalendar]'s today
 * and week. Each square takes [HabitStats.shade].
 */
object HabitHeatMap {
    /** The weeks of one page of a habit's heat map: about six months. */
    const val PAGE_WEEKS = 26

    /** How many pages the habit's heat map has: enough for the oldest to hold the week of its start; at least 1. */
    fun pageCount(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar): Int {
        val startWeek = HabitStats.weekStart(calendar, HabitStats.start(habit, days))
        val weeks = ChronoUnit.WEEKS.between(startWeek, HabitStats.weekStart(calendar, calendar.today))
        return if (weeks <= 0) 1 else (weeks / PAGE_WEEKS).toInt() + 1
    }

    /**
     * Page [back] of the habit's heat map: [PAGE_WEEKS] weeks ending with today's week for 0, and each next page the
     * [PAGE_WEEKS] weeks before the one after it. It covers its weeks' days up to today.
     */
    fun page(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar, back: Int): HeatMap {
        val lastWeek = HabitStats.weekStart(calendar, calendar.today).minusWeeks(back.toLong() * PAGE_WEEKS)
        val firstWeek = lastWeek.minusWeeks(PAGE_WEEKS - 1L)
        val last = minOf(lastWeek.plusDays(HabitStats.DAYS_IN_WEEK - 1), calendar.today)
        return map(habit, days, calendar, firstWeek, lastWeek, first = firstWeek, last = last, end = null)
    }

    /**
     * The habit's [year]: from the week of 1 January to the week of 31 December. It covers that year's days up to today;
     * the days of the years before and after in its first and last weeks are BLANK.
     */
    fun year(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar, year: Int): HeatMap {
        val first = LocalDate.of(year, 1, 1)
        val end = LocalDate.of(year, 12, 31)
        val firstWeek = HabitStats.weekStart(calendar, first)
        val lastWeek = HabitStats.weekStart(calendar, end)
        return map(habit, days, calendar, firstWeek, lastWeek, first = first, last = minOf(end, calendar.today), end = end)
    }

    /**
     * The weeks from [firstWeek] to [lastWeek], covering [first] to [last]. Month labels go over the first days from
     * [first] to [end], or to the last column's end when [end] is null.
     */
    private fun map(
        habit: Habit,
        days: Map<LocalDate, Int>,
        calendar: TaskCalendar,
        firstWeek: LocalDate,
        lastWeek: LocalDate,
        first: LocalDate,
        last: LocalDate,
        end: LocalDate?,
    ): HeatMap {
        val start = HabitStats.start(habit, days)
        val today = calendar.today
        val weeks = generateSequence(firstWeek) { it.plusWeeks(1) }.takeWhile { !it.isAfter(lastWeek) }.map { weekStart ->
            HabitStats.daysBetween(weekStart, weekStart.plusDays(HabitStats.DAYS_IN_WEEK - 1)).map { date ->
                val inMap = !date.isBefore(first) && !date.isAfter(last)
                HeatDay(
                    date = date,
                    shade = if (inMap) {
                        HabitStats.shade(habit, days, start = start, date = date, today = today)
                    } else {
                        HabitShade.BLANK
                    },
                    isToday = date == today,
                )
            }
        }.toList()
        val labelsEnd = end ?: lastWeek.plusDays(HabitStats.DAYS_IN_WEEK - 1)
        val months = weeks.flatMapIndexed { column, week ->
            week.filter { it.date.dayOfMonth == 1 && !it.date.isBefore(first) && !it.date.isAfter(labelsEnd) }
                .map { column to YearMonth.from(it.date) }
        }
        return HeatMap(first = first, last = last, weeks = weeks, months = months)
    }
}
