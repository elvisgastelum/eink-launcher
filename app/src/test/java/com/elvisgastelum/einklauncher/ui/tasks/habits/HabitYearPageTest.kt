package com.elvisgastelum.einklauncher.ui.tasks.habits

import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The year page's summary line and how it pages the habits; "today" is Saturday 2026-12-12. */
class HabitYearPageTest {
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
    fun aYearSummaryIsTheDaysDoneOrTheAverageADay() {
        val yesNo = habit(since = LocalDate.of(2026, 1, 1))
        val days = mapOf(LocalDate.of(2026, 3, 1) to 1, LocalDate.of(2026, 3, 2) to 1, LocalDate.of(2025, 12, 31) to 1)
        // Only this year's days count.
        assertEquals("2 days", yearSummary(yesNo, days, calendar, uk))
        assertEquals("1 day", yearSummary(yesNo, mapOf(LocalDate.of(2026, 3, 1) to 1), calendar, uk))
        val count = habit(kind = HabitKind.COUNT, target = 8, since = LocalDate.of(2026, 12, 10))
        val counts = mapOf(LocalDate.of(2026, 12, 10) to 8, LocalDate.of(2026, 12, 11) to 4)
        assertEquals("6 a day", yearSummary(count, counts, calendar, uk))
        assertEquals("0 a day", yearSummary(count, emptyMap(), calendar, uk))
    }

    @Test
    fun theYearPagesSplitTheHabitsIntoRangesOfThePageSize() {
        assertEquals(listOf(0..1, 2..3, 4..4), yearPages(5, 2))
        assertEquals(listOf(0..2), yearPages(3, 5))
    }

    @Test
    fun aPageSizeUnderOneStillPutsOneHabitOnEachPage() {
        assertEquals(listOf(0..0, 1..1), yearPages(2, 0))
    }

    @Test
    fun noHabitsMakeOneEmptyPage() {
        val pages = yearPages(0, 3)
        assertEquals(1, pages.size)
        assertEquals(true, pages.single().isEmpty())
    }
}
