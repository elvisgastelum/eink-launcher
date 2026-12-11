package com.elvisgastelum.einklauncher.ui.tasks

import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class TaskDatesTest {
    // Thursday.
    private val today = LocalDate.of(2026, 12, 10)

    @Test fun choicesAreInTheDesignOrder() = assertEquals(
        listOf("Today", "Tomorrow", "Next Monday", "Pick a date…", "No date"),
        DueDateChoice.entries.map { it.label },
    )

    @Test fun fixedChoicesGiveTheirDates() {
        assertEquals(today, DueDateChoice.TODAY.dateFrom(today))
        assertEquals(LocalDate.of(2026, 12, 11), DueDateChoice.TOMORROW.dateFrom(today))
        assertEquals(LocalDate.of(2026, 12, 14), DueDateChoice.NEXT_MONDAY.dateFrom(today))
        assertNull(DueDateChoice.NONE.dateFrom(today))
    }

    @Test fun pickADateHasNoFixedDate() {
        assertThrows(IllegalStateException::class.java) { DueDateChoice.PICK.dateFrom(today) }
    }

    @Test fun nextMondayOnAMondayIsAWeekAhead() =
        assertEquals(LocalDate.of(2026, 12, 21), nextMonday(LocalDate.of(2026, 12, 14)))

    @Test fun nextMondayOnASundayIsTomorrow() =
        assertEquals(LocalDate.of(2026, 12, 14), nextMonday(LocalDate.of(2026, 12, 13)))

    @Test fun currentChoiceFollowsTheDueDate() {
        assertEquals(DueDateChoice.NONE, currentDueDateChoice(null, today))
        assertEquals(DueDateChoice.TODAY, currentDueDateChoice(today, today))
        assertEquals(DueDateChoice.TOMORROW, currentDueDateChoice(LocalDate.of(2026, 12, 11), today))
        assertEquals(DueDateChoice.NEXT_MONDAY, currentDueDateChoice(LocalDate.of(2026, 12, 14), today))
        assertEquals(DueDateChoice.PICK, currentDueDateChoice(LocalDate.of(2026, 12, 12), today))
        assertEquals(DueDateChoice.PICK, currentDueDateChoice(LocalDate.of(2026, 12, 8), today))
    }

    @Test fun onASundayTomorrowWinsOverNextMonday() {
        val sunday = LocalDate.of(2026, 12, 13)
        assertEquals(DueDateChoice.TOMORROW, currentDueDateChoice(LocalDate.of(2026, 12, 14), sunday))
    }

    @Test fun monthCellsStartOnTheFirstDayOfTheWeek() {
        // December 2026 starts on a Tuesday.
        val monday = monthCells(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertEquals(listOf(null), monday.take(1))
        assertEquals(LocalDate.of(2026, 12, 1), monday[1])
        assertEquals(LocalDate.of(2026, 12, 31), monday[31])
        assertEquals(35, monday.size)
        assertEquals(31, monday.count { it != null })

        val sunday = monthCells(YearMonth.of(2026, 12), DayOfWeek.SUNDAY)
        assertEquals(listOf(null, null), sunday.take(2))
        assertEquals(LocalDate.of(2026, 12, 1), sunday[2])
        assertEquals(35, sunday.size)
    }

    @Test fun monthCellsFillWholeWeeks() {
        // February 2027 starts on a Monday and has 28 days: exactly four weeks.
        assertEquals(28, monthCells(YearMonth.of(2027, 2), DayOfWeek.MONDAY).size)
        // August 2026 starts on a Saturday: six weeks with a Monday start.
        val august = monthCells(YearMonth.of(2026, 8), DayOfWeek.MONDAY)
        assertEquals(42, august.size)
        assertEquals(LocalDate.of(2026, 8, 1), august[5])
        assertNull(august.last())
    }

    @Test fun weekdayLettersFollowTheFirstDay() {
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), weekdayLetters(DayOfWeek.MONDAY, Locale.US))
        assertEquals(listOf("S", "M", "T", "W", "T", "F", "S"), weekdayLetters(DayOfWeek.SUNDAY, Locale.US))
    }

    @Test fun monthTitleNamesMonthAndYear() =
        assertEquals("December 2026", monthTitle(YearMonth.of(2026, 12), Locale.US))

    @Test fun setLabelNamesTheDate() {
        assertEquals("Set Sat, Dec 12", setDateLabel(LocalDate.of(2026, 12, 12), today, Locale.US))
        assertEquals("Set Tue, Jan 5, 2027", setDateLabel(LocalDate.of(2027, 1, 5), today, Locale.US))
    }

    @Test fun dayDescriptionIsTheFullDate() =
        assertEquals("Saturday, December 12, 2026", dayDescription(LocalDate.of(2026, 12, 12), Locale.US))

    @Test fun priorityChoicesMarkHighAndKeepTheOrder() = assertEquals(
        listOf("! High", "Medium", "Low"),
        TaskPriority.entries.map { it.choiceLabel() },
    )
}
