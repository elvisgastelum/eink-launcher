package com.elvisgastelum.einklauncher.ui.tasks.habits

import com.elvisgastelum.einklauncher.domain.habits.DoneDays
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.habits.HeatMap
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The pure words of a habit's page and its month page; "today" is Saturday 2026-12-12. */
class HabitPageLabelsTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val uk = Locale.UK
    private val calendar = TaskCalendar(today = today, weekFields = WeekFields.of(uk))

    private fun habit(
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        since: LocalDate = LocalDate.of(2026, 6, 3),
    ) = Habit(
        id = 1,
        projectId = 1,
        name = "Habit",
        kind = kind,
        target = target,
        schedule = schedule,
        group = null,
        order = 1,
        since = since,
    )

    @Test
    fun daysAndWeeksAreSingularForOne() {
        assertEquals("1 day", daysLabel(1))
        assertEquals("0 days", daysLabel(0))
        assertEquals("12 days", daysLabel(12))
        assertEquals("1 week", weeksLabel(1))
        assertEquals("0 weeks", weeksLabel(0))
        assertEquals("3 weeks", weeksLabel(3))
    }

    @Test
    fun anAverageHasOneDecimalAtMostAndRoundsHalfUp() {
        assertEquals("6.5 a day", averageLabel(6.45, uk))
        assertEquals("6.4 a day", averageLabel(6.36, uk))
        assertEquals("0 a day", averageLabel(0.0, uk))
        assertEquals("8 a day", averageLabel(8.0, uk))
    }

    @Test
    fun aShortDateHasTheYearOnlyWhenItIsNotThisYear() {
        assertEquals("3 Jun", shortDate(LocalDate.of(2026, 6, 3), today, uk))
        assertEquals("3 Jun 2025", shortDate(LocalDate.of(2025, 6, 3), today, uk))
    }

    @Test
    fun aYesOrNoHabitsPageLineIsHowOftenAndSince() {
        assertEquals("Every day · since 3 Jun", habitPageLine(habit(), emptyMap(), calendar, uk))
        val days = HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY))
        assertEquals("Mon, Sat · since 3 Jun", habitPageLine(habit(schedule = days), emptyMap(), calendar, uk))
    }

    @Test
    fun aCountHabitsPageLineStartsWithItsTarget() {
        val count = habit(kind = HabitKind.COUNT, target = 8)
        assertEquals("8 a day · Every day · since 3 Jun", habitPageLine(count, emptyMap(), calendar, uk))
    }

    @Test
    fun theLineSaysSinceTheEarliestStoredDayWhenItIsBeforeTheHabit() {
        val days = mapOf(LocalDate.of(2025, 11, 20) to 1)
        assertEquals("Every day · since 20 Nov 2025", habitPageLine(habit(), days, calendar, uk))
    }

    @Test
    fun aMissedLabelListsTheDaysOrSaysNone() {
        assertEquals("None", missedLabel(emptyList(), uk))
        assertEquals("Mon 7", missedLabel(listOf(LocalDate.of(2026, 12, 7)), uk))
        assertEquals("Mon 7, Wed 9", missedLabel(listOf(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 9)), uk))
    }

    @Test
    fun theWeekdayDoneMostOftenIsAPlural() {
        assertEquals("Sundays", mostOftenLabel(DayOfWeek.SUNDAY, uk))
        assertEquals("Mondays", mostOftenLabel(DayOfWeek.MONDAY, uk))
    }

    @Test
    fun theMonthHeadingIsTheMonthInCapitals() {
        assertEquals("DECEMBER", monthHeading(YearMonth.of(2026, 12), uk))
        assertEquals("MARCH", monthHeading(YearMonth.of(2026, 3), uk))
    }

    @Test
    fun theDoneDaysReadAsARatioAndAsDaysOutOfDays() {
        assertEquals("10/11", monthRatio(DoneDays(done = 10, due = 11)))
        assertEquals("10 of 11 days", doneOfDays(DoneDays(done = 10, due = 11)))
        assertEquals("1 of 1 day", doneOfDays(DoneDays(done = 1, due = 1)))
    }

    @Test
    fun aHeatMapDescriptionSaysItsSpanAndTheDaysDone() {
        val map = HeatMap(first = LocalDate.of(2026, 6, 15), last = today, weeks = emptyList(), months = emptyList())
        assertEquals("15 Jun 2026 to 12 Dec 2026: 148 days done", heatMapDescription(map, 148, uk))
        assertEquals("15 Jun 2026 to 12 Dec 2026: 1 day done", heatMapDescription(map, 1, uk))
        assertEquals("15 Jun 2026 to 12 Dec 2026: 0 days done", heatMapDescription(map, 0, uk))
    }
}
