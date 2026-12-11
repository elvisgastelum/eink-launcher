package com.elvisgastelum.einklauncher.ui.tasks

import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.WeekFields
import java.util.Locale

class TaskLabelsTest {
    private val us = TaskCalendar(LocalDate.of(2026, 12, 10), WeekFields.of(Locale.US))
    private val uk = TaskCalendar(LocalDate.of(2026, 12, 10), WeekFields.of(Locale.UK))
    private val today = LocalDate.of(2026, 12, 10)

    private fun task(due: LocalDate?, priority: TaskPriority = TaskPriority.MEDIUM, text: String = "Task") =
        Task(id = 1, text = text, priority = priority, dueDate = due, order = 1)

    private fun due(date: LocalDate?, calendar: TaskCalendar = us) =
        dueLabel(task(date), calendar, Locale.US)

    @Test fun noDueDateHasNoLabel() = assertNull(due(null))

    @Test fun dueTodayIsToday() = assertEquals("Today", due(LocalDate.of(2026, 12, 10)))

    @Test fun overdueSaysOverdueWithDate() = assertEquals("Overdue · Dec 8", due(LocalDate.of(2026, 12, 8)))

    @Test fun overdueInAnotherYearShowsTheYear() =
        assertEquals("Overdue · Dec 28, 2025", due(LocalDate.of(2025, 12, 28)))

    @Test fun laterThisWeekUsesWeekdayForm() {
        assertEquals("Fri, Dec 11", due(LocalDate.of(2026, 12, 11)))
        assertEquals("Sat, Dec 12", due(LocalDate.of(2026, 12, 12)))
    }

    @Test fun afterTheWeekUsesPlainDate() {
        assertEquals("Dec 13", due(LocalDate.of(2026, 12, 13)))
        assertEquals("Dec 18", due(LocalDate.of(2026, 12, 18)))
    }

    @Test fun weekEndFollowsTheCalendar() = assertEquals("Sun, Dec 13", due(LocalDate.of(2026, 12, 13), uk))

    @Test fun nextYearShowsTheYear() = assertEquals("Jan 4, 2027", due(LocalDate.of(2027, 1, 4)))

    private fun done(instant: String, zone: java.time.ZoneId = ZoneOffset.UTC) =
        doneLabel(Instant.parse(instant), today, zone, Locale.US)

    @Test fun doneTodayInUtc() = assertEquals("Done today", done("2026-12-10T09:00:00Z"))

    @Test fun doneYesterdayInUtc() = assertEquals("Done yesterday", done("2026-12-09T23:00:00Z"))

    @Test fun doneDayFollowsTheZone() =
        assertEquals("Done today", done("2026-12-09T23:00:00Z", ZoneOffset.ofHours(2)))

    @Test fun doneEarlierThisYear() = assertEquals("Done Dec 1", done("2026-12-01T12:00:00Z"))

    @Test fun doneInAnotherYearShowsTheYear() = assertEquals("Done Dec 30, 2025", done("2025-12-30T12:00:00Z"))

    @Test fun doneInTheFutureIsToday() = assertEquals("Done today", done("2026-12-20T12:00:00Z"))

    @Test fun highTitlesGetABangPrefix() {
        assertEquals("! Renew passport", taskTitle(task(null, TaskPriority.HIGH, "Renew passport")))
        assertEquals("Renew passport", taskTitle(task(null, TaskPriority.MEDIUM, "Renew passport")))
        assertEquals("Renew passport", taskTitle(task(null, TaskPriority.LOW, "Renew passport")))
    }

    @Test fun tabsAreAllTodayThisWeek() {
        assertEquals(listOf(TaskFilter.ALL, TaskFilter.TODAY, TaskFilter.THIS_WEEK), TASK_TABS)
        assertEquals(listOf("All", "Today", "This week"), TASK_TABS.map { it.tabLabel() })
        assertEquals("This sprint", TaskFilter.THIS_SPRINT.tabLabel())
        assertEquals("This month", TaskFilter.THIS_MONTH.tabLabel())
    }
}
