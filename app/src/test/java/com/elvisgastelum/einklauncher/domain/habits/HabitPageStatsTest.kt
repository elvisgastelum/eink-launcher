package com.elvisgastelum.einklauncher.domain.habits

import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The numbers of a habit's page, its month page and the year. Saturday 12 December 2026, UK weeks from Monday. */
class HabitPageStatsTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val uk = TaskCalendar(today = today, weekFields = WeekFields.of(Locale.UK))
    private val us = TaskCalendar(today = today, weekFields = WeekFields.of(Locale.US))
    private val december = YearMonth.of(2026, 12)
    private val november = YearMonth.of(2026, 11)

    private fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)
    private fun nov(day: Int): LocalDate = LocalDate.of(2026, 11, day)

    private fun habit(
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        since: LocalDate = nov(1),
    ) = Habit(
        id = 1,
        projectId = 3,
        name = "h",
        kind = kind,
        target = target,
        schedule = schedule,
        group = null,
        order = 1,
        since = since,
    )

    private fun done(vararg dates: LocalDate): Map<LocalDate, Int> = dates.associateWith { 1 }

    private val monWedFri = HabitSchedule.Days(setOf(MONDAY, WEDNESDAY, FRIDAY))

    @Test
    fun theBestStreakIsTheLongestRunOfDaysDoneAndTodayCountsOnceDone() {
        val read = habit(since = nov(20))
        // 20 to 24 November (5), then 1 to 3 December (3), then 10 and 11 December.
        val days = done(nov(20), nov(21), nov(22), nov(23), nov(24), dec(1), dec(2), dec(3), dec(10), dec(11))
        assertEquals(5, HabitStats.bestDayStreak(read, days, today))
        assertEquals(2, HabitStats.dayStreak(read, days, today))
        // A run up to today, with today done, is the best once it is the longest.
        val run = (5..12).map(::dec).toTypedArray()
        assertEquals(8, HabitStats.bestDayStreak(habit(since = dec(5)), done(*run), today))
        assertEquals(0, HabitStats.bestDayStreak(habit(since = today), emptyMap(), today))
    }

    @Test
    fun theBestStreakSkipsDaysOff() {
        val run = habit(monWedFri, since = nov(30))
        // Mon 30 Nov, Wed 2, Fri 4, Mon 7, Wed 9 done; Fri 11 missed.
        val days = done(nov(30), dec(2), dec(4), dec(7), dec(9))
        assertEquals(5, HabitStats.bestDayStreak(run, days, today))
    }

    @Test
    fun theBestWeeksInARowAreTheLongestRunOfWeeksMet() {
        val meditate = habit(HabitSchedule.TimesAWeek(2), since = nov(2))
        // Weeks of 2, 9 and 16 November met; 23 November once; 30 November and 7 December met.
        val days = done(nov(2), nov(3), nov(9), nov(10), nov(16), nov(17), nov(23), nov(30), dec(1), dec(7), dec(8))
        assertEquals(3, HabitStats.bestWeeksInARow(meditate, days, uk))
        assertEquals(2, HabitStats.weeksInARow(meditate, days, uk))
        // This week counts once it is met, and does not break the row while it still can be.
        assertEquals(1, HabitStats.bestWeeksInARow(meditate, done(dec(7), dec(8)), uk))
        assertEquals(0, HabitStats.bestWeeksInARow(meditate, done(dec(7)), uk))
    }

    @Test
    fun aMonthCountsItsDaysUpToTodayAndTodayOnlyOnceDone() {
        val read = habit(since = nov(1))
        // December: 1 to 11 are past, 7 missed; today is open.
        val days = done(*((1..11).map(::dec) - dec(7)).toTypedArray())
        assertEquals(DoneDays(done = 10, due = 11), HabitStats.monthDone(read, days, december, today))
        assertEquals(DoneDays(done = 11, due = 12), HabitStats.monthDone(read, days + (today to 1), december, today))
        // A whole past month, and one before the habit started.
        assertEquals(DoneDays(done = 0, due = 30), HabitStats.monthDone(read, days, november, today))
        assertEquals(DoneDays(done = 0, due = 0), HabitStats.monthDone(read, days, YearMonth.of(2026, 10), today))
        // Only the habit's days are due.
        val run = habit(monWedFri, since = nov(1))
        assertEquals(DoneDays(done = 2, due = 5), HabitStats.monthDone(run, done(dec(2), dec(8), dec(9)), december, today))
    }

    @Test
    fun theMissedDaysAreThePastDaysOfTheHabitNotDone() {
        val read = habit(since = dec(5))
        val days = done(dec(5), dec(6), dec(8), dec(9), dec(10), dec(11))
        assertEquals(listOf(dec(7)), HabitStats.missedDays(read, days, december, today))
        // Today is never missed, nor are days off or days before the start.
        val run = habit(monWedFri, since = dec(2))
        assertEquals(listOf(dec(4), dec(9)), HabitStats.missedDays(run, done(dec(2), dec(7), dec(11)), december, today))
        // A number of times a week has no missed days.
        assertEquals(emptyList<LocalDate>(), HabitStats.missedDays(habit(HabitSchedule.TimesAWeek(3)), emptyMap(), december, today))
    }

    @Test
    fun doneDaysCountEveryDayDoneBetweenTwoDates() {
        val water = habit(kind = HabitKind.COUNT, target = 8)
        val days = mapOf(dec(1) to 8, dec(2) to 7, dec(3) to 9, nov(30) to 8, today to 8)
        assertEquals(3, HabitStats.doneDays(water, days, dec(1), today))
        assertEquals(1, HabitStats.doneDays(water, days, nov(1), nov(30)))
    }

    @Test
    fun mostOftenIsTheWeekdayDoneMostAndTheWeeksFirstOnATie() {
        val read = habit()
        // Sundays 29 November and 6 December, Tuesday 1 December.
        assertEquals(SUNDAY, HabitStats.mostOften(read, done(nov(29), dec(6), dec(1)), nov(1), today, uk))
        // A tie: Tuesday 1 and Sunday 6. The UK week starts on Monday, the US one on Sunday.
        assertEquals(TUESDAY, HabitStats.mostOften(read, done(dec(1), dec(6)), nov(1), today, uk))
        assertEquals(SUNDAY, HabitStats.mostOften(read, done(dec(1), dec(6)), nov(1), today, us))
        assertNull(HabitStats.mostOften(read, emptyMap(), nov(1), today, uk))
        // Only the days between the dates count.
        assertEquals(TUESDAY, HabitStats.mostOften(read, done(nov(29), dec(6), dec(1)), dec(1), dec(5), uk))
    }

    @Test
    fun theYearsAverageCoversItsDaysFromTheStartAndTodayOnceDone() {
        val water = habit(kind = HabitKind.COUNT, target = 8, since = dec(9))
        // 9, 10 and 11 December, today open: (4 + 8 + 6) / 3.
        val days = mapOf(dec(9) to 4, dec(10) to 8, dec(11) to 6, today to 2)
        assertEquals(6.0, HabitStats.average(water, days, LocalDate.of(2026, 1, 1), today), 0.0001)
        assertEquals(6.0, HabitStats.averageThisMonth(water, days, uk), 0.0001)
        assertEquals(0.0, HabitStats.average(habit(since = today), emptyMap(), LocalDate.of(2026, 1, 1), today), 0.0)
    }
}
