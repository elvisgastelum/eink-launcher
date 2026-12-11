package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskCalendarTest {
    private val today = LocalDate.of(2026, 12, 10)
    private val uk = TaskCalendar(today, WeekFields.of(Locale.UK))
    private val us = TaskCalendar(today, WeekFields.of(Locale.US))
    private var nextId = 1L

    private fun task(
        due: LocalDate? = null,
        priority: TaskPriority = TaskPriority.MEDIUM,
        order: Long = nextId,
        done: Boolean = false,
    ): Task = Task(
        id = nextId++,
        text = "t",
        priority = priority,
        dueDate = due,
        order = order,
        doneAt = if (done) Instant.parse("2026-12-09T10:00:00Z") else null,
    )

    @Test
    fun todayMatchesDueTodayAndOverdue() {
        assertTrue(uk.matches(task(due = today), TaskFilter.TODAY))
        assertTrue(uk.matches(task(due = today.minusDays(3)), TaskFilter.TODAY))
    }

    @Test
    fun todayExcludesTomorrowUndatedAndDone() {
        assertFalse(uk.matches(task(due = today.plusDays(1)), TaskFilter.TODAY))
        assertFalse(uk.matches(task(), TaskFilter.TODAY))
        assertFalse(uk.matches(task(due = today, done = true), TaskFilter.TODAY))
    }

    @Test
    fun thisWeekEndsSundayWithMondayFirst() {
        assertEquals(LocalDate.of(2026, 12, 13), uk.endOfWeek)
        assertTrue(uk.matches(task(due = LocalDate.of(2026, 12, 13)), TaskFilter.THIS_WEEK))
        assertFalse(uk.matches(task(due = LocalDate.of(2026, 12, 14)), TaskFilter.THIS_WEEK))
    }

    @Test
    fun thisWeekEndsSaturdayWithSundayFirst() {
        assertEquals(LocalDate.of(2026, 12, 12), us.endOfWeek)
        assertTrue(us.matches(task(due = LocalDate.of(2026, 12, 12)), TaskFilter.THIS_WEEK))
        assertFalse(us.matches(task(due = LocalDate.of(2026, 12, 13)), TaskFilter.THIS_WEEK))
    }

    @Test
    fun endOfWeekIsTodayOnTheLastDayOfTheWeek() {
        val sunday = LocalDate.of(2026, 12, 13)
        assertEquals(sunday, TaskCalendar(sunday, WeekFields.of(Locale.UK)).endOfWeek)
    }

    @Test
    fun thisSprintCoversFourteenDaysIncludingToday() {
        assertTrue(uk.matches(task(due = LocalDate.of(2026, 12, 23)), TaskFilter.THIS_SPRINT))
        assertFalse(uk.matches(task(due = LocalDate.of(2026, 12, 24)), TaskFilter.THIS_SPRINT))
    }

    @Test
    fun thisMonthEndsOnTheLastDayOfTheMonth() {
        assertTrue(uk.matches(task(due = LocalDate.of(2026, 12, 31)), TaskFilter.THIS_MONTH))
        assertFalse(uk.matches(task(due = LocalDate.of(2027, 1, 1)), TaskFilter.THIS_MONTH))
    }

    @Test
    fun allIncludesUndatedAndDatedOpenTasksButNotDone() {
        assertTrue(uk.matches(task(), TaskFilter.ALL))
        assertTrue(uk.matches(task(due = LocalDate.of(2030, 1, 1)), TaskFilter.ALL))
        assertFalse(uk.matches(task(done = true), TaskFilter.ALL))
        assertNull(uk.lastDueDate(TaskFilter.ALL))
    }

    @Test
    fun undatedTasksMatchOnlyAll() {
        val undated = task()
        TaskFilter.entries.forEach { filter ->
            assertEquals(filter == TaskFilter.ALL, uk.matches(undated, filter))
        }
    }

    @Test
    fun overdueOpenTaskMatchesEveryFilter() {
        val overdue = task(due = today.minusDays(5))
        TaskFilter.entries.forEach { assertTrue(uk.matches(overdue, it)) }
    }

    @Test
    fun doneTaskMatchesNoFilter() {
        val done = task(due = today.minusDays(1), done = true)
        TaskFilter.entries.forEach { assertFalse(uk.matches(done, it)) }
    }

    @Test
    fun isOverdueRules() {
        assertTrue(uk.isOverdue(task(due = today.minusDays(1))))
        assertFalse(uk.isOverdue(task(due = today)))
        assertFalse(uk.isOverdue(task(due = today.minusDays(4), done = true)))
        assertFalse(uk.isOverdue(task()))
    }

    private fun mixed(): List<Task> = listOf(
        task(),                                          // undated
        task(due = today.minusDays(2)),                  // overdue
        task(due = today),                               // today
        task(due = LocalDate.of(2026, 12, 13)),          // end of week (UK)
        task(due = LocalDate.of(2026, 12, 20)),          // sprint
        task(due = LocalDate.of(2026, 12, 31)),          // month
        task(due = LocalDate.of(2027, 2, 1)),            // later
        task(due = today, done = true),                  // done
    )

    @Test
    fun countsForMixedList() {
        val counts = uk.counts(mixed())
        assertEquals(TaskCounts(all = 7, today = 2, thisWeek = 3, thisSprint = 4, thisMonth = 5), counts)
    }

    @Test
    fun countsIndexByFilterMatchesCount() {
        val tasks = mixed()
        val counts = uk.counts(tasks)
        TaskFilter.entries.forEach { assertEquals(uk.count(tasks, it), counts[it]) }
    }

    @Test
    fun openTasksReturnsMatchesInSortedOpenOrder() {
        val low = task(due = today, priority = TaskPriority.LOW, order = 1)
        val high = task(due = today, priority = TaskPriority.HIGH, order = 5)
        val medium = task(due = today, priority = TaskPriority.MEDIUM, order = 3)
        val tomorrow = task(due = today.plusDays(1), priority = TaskPriority.HIGH, order = 2)
        val result = uk.openTasks(listOf(low, tomorrow, medium, high), TaskFilter.TODAY)
        assertEquals(listOf(high, medium, low), result)
    }

    @Test
    fun ofUsesTheZone() {
        val clock = Clock.fixed(Instant.parse("2026-12-10T23:30:00Z"), ZoneOffset.UTC)
        assertEquals(
            LocalDate.of(2026, 12, 11),
            TaskCalendar.of(clock, ZoneId.of("Europe/Berlin"), Locale.UK).today,
        )
        assertEquals(
            LocalDate.of(2026, 12, 10),
            TaskCalendar.of(clock, ZoneOffset.UTC, Locale.UK).today,
        )
    }

    @Test
    fun filterStorageIdRoundTrips() {
        TaskFilter.entries.forEach { assertEquals(it, TaskFilter.fromStorageId(it.storageId)) }
        assertNull(TaskFilter.fromStorageId("bogus"))
        assertNull(TaskFilter.fromStorageId(null))
    }
}
