package com.elvisgastelum.einklauncher.ui.tasks.habits

import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The pure labels of the habit list and the New habit page; "today" is Saturday 2026-12-12. */
class HabitLabelsTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val uk = Locale.UK
    private val calendar = TaskCalendar(today, WeekFields.of(uk))

    private fun habit(
        id: Long = 1,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        since: LocalDate = today.minusDays(60),
    ) = Habit(id, 1, "Habit", kind, target, schedule, null, id, since)

    /** Days with [count] on each of the [last] days up to today. */
    private fun run(last: Int, count: Int = 1, skip: Set<Int> = emptySet()): Map<LocalDate, Int> =
        (0 until last).filter { it !in skip }.associate { today.minusDays(it.toLong()) to count }

    @Test
    fun anEveryDayYesOrNoLineIsItsDayStreak() {
        assertEquals("12-day streak", habitLine(habit(), run(12), calendar, uk))
        assertEquals("1-day streak", habitLine(habit(), run(1), calendar, uk))
        assertEquals("0-day streak", habitLine(habit(), emptyMap(), calendar, uk))
    }

    @Test
    fun aDayOffNeverBreaksTheStreakOfADaysHabit() {
        // Wed and Sat: the days between are off. Last week's Wed 2 was missed, so the row is this week only.
        val schedule = HabitSchedule.Days(setOf(DayOfWeek.SATURDAY, DayOfWeek.WEDNESDAY))
        val days = mapOf(today to 1, today.minusDays(3) to 1, today.minusDays(7) to 1)
        assertEquals("Wed, Sat · 1 week in a row", habitLine(habit(schedule = schedule), days, calendar, uk))
    }

    @Test
    fun aCountHabitLineIsItsAverageADay() {
        val count = habit(kind = HabitKind.COUNT, target = 8)
        // Dec 1 to 11 (11 days) with 7 on 10 days and 0 on one, today (6 of 8) not yet done: not counted.
        val days = (1..11).associate { LocalDate.of(2026, 12, it) to 7 } + (LocalDate.of(2026, 12, 11) to 0) +
            (today to 6)
        // (10 * 7) / 11 = 6.36 -> 6.4
        assertEquals("Average 6.4 a day", habitLine(count.copy(since = LocalDate.of(2026, 12, 1)), days, calendar, uk))
    }

    @Test
    fun theAverageDropsAWholeNumbersFraction() {
        val count = habit(kind = HabitKind.COUNT, target = 6, since = LocalDate.of(2026, 12, 11))
        val days = mapOf(LocalDate.of(2026, 12, 11) to 6)
        assertEquals("Average 6 a day", habitLine(count, days, calendar, uk))
    }

    @Test
    fun theAverageRoundsHalfUp() {
        // 13 over two days is 6.5.
        val count = habit(kind = HabitKind.COUNT, target = 6, since = LocalDate.of(2026, 12, 10))
        val days = mapOf(LocalDate.of(2026, 12, 10) to 7, LocalDate.of(2026, 12, 11) to 6)
        assertEquals("Average 6.5 a day", habitLine(count, days, calendar, uk))
    }

    @Test
    fun aDaysHabitLineNamesItsDaysInWeekOrderAndItsWeeksInARow() {
        val schedule = HabitSchedule.Days(setOf(DayOfWeek.SATURDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val habit = habit(schedule = schedule)
        // This week Mon 7, Wed 9 and Sat 12 are done, and so were Mon 30 Nov, Wed 2 and Sat 5 of the week before.
        val days = listOf(
            LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 12),
            LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 5),
        ).associateWith { 1 }
        val line = habitLine(habit, days, calendar, uk)
        assertEquals("Mon, Wed, Sat · 2 weeks in a row", line)
    }

    @Test
    fun aDaysHabitLineReadsOneWeekInARow() {
        val schedule = HabitSchedule.Days(setOf(DayOfWeek.SATURDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val days = listOf(7, 9, 12).associate { LocalDate.of(2026, 12, it) to 1 }
        assertEquals("Mon, Wed, Sat · 1 week in a row", habitLine(habit(schedule = schedule), days, calendar, uk))
    }

    @Test
    fun aTimesAWeekHabitLineCountsTheTimesThisWeek() {
        val three = habit(schedule = HabitSchedule.TimesAWeek(3))
        val days = mapOf(LocalDate.of(2026, 12, 8) to 1, LocalDate.of(2026, 12, 10) to 1)
        assertEquals("2 of 3 times this week", habitLine(three, days, calendar, uk))
        assertEquals("0 of 1 time this week", habitLine(habit(schedule = HabitSchedule.TimesAWeek(1)), emptyMap(), calendar, uk))
    }

    @Test
    fun aCountHabitOnTimesAWeekShowsTheTimesLine() {
        val count = habit(kind = HabitKind.COUNT, target = 8, schedule = HabitSchedule.TimesAWeek(4))
        val days = mapOf(LocalDate.of(2026, 12, 8) to 8, LocalDate.of(2026, 12, 9) to 3)
        assertEquals("1 of 4 times this week", habitLine(count, days, calendar, uk))
    }

    @Test
    fun theTodayLineCountsTheHabitsDoneOfThoseDue() {
        val habits = (1L..5L).map { habit(id = it) }
        val history = HabitHistory(mapOf(1L to mapOf(today to 1), 2L to mapOf(today to 1), 3L to mapOf(today to 1)))
        assertEquals("Saturday · 3 of 5 done today", todayLine(habits, history, calendar, uk))
    }

    @Test
    fun theTodayLineSaysWhenNothingIsDue() {
        val monday = habit(schedule = HabitSchedule.Days(setOf(DayOfWeek.MONDAY)))
        assertEquals("Saturday · Nothing due today", todayLine(listOf(monday), HabitHistory(), calendar, uk))
    }

    @Test
    fun howOftenReadsEachSchedule() {
        assertEquals("Every day", howOftenLabel(HabitSchedule.EveryDay, calendar, uk))
        val days = HabitSchedule.Days(setOf(DayOfWeek.SATURDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        assertEquals("Mon, Wed, Sat", howOftenLabel(days, calendar, uk))
        assertEquals("Days", howOftenLabel(HabitSchedule.Days(emptySet()), calendar, uk))
        assertEquals("3 times a week", howOftenLabel(HabitSchedule.TimesAWeek(3), calendar, uk))
        assertEquals("1 time a week", howOftenLabel(HabitSchedule.TimesAWeek(1), calendar, uk))
    }

    @Test
    fun theWeekOrderFollowsTheLocale() {
        val us = Locale.US
        val usCalendar = TaskCalendar(today, WeekFields.of(us))
        val days = HabitSchedule.Days(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY))
        assertEquals("Sun, Wed", howOftenLabel(days, usCalendar, us))
        assertEquals("Wed, Sun", howOftenLabel(days, calendar, uk))
    }

    @Test
    fun theTargetReadsADay() {
        assertEquals("8 a day", targetLabel(8))
    }
}
