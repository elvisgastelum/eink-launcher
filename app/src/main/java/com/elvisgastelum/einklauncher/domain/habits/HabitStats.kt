package com.elvisgastelum.einklauncher.domain.habits

import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.LocalDate

/** One square of a habit's days: blank before the habit started, then from empty to black as the day fills. */
enum class HabitShade { BLANK, EMPTY, LIGHT, DARK, BLACK }

/** Today's box of a habit: empty, part of a count habit's target, or done. */
enum class HabitBox { EMPTY, PARTIAL, FULL }

/** How many of the habits due today are done. */
data class DoneToday(val done: Int, val due: Int)

/**
 * A habit's numbers from its stored [days] (date to count; a missing day is 0), for "today" and the week rule of a
 * [TaskCalendar]. A day is done when its count meets the target. Today counts once it is done; until then it neither
 * counts nor breaks anything, as the day is not over.
 */
object HabitStats {
    /** The first day of the habit: the day it was made, or an earlier day that holds a count. */
    fun start(habit: Habit, days: Map<LocalDate, Int>): LocalDate {
        val earliest = days.filterValues { it > 0 }.keys.minOrNull()
        return if (earliest != null && earliest.isBefore(habit.since)) earliest else habit.since
    }

    /**
     * True when [date] is one of the habit's days, from its [start]: every day, a picked weekday, or any day for a number of
     * times a week. The other days are days off, which never break a streak.
     */
    fun isScheduled(habit: Habit, days: Map<LocalDate, Int>, date: LocalDate): Boolean =
        isScheduled(habit, start(habit, days), date)

    /**
     * True when the habit is due today: today is one of its days and, for a number of times a week, the week still needs
     * a time or today is already done.
     */
    fun isDueToday(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar): Boolean {
        val today = calendar.today
        if (!isScheduled(habit, days, today)) return false
        val schedule = habit.schedule as? HabitSchedule.TimesAWeek ?: return true
        if (isDone(habit, days, today)) return true
        return timesThisWeek(habit, days, calendar) < schedule.times
    }

    /** The current streak: the habit's days done in a row up to [today], skipping days off. */
    fun dayStreak(habit: Habit, days: Map<LocalDate, Int>, today: LocalDate): Int {
        val start = start(habit, days)
        var date = if (isDone(habit, days, today)) today else today.minusDays(1)
        var streak = 0
        while (!date.isBefore(start)) {
            if (isScheduled(habit, start, date)) {
                if (!isDone(habit, days, date)) break
                streak++
            }
            date = date.minusDays(1)
        }
        return streak
    }

    /**
     * Weeks in a row (the locale's weeks) up to this one in which every day of the habit was done or, for a number of
     * times a week, the times were met. This week counts once it is met and does not break the row while it can still be.
     */
    fun weeksInARow(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar): Int {
        val start = start(habit, days)
        val today = calendar.today
        var weekStart = weekStart(calendar, today)
        var weeks = 0
        while (!weekStart.plusDays(DAYS_IN_WEEK - 1).isBefore(start)) {
            when (weekResult(habit, days, start, weekStart, today)) {
                WeekResult.MET -> weeks++
                WeekResult.OPEN -> Unit
                WeekResult.BROKEN -> return weeks
            }
            weekStart = weekStart.minusDays(DAYS_IN_WEEK)
        }
        return weeks
    }

    /** The days done this week (the locale's week), today included once done. */
    fun timesThisWeek(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar): Int {
        val weekStart = weekStart(calendar, calendar.today)
        return daysBetween(weekStart, calendar.today).count { isDone(habit, days, it) }
    }

    /** The average count of the habit's days this month, from its start; 0 when there are none yet. */
    fun averageThisMonth(habit: Habit, days: Map<LocalDate, Int>, calendar: TaskCalendar): Double {
        val start = start(habit, days)
        val today = calendar.today
        val counted = daysBetween(today.withDayOfMonth(1), today)
            .filter { isScheduled(habit, start, it) }
            .filter { it != today || isDone(habit, days, today) }
        if (counted.isEmpty()) return 0.0
        return counted.sumOf { count(days, it) }.toDouble() / counted.size
    }

