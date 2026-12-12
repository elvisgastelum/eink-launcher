package com.elvisgastelum.einklauncher.domain.habits

import com.elvisgastelum.einklauncher.domain.habits.HabitShade.BLACK
import com.elvisgastelum.einklauncher.domain.habits.HabitShade.BLANK
import com.elvisgastelum.einklauncher.domain.habits.HabitShade.DARK
import com.elvisgastelum.einklauncher.domain.habits.HabitShade.EMPTY
import com.elvisgastelum.einklauncher.domain.habits.HabitShade.LIGHT
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saturday 12 December 2026; the UK week runs Monday 7 to Sunday 13, the US week Sunday 6 to Saturday 12. */
class HabitHeatMapTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val uk = TaskCalendar(today = today, weekFields = WeekFields.of(Locale.UK))
    private val us = TaskCalendar(today = today, weekFields = WeekFields.of(Locale.US))

    private fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)

    private fun habit(
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        since: LocalDate = LocalDate.of(2026, 11, 1),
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

    private fun HeatMap.day(date: LocalDate): HeatDay = weeks.flatten().single { it.date == date }

    @Test
    fun aPageIsTwentySixWeeksOfSevenDaysInTheLocalesWeekOrderEndingWithTodaysWeek() {
        val map = HabitHeatMap.page(habit(), emptyMap(), uk, back = 0)
        assertEquals(HabitHeatMap.PAGE_WEEKS, map.weeks.size)
        assertTrue(map.weeks.all { it.size == 7 })
        // Monday 15 June to Sunday 13 December: one column per week, Monday first.
        assertEquals(LocalDate.of(2026, 6, 15), map.weeks.first().first().date)
        assertEquals(dec(13), map.weeks.last().last().date)
        assertTrue(map.weeks.all { week -> week.map { it.date.dayOfWeek } == DayOfWeek.entries })
        assertEquals(LocalDate.of(2026, 6, 15), map.first)
        // The map's days end today: tomorrow is drawn as nothing.
        assertEquals(today, map.last)
        // The US week starts on Sunday, so its last column runs Sunday 6 to Saturday 12.
        val usMap = HabitHeatMap.page(habit(), emptyMap(), us, back = 0)
        assertEquals((6..12).map(::dec), usMap.weeks.last().map { it.date })
        assertEquals(SUNDAY, usMap.weeks.first().first().date.dayOfWeek)
    }

    @Test
    fun aYesOrNoHabitShowsDoneBlackMissedEmptyDaysOffLightAndNothingBeforeItsStartOrAfterToday() {
        val run = habit(HabitSchedule.Days(setOf(MONDAY, WEDNESDAY, SATURDAY)), since = dec(7))
        val map = HabitHeatMap.page(run, mapOf(dec(7) to 1, dec(10) to 1), uk, back = 0)
        assertEquals(
            listOf(BLACK, LIGHT, EMPTY, BLACK, LIGHT, EMPTY, BLANK),
            map.weeks.last().map { it.shade },
        )
        // Before the start nothing is drawn.
        assertEquals(BLANK, map.day(dec(6)).shade)
        // A done day off is black too.
        assertEquals(BLACK, map.day(dec(10)).shade)
    }

    @Test
    fun aCountHabitShadesAtAQuarterHalfAndAllOfTheTargetAndItsDaysOffAreLight() {
        val water = habit(HabitSchedule.Days(DayOfWeek.entries.toSet() - SUNDAY), HabitKind.COUNT, target = 8)
        val days = mapOf(dec(1) to 1, dec(2) to 2, dec(3) to 3, dec(4) to 4, dec(5) to 7, dec(7) to 8, dec(8) to 12)
        val map = HabitHeatMap.page(water, days, uk, back = 0)
        assertEquals(EMPTY, map.day(dec(1)).shade) // below a quarter
        assertEquals(LIGHT, map.day(dec(2)).shade) // a quarter
        assertEquals(LIGHT, map.day(dec(3)).shade)
        assertEquals(DARK, map.day(dec(4)).shade) // half
        assertEquals(DARK, map.day(dec(5)).shade)
        assertEquals(LIGHT, map.day(dec(6)).shade) // Sunday, a day off
        assertEquals(BLACK, map.day(dec(7)).shade) // the target
        assertEquals(BLACK, map.day(dec(8)).shade) // above it
        assertEquals(EMPTY, map.day(dec(9)).shade) // nothing
    }

    @Test
    fun aCountHabitsShadesAtSmallTargetsFollowTheQuarterAndHalfRule() {
        // For each target, the shade of a day at each count from 0 to the target.
        val expected = mapOf(
            1 to listOf(EMPTY, BLACK),
            2 to listOf(EMPTY, DARK, BLACK),
            3 to listOf(EMPTY, LIGHT, DARK, BLACK),
            // One of five is under a quarter, so it shows as empty.
            5 to listOf(EMPTY, EMPTY, LIGHT, DARK, DARK, BLACK),
        )
        expected.forEach { (target, shades) ->
            val water = habit(kind = HabitKind.COUNT, target = target)
            val actual = (0..target).map { count ->
                val days = if (count > 0) mapOf(dec(10) to count) else emptyMap()
                HabitHeatMap.page(water, days, uk, back = 0).day(dec(10)).shade
            }
            assertEquals("target $target", shades, actual)
        }
    }

    @Test
    fun onlyTodayIsOutlined() {
        val map = HabitHeatMap.page(habit(), emptyMap(), uk, back = 0)
        assertEquals(listOf(today), map.weeks.flatten().filter { it.isToday }.map { it.date })
        assertTrue(HabitHeatMap.page(habit(), emptyMap(), uk, back = 1).weeks.flatten().none { it.isToday })
        // Today is outlined whatever its shade.
        assertEquals(BLACK, HabitHeatMap.page(habit(), mapOf(today to 1), uk, back = 0).day(today).shade)
    }

    @Test
    fun pagingBackShowsTheTwentySixWeeksBefore() {
        val read = habit(since = LocalDate.of(2025, 1, 1))
        val map = HabitHeatMap.page(read, mapOf(LocalDate.of(2026, 6, 1) to 1), uk, back = 1)
        // Monday 15 December 2025 to Sunday 14 June 2026.
        assertEquals(LocalDate.of(2025, 12, 15), map.first)
        assertEquals(LocalDate.of(2026, 6, 14), map.last)
        assertEquals(LocalDate.of(2026, 6, 14), map.weeks.last().last().date)
        assertEquals(BLACK, map.day(LocalDate.of(2026, 6, 1)).shade)
        assertEquals(EMPTY, map.day(LocalDate.of(2026, 6, 2)).shade)
        assertEquals(LocalDate.of(2025, 6, 16), HabitHeatMap.page(read, emptyMap(), uk, back = 2).first)
    }

    @Test
    fun theOldestPageHoldsTheWeekTheHabitStarted() {
        // Monday 15 June starts the first page's first week, Sunday 14 June ends the week before it.
        assertEquals(1, HabitHeatMap.pageCount(habit(since = today), emptyMap(), uk))
        assertEquals(1, HabitHeatMap.pageCount(habit(since = LocalDate.of(2026, 6, 15)), emptyMap(), uk))
        assertEquals(2, HabitHeatMap.pageCount(habit(since = LocalDate.of(2026, 6, 14)), emptyMap(), uk))
        assertEquals(2, HabitHeatMap.pageCount(habit(since = LocalDate.of(2025, 12, 15)), emptyMap(), uk))
        assertEquals(3, HabitHeatMap.pageCount(habit(since = LocalDate.of(2025, 12, 14)), emptyMap(), uk))
        // An earlier stored day moves the start back, and the pages with it.
        assertEquals(2, HabitHeatMap.pageCount(habit(since = today), mapOf(LocalDate.of(2026, 6, 1) to 1), uk))
    }

    @Test
    fun monthLabelsSitOverTheWeekOfEachFirstDay() {
        val map = HabitHeatMap.page(habit(), emptyMap(), uk, back = 0)
        // 1 July 2026 is a Wednesday, in the week of Monday 29 June: the third column.
        assertEquals(
            listOf(2 to YearMonth.of(2026, 7), 6 to YearMonth.of(2026, 8), 11 to YearMonth.of(2026, 9)),
            map.months.take(3),
        )
        assertEquals(YearMonth.of(2026, 12), map.months.last().second)
        assertEquals(6, map.months.size)
    }

    @Test
    fun aYearRunsFromTheWeekOfTheFirstOfJanuaryToTheWeekOfTheThirtyFirstOfDecember() {
        val read = habit(since = LocalDate.of(2026, 1, 3))
        val map = HabitHeatMap.year(read, mapOf(LocalDate.of(2026, 1, 3) to 1), uk, 2026)
        // Thursday 1 January 2026 is in the week of Monday 29 December 2025; Thursday 31 December in that of Monday 28.
        assertEquals(LocalDate.of(2025, 12, 29), map.weeks.first().first().date)
        assertEquals(LocalDate.of(2027, 1, 3), map.weeks.last().last().date)
        assertEquals(53, map.weeks.size)
        assertEquals(LocalDate.of(2026, 1, 1), map.first)
        assertEquals(today, map.last)
        // The other years' days and the days before the start are nothing; then done, missed, today, and the future.
        assertEquals(BLANK, map.day(LocalDate.of(2025, 12, 31)).shade)
        assertEquals(BLANK, map.day(LocalDate.of(2026, 1, 2)).shade)
        assertEquals(BLACK, map.day(LocalDate.of(2026, 1, 3)).shade)
        assertEquals(EMPTY, map.day(LocalDate.of(2026, 1, 4)).shade)
        assertTrue(map.day(today).isToday)
        assertEquals(BLANK, map.day(dec(31)).shade)
        assertEquals(0 to YearMonth.of(2026, 1), map.months.first())
        assertEquals(12, map.months.size)
    }
}
