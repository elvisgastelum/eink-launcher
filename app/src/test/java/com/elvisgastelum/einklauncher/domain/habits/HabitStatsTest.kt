package com.elvisgastelum.einklauncher.domain.habits

import com.elvisgastelum.einklauncher.domain.habits.HabitShade.BLACK
import com.elvisgastelum.einklauncher.domain.habits.HabitShade.BLANK
import com.elvisgastelum.einklauncher.domain.habits.HabitShade.DARK
import com.elvisgastelum.einklauncher.domain.habits.HabitShade.EMPTY
import com.elvisgastelum.einklauncher.domain.habits.HabitShade.LIGHT
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saturday 12 December 2026; the UK week runs Monday 7 to Sunday 13, the US week Sunday 6 to Saturday 12. */
class HabitStatsTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val uk = TaskCalendar(today, WeekFields.of(Locale.UK))
    private val us = TaskCalendar(today, WeekFields.of(Locale.US))

    private fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)
    private fun nov(day: Int): LocalDate = LocalDate.of(2026, 11, day)

    private fun habit(
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        since: LocalDate = nov(1),
        id: Long = 1,
    ) = Habit(id, 3, "h$id", kind, target, schedule, null, id, since)

    private fun done(vararg dates: LocalDate): Map<LocalDate, Int> = dates.associateWith { 1 }

    private val monWedFri = HabitSchedule.Days(setOf(MONDAY, WEDNESDAY, FRIDAY))

    @Test
    fun anEveryDayStreakCountsTheDaysInARowAndTodayOnlyOnceDone() {
        val read = habit()
        val firstToEleventh = (1..11).map(::dec).toTypedArray()
        assertEquals(11, HabitStats.dayStreak(read, done(*firstToEleventh), today))
        assertEquals(12, HabitStats.dayStreak(read, done(*firstToEleventh, today), today))
        // A missed day breaks it.
        val missedFifth = firstToEleventh.filter { it != dec(5) }.toTypedArray()
        assertEquals(6, HabitStats.dayStreak(read, done(*missedFifth), today))
        // Yesterday missed: nothing in a row, and today on its own once done.
        assertEquals(0, HabitStats.dayStreak(read, done(dec(10)), today))
        assertEquals(1, HabitStats.dayStreak(read, done(today), today))
    }

    @Test
    fun aStreakSkipsDaysOffSoTheyNeverBreakIt() {
        val run = habit(monWedFri)
        // Monday 30 November to Friday 11 December: six days of the habit, with eight days off between them.
        val sixDays = done(nov(30), dec(2), dec(4), dec(7), dec(9), dec(11))
        assertEquals(6, HabitStats.dayStreak(run, sixDays, today))
        // Saturday is a day off: today neither breaks nor counts, done or not.
        assertEquals(6, HabitStats.dayStreak(run, sixDays + done(today), today))
        // A tick on a day off neither counts nor breaks.
        assertEquals(6, HabitStats.dayStreak(run, sixDays + done(dec(8)), today))
        // A missed habit day does break it.
        assertEquals(3, HabitStats.dayStreak(run, sixDays - dec(4), today))
    }

    @Test
    fun aCountHabitDayCountsOnceItMeetsTheTarget() {
        val water = habit(kind = HabitKind.COUNT, target = 8)
        val days = mapOf(dec(9) to 8, dec(10) to 9, dec(11) to 8, today to 5)
        assertEquals(3, HabitStats.dayStreak(water, days, today))
        assertEquals(4, HabitStats.dayStreak(water, days + (today to 8), today))
        assertEquals(1, HabitStats.dayStreak(water, days + (dec(10) to 7), today))
    }

    @Test
    fun aStreakStartsWithTheHabitOrAnEarlierStoredDay() {
        val read = habit(since = dec(10))
        assertEquals(dec(10), HabitStats.start(read, done(dec(10), dec(11))))
        assertEquals(2, HabitStats.dayStreak(read, done(dec(10), dec(11)), today))
        // A day ticked before the habit was made moves its start back.
        assertEquals(dec(8), HabitStats.start(read, done(dec(8), dec(11))))
        assertEquals(4, HabitStats.dayStreak(read, done(dec(8), dec(9), dec(10), dec(11)), today))
        assertFalse(HabitStats.isScheduled(read, done(dec(11)), dec(9)))
        assertTrue(HabitStats.isScheduled(read, done(dec(11)), dec(10)))
    }

    @Test
    fun pickedWeekdaysAreTheHabitsDaysAndEveryOtherDayIsOff() {
        val run = habit(monWedFri)
        assertTrue(HabitStats.isScheduled(run, emptyMap(), dec(7)))
        assertFalse(HabitStats.isScheduled(run, emptyMap(), dec(8)))
        assertTrue(HabitStats.isScheduled(habit(), emptyMap(), dec(8)))
        assertTrue(HabitStats.isScheduled(habit(HabitSchedule.TimesAWeek(3)), emptyMap(), dec(8)))
    }

    @Test
    fun weeksInARowNeedEveryPickedDayAndThisWeekWaitsForToday() {
        val run = habit(HabitSchedule.Days(setOf(MONDAY, WEDNESDAY, SATURDAY)))
        val fullWeeks = done(
            nov(23), nov(25), nov(28),
            nov(30), dec(2), dec(5),
            dec(7), dec(9),
        ) + done(nov(16), nov(21))
        // 18 November was missed; this week's Saturday is today and still open.
        assertEquals(2, HabitStats.weeksInARow(run, fullWeeks, uk))
        assertEquals(3, HabitStats.weeksInARow(run, fullWeeks + done(today), uk))
        // A missed day earlier this week breaks the row at once.
        assertEquals(0, HabitStats.weeksInARow(run, fullWeeks - dec(7), uk))
        // Days off do not matter.
        assertEquals(2, HabitStats.weeksInARow(run, fullWeeks + done(dec(1), dec(8)), uk))
    }

    @Test
    fun timesAWeekCountInTheLocalesWeekAndThisWeekWaitsUntilMet() {
        val meditate = habit(HabitSchedule.TimesAWeek(3))
        val days = done(dec(6), dec(8), dec(10))
        assertEquals(2, HabitStats.timesThisWeek(meditate, days, uk))
        assertEquals(3, HabitStats.timesThisWeek(meditate, days, us))
        assertEquals(3, HabitStats.timesThisWeek(meditate, days + done(today), uk))

        // Weeks of 3 in a row, UK weeks: 23-29 Nov has 2, 30 Nov-6 Dec has 3, this week 2 so far.
        val weeks = done(nov(24), nov(26), dec(1), dec(3), dec(6), dec(8), dec(10))
        assertEquals(1, HabitStats.weeksInARow(meditate, weeks, uk))
        assertEquals(2, HabitStats.weeksInARow(meditate, weeks + done(today), uk))
    }

    @Test
    fun aHabitIsDueTodayOnItsDaysAndForTimesAWeekUntilTheWeekIsMet() {
        assertTrue(HabitStats.isDueToday(habit(), emptyMap(), uk))
        assertFalse(HabitStats.isDueToday(habit(monWedFri), emptyMap(), uk))
        assertTrue(HabitStats.isDueToday(habit(HabitSchedule.Days(setOf(SATURDAY))), emptyMap(), uk))
        val meditate = habit(HabitSchedule.TimesAWeek(3))
        assertTrue(HabitStats.isDueToday(meditate, done(dec(8), dec(10)), uk))
        assertFalse(HabitStats.isDueToday(meditate, done(dec(7), dec(8), dec(10)), uk))
        assertTrue(HabitStats.isDueToday(meditate, done(dec(7), dec(8), dec(10), today), uk))
        assertFalse(HabitStats.isDueToday(habit(since = today.plusDays(1)), emptyMap(), uk))
    }

    @Test
    fun theAverageCoversThisMonthsDaysFromTheStartAndTodayOnceDone() {
        val water = habit(kind = HabitKind.COUNT, target = 8)
        // 1 to 11 December hold 70 glasses; 30 November is last month.
        val month = (1..11).associate { dec(it) to if (it <= 4) 7 else 6 } + (nov(30) to 8)
        assertEquals(70.0 / 11, HabitStats.averageThisMonth(water, month + (today to 5), uk), 1e-9)
        assertEquals(78.0 / 12, HabitStats.averageThisMonth(water, month + (today to 8), uk), 1e-9)
        // Only the habit's days, from its start.
        val sinceTenth = habit(kind = HabitKind.COUNT, target = 8, since = dec(10))
        assertEquals(7.0, HabitStats.averageThisMonth(sinceTenth, mapOf(dec(10) to 6, dec(11) to 8), uk), 1e-9)
        val weekdays = habit(monWedFri, kind = HabitKind.COUNT, target = 8, since = dec(7))
        assertEquals(
            5.0,
            HabitStats.averageThisMonth(weekdays, mapOf(dec(7) to 4, dec(8) to 8, dec(9) to 6, dec(11) to 5), uk),
            1e-9,
        )
        assertEquals(0.0, HabitStats.averageThisMonth(habit(kind = HabitKind.COUNT, target = 8, since = today), emptyMap(), uk), 0.0)
    }

    @Test
    fun theLastSevenDaysShowDoneMissedAndDaysOff() {
        val run = habit(monWedFri, since = dec(7))
        assertEquals(
            listOf(BLANK, BLACK, LIGHT, EMPTY, LIGHT, BLACK, LIGHT),
            HabitStats.lastDays(run, done(dec(7), dec(11)), today),
        )
        // Today is empty until done.
        assertEquals(listOf(BLACK, EMPTY), HabitStats.lastDays(habit(), done(dec(11)), today, count = 2))
    }

    @Test
    fun aCountSquareDarkensAtAQuarterHalfAndAllOfTheTarget() {
        val water = habit(kind = HabitKind.COUNT, target = 8)
        val days = mapOf(dec(6) to 0, dec(7) to 1, dec(8) to 2, dec(9) to 4, dec(10) to 7, dec(11) to 8, today to 10)
        assertEquals(listOf(EMPTY, EMPTY, LIGHT, DARK, DARK, BLACK, BLACK), HabitStats.lastDays(water, days, today))
    }

    @Test
    fun todaysBoxIsEmptyPartOrFull() {
        assertEquals(HabitBox.EMPTY, HabitStats.box(habit(), 0))
        assertEquals(HabitBox.FULL, HabitStats.box(habit(), 1))
        val water = habit(kind = HabitKind.COUNT, target = 8)
        assertEquals(HabitBox.EMPTY, HabitStats.box(water, 0))
        assertEquals(HabitBox.PARTIAL, HabitStats.box(water, 5))
        assertEquals(HabitBox.FULL, HabitStats.box(water, 8))
    }

    @Test
    fun doneTodayCountsTheHabitsDueTodayAndTheDoneOnes() {
        val habits = listOf(
            habit(id = 1),
            habit(kind = HabitKind.COUNT, target = 8, id = 2),
            habit(id = 3),
            habit(HabitSchedule.Days(setOf(MONDAY, WEDNESDAY, SATURDAY)), id = 4),
            habit(HabitSchedule.TimesAWeek(3), id = 5),
            habit(monWedFri, id = 6),
        )
        val history = HabitHistory(
            mapOf(
                1L to done(today),
                2L to mapOf(today to 5),
                3L to done(today),
                4L to done(today),
                5L to done(dec(8), dec(10)),
                6L to done(today),
            ),
        )
        assertEquals(DoneToday(done = 3, due = 5), HabitStats.doneToday(habits, history, uk))
    }

    private fun left(habit: Habit, vararg counts: Pair<LocalDate, Int>, calendar: TaskCalendar = uk): Int =
        HabitStats.leftToday(listOf(habit), HabitHistory(mapOf(habit.id to mapOf(*counts))), calendar)

    @Test
    fun anEveryDayHabitIsLeftUntilItIsDoneToday() {
        assertEquals(1, left(habit()))
        assertEquals(0, left(habit(), today to 1))
    }

    @Test
    fun aDaysHabitIsLeftOnItsDaysAndNotOnADayOff() {
        // Today is a Saturday.
        assertEquals(1, left(habit(HabitSchedule.Days(setOf(SATURDAY, MONDAY)))))
        assertEquals(0, left(habit(monWedFri)))
    }

    @Test
    fun aTimesAWeekHabitIsLeftWhileTheWeekIsNotMetAndNotDoneToday() {
        val twice = habit(HabitSchedule.TimesAWeek(2))
        assertEquals(1, left(twice, dec(7) to 1))
        // Met by Monday and Tuesday: not due, so not left.
        assertEquals(0, left(twice, dec(7) to 1, dec(8) to 1))
        // Met with today: done today, not left.
        assertEquals(0, left(twice, dec(7) to 1, today to 1))
    }

    @Test
    fun aCountHabitIsLeftBelowItsTargetAndNotAtIt() {
        val water = habit(kind = HabitKind.COUNT, target = 3)
        assertEquals(1, left(water, today to 2))
        assertEquals(0, left(water, today to 3))
        assertEquals(0, left(water, today to 4))
    }

    @Test
    fun leftTodayCountsEveryHabitLeft() {
        val habits = listOf(habit(id = 1), habit(id = 2), habit(monWedFri, id = 3))
        val history = HabitHistory(mapOf(2L to mapOf(today to 1)))
        assertEquals(1, HabitStats.leftToday(habits, history, uk))
    }
}