    /**
     * The last [count] days up to [today], oldest first: BLANK before the start; BLACK when done; for a count habit DARK
     * from half the target and LIGHT from a quarter; LIGHT for a day off with nothing done; EMPTY otherwise.
     */
    fun lastDays(habit: Habit, days: Map<LocalDate, Int>, today: LocalDate, count: Int = 7): List<HabitShade> {
        val start = start(habit, days)
        return daysBetween(today.minusDays(count - 1L), today).map { date ->
            val value = count(days, date)
            when {
                date.isBefore(start) -> HabitShade.BLANK
                HabitRules.isDone(habit, value) -> HabitShade.BLACK
                habit.kind == HabitKind.COUNT && value * 2 >= habit.target && value > 0 -> HabitShade.DARK
                habit.kind == HabitKind.COUNT && value * 4 >= habit.target && value > 0 -> HabitShade.LIGHT
                !isScheduled(habit, start, date) -> HabitShade.LIGHT
                else -> HabitShade.EMPTY
            }
        }
    }

    /** Today's box for today's [count]. */
    fun box(habit: Habit, count: Int): HabitBox = when {
        HabitRules.isDone(habit, count) -> HabitBox.FULL
        count > 0 -> HabitBox.PARTIAL
        else -> HabitBox.EMPTY
    }

    /** How many of [habits] are due today ([isDueToday]) and how many of those are done. */
    fun doneToday(habits: List<Habit>, history: HabitHistory, calendar: TaskCalendar): DoneToday {
        val due = habits.filter { isDueToday(it, history.of(it.id), calendar) }
        val done = due.count { HabitRules.isDone(it, history.count(it.id, calendar.today)) }
        return DoneToday(done = done, due = due.size)
    }

    /** How many of [habits] are left today: due today ([isDueToday]) and today's count below the target. */
    fun leftToday(habits: List<Habit>, history: HabitHistory, calendar: TaskCalendar): Int =
        doneToday(habits, history, calendar).let { it.due - it.done }

    private enum class WeekResult { MET, OPEN, BROKEN }

    /**
     * Whether the week from [weekStart] met the habit. A week after [today] has not happened; the week holding [today]
     * is OPEN while it is not met but still can be. A week with none of the habit's days (before its start) is OPEN.
     */
    private fun weekResult(
        habit: Habit,
        days: Map<LocalDate, Int>,
        start: LocalDate,
        weekStart: LocalDate,
        today: LocalDate,
    ): WeekResult {
        val week = daysBetween(weekStart, weekStart.plusDays(DAYS_IN_WEEK - 1))
        return when (val schedule = habit.schedule) {
            is HabitSchedule.TimesAWeek -> {
                val done = week.count { !it.isAfter(today) && isDone(habit, days, it) }
                // Days that can still be done: today while open, and the days after it.
                val left = week.count { it.isAfter(today) || (it == today && !isDone(habit, days, it)) }
                when {
                    done >= schedule.times -> WeekResult.MET
                    done + left >= schedule.times -> WeekResult.OPEN
                    else -> WeekResult.BROKEN
                }
            }
            else -> {
                val due = week.filter { isScheduled(habit, start, it) }
                when {
                    due.isEmpty() -> WeekResult.OPEN
                    due.any { it.isBefore(today) && !isDone(habit, days, it) } -> WeekResult.BROKEN
                    due.all { isDone(habit, days, it) } -> WeekResult.MET
                    else -> WeekResult.OPEN
                }
            }
        }
    }

    private fun isScheduled(habit: Habit, start: LocalDate, date: LocalDate): Boolean {
        if (date.isBefore(start)) return false
        return when (val schedule = habit.schedule) {
            HabitSchedule.EveryDay, is HabitSchedule.TimesAWeek -> true
            is HabitSchedule.Days -> date.dayOfWeek in schedule.days
        }
    }

    private fun isDone(habit: Habit, days: Map<LocalDate, Int>, date: LocalDate): Boolean =
        HabitRules.isDone(habit, count(days, date))

    private fun count(days: Map<LocalDate, Int>, date: LocalDate): Int = days[date] ?: 0

    /** The first day of [date]'s week in [calendar]'s locale. */
    private fun weekStart(calendar: TaskCalendar, date: LocalDate): LocalDate =
        date.with(calendar.weekFields.dayOfWeek(), 1)

    /** Every day from [first] to [last], both included; none when [last] is before [first]. */
    private fun daysBetween(first: LocalDate, last: LocalDate): List<LocalDate> =
        generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()

    private const val DAYS_IN_WEEK = 7L
}
