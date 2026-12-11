package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRulesTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC)
    private val now: Instant = clock.instant()

    private fun task(
        id: Long,
        priority: TaskPriority = TaskPriority.MEDIUM,
        order: Long = id,
        doneAt: Instant? = null,
        dueDate: LocalDate? = null,
    ) = Task(id, "task $id", priority, dueDate, order, doneAt)

    private fun ids(tasks: List<Task>) = tasks.map { it.id }

    @Test
    fun addCreatesOpenMediumTaskWithTrimmedText() {
        val result = TaskRules.add(emptyList(), 7, "  buy milk  ")
        val added = result.single()
        assertEquals(7L, added.id)
        assertEquals("buy milk", added.text)
        assertEquals(TaskPriority.MEDIUM, added.priority)
        assertFalse(added.isDone)
        assertNull(added.dueDate)
        assertEquals(1L, added.order)
    }

    @Test
    fun addKeepsDueDate() {
        val due = LocalDate.of(2026, 12, 20)
        assertEquals(due, TaskRules.add(emptyList(), 1, "x", due).single().dueDate)
    }

    @Test
    fun addOrdersAfterEveryExistingTaskIncludingDone() {
        val tasks = listOf(task(1, order = 3), task(2, order = 9, doneAt = now))
        assertEquals(10L, TaskRules.add(tasks, 3, "x").last().order)
        assertEquals(10L, TaskRules.nextOrder(tasks))
    }

    @Test
    fun addBlankTextLeavesListUnchanged() {
        val tasks = listOf(task(1))
        assertEquals(tasks, TaskRules.add(tasks, 2, "   "))
        assertEquals(tasks, TaskRules.add(tasks, 2, ""))
    }

    @Test
    fun sortedOpenPutsHighFirstRegardlessOfOrder() {
        val low = task(1, TaskPriority.LOW, order = 1)
        val medium = task(2, TaskPriority.MEDIUM, order = 2)
        val high = task(3, TaskPriority.HIGH, order = 3)
        assertEquals(listOf(high, medium, low), TaskRules.sortedOpen(listOf(low, medium, high)))
    }

    @Test
    fun sortedOpenKeepsManualOrderWithinPriorityAndDropsDone() {
        val a = task(1, order = 5)
        val b = task(2, order = 2)
        val done = task(3, order = 1, doneAt = now)
        assertEquals(listOf(b, a), TaskRules.sortedOpen(listOf(a, b, done)))
    }

    @Test
    fun sortedDoneListsNewestFirstAndDropsOpen() {
        val older = task(1, doneAt = now.minus(Duration.ofDays(1)))
        val newer = task(2, doneAt = now)
        val open = task(3)
        assertEquals(listOf(newer, older), TaskRules.sortedDone(listOf(older, open, newer)))
    }

    @Test
    fun setPriorityMovesTaskToEndOfNewGroup() {
        val tasks = listOf(
            task(1, TaskPriority.HIGH, order = 1),
            task(2, TaskPriority.MEDIUM, order = 2),
            task(3, TaskPriority.HIGH, order = 3),
        )
        val result = TaskRules.setPriority(tasks, 2, TaskPriority.HIGH)
        assertEquals(listOf(1L, 3L, 2L), ids(TaskRules.sortedOpen(result)))
        assertEquals(TaskPriority.HIGH, result.first { it.id == 2L }.priority)
    }

    @Test
    fun setSamePriorityLeavesListUnchanged() {
        val tasks = listOf(task(1), task(2))
        assertEquals(tasks, TaskRules.setPriority(tasks, 1, TaskPriority.MEDIUM))
    }

    @Test
    fun moveSwapsWithNeighbourInSameGroup() {
        val tasks = listOf(task(1), task(2), task(3))
        val down = TaskRules.move(tasks, 1, 1)
        assertEquals(listOf(2L, 1L, 3L), ids(TaskRules.sortedOpen(down)))
        val up = TaskRules.move(tasks, 3, -1)
        assertEquals(listOf(1L, 3L, 2L), ids(TaskRules.sortedOpen(up)))
    }

    @Test
    fun moveDoesNotCrossPriorityGroups() {
        val tasks = listOf(task(1, TaskPriority.HIGH), task(2, TaskPriority.MEDIUM))
        assertEquals(tasks, TaskRules.move(tasks, 1, 1))
        assertEquals(tasks, TaskRules.move(tasks, 2, -1))
        assertEquals(tasks, TaskRules.move(tasks, 1, -1))
        assertEquals(tasks, TaskRules.move(tasks, 2, 1))
    }

    @Test
    fun moveSkipsNeighboursHiddenByVisiblePredicate() {
        val calendar = TaskCalendar(LocalDate.of(2026, 12, 10), WeekFields.of(Locale.UK))
        val today = calendar.today
        val x = task(1, order = 1, dueDate = today)
        val z = task(2, order = 3)
        val y = task(3, order = 5, dueDate = today)
        val tasks = listOf(x, z, y)

        val moved = TaskRules.move(tasks, 3, -1) { calendar.matches(it, TaskFilter.TODAY) }
        assertEquals(listOf(3L, 1L), ids(calendar.openTasks(moved, TaskFilter.TODAY)))
        assertEquals(3L, moved.first { it.id == 2L }.order)

        val unfiltered = TaskRules.move(tasks, 3, -1)
        assertEquals(listOf(1L, 3L, 2L), ids(TaskRules.sortedOpen(unfiltered)))
    }

    @Test
    fun doneTaskAndUnknownIdDoNotMove() {
        val tasks = listOf(task(1, doneAt = now), task(2), task(3, doneAt = now))
        assertEquals(tasks, TaskRules.move(tasks, 1, 1))
        assertEquals(tasks, TaskRules.move(tasks, 99, 1))
    }

    @Test
    fun setDoneUsesInjectedClockInstant() {
        val result = TaskRules.setDone(listOf(task(1)), 1, true, clock.instant())
        assertEquals(clock.instant(), result.single().doneAt)
    }

    @Test
    fun setDoneOnDoneTaskKeepsFirstDoneAt() {
        val first = now.minus(Duration.ofHours(5))
        val result = TaskRules.setDone(listOf(task(1, doneAt = first)), 1, true, now)
        assertEquals(first, result.single().doneAt)
    }

    @Test
    fun restoringKeepsPriorityDueDateAndOrder() {
        val due = LocalDate.of(2026, 12, 15)
        val tasks = listOf(
            task(1, TaskPriority.HIGH, order = 1),
            task(2, TaskPriority.HIGH, order = 2, doneAt = now, dueDate = due),
            task(3, TaskPriority.HIGH, order = 3),
        )
        val restored = TaskRules.setDone(tasks, 2, false, now)
        val task = restored.first { it.id == 2L }
        assertNull(task.doneAt)
        assertEquals(TaskPriority.HIGH, task.priority)
        assertEquals(due, task.dueDate)
        assertEquals(2L, task.order)
        assertEquals(listOf(1L, 2L, 3L), ids(TaskRules.sortedOpen(restored)))
    }

    @Test
    fun setTextTrimsAndBlankLeavesUnchanged() {
        val tasks = listOf(task(1))
        assertEquals("new", TaskRules.setText(tasks, 1, "  new ").single().text)
        assertEquals(tasks, TaskRules.setText(tasks, 1, "  "))
    }

    @Test
    fun setDueDateSetsAndClears() {
        val due = LocalDate.of(2026, 12, 25)
        val set = TaskRules.setDueDate(listOf(task(1)), 1, due)
        assertEquals(due, set.single().dueDate)
        assertNull(TaskRules.setDueDate(set, 1, null).single().dueDate)
    }

    @Test
    fun deleteRemovesOnlyThatId() {
        val tasks = listOf(task(1), task(2), task(3))
        assertEquals(listOf(1L, 3L), ids(TaskRules.delete(tasks, 2)))
        assertEquals(tasks, TaskRules.delete(tasks, 99))
    }

    @Test
    fun clearDoneRemovesEveryDoneTask() {
        val tasks = listOf(task(1), task(2, doneAt = now), task(3, doneAt = now.minusSeconds(9)))
        assertEquals(listOf(1L), ids(TaskRules.clearDone(tasks)))
    }

    @Test
    fun autoClearDefaultsAreOffWithSevenDays() {
        val default = AutoClear()
        assertFalse(default.enabled)
        assertEquals(AutoClearDelay.SEVEN_DAYS, default.delay)
        assertEquals(AutoClearDelay.SEVEN_DAYS, AutoClearDelay.DEFAULT)
    }

    @Test
    fun autoClearDelaysAreOneTwoFiveSeven() {
        assertEquals(listOf(1, 2, 5, 7), AutoClearDelay.entries.map { it.days })
        AutoClearDelay.entries.forEach { assertEquals(it, AutoClearDelay.fromDays(it.days)) }
        assertNull(AutoClearDelay.fromDays(3))
        assertNull(AutoClearDelay.fromDays(null))
    }

    private val twoDays = AutoClear(enabled = true, delay = AutoClearDelay.TWO_DAYS)

    @Test
    fun shouldDeleteHonoursTheDelayBoundary() {
        val twoDaysMinusOneSecond = Duration.ofDays(2).minusSeconds(1)
        assertFalse(twoDays.shouldDelete(task(1, doneAt = now.minus(twoDaysMinusOneSecond)), now))
        assertTrue(twoDays.shouldDelete(task(1, doneAt = now.minus(Duration.ofDays(2))), now))
        assertTrue(twoDays.shouldDelete(task(1, doneAt = now.minus(Duration.ofDays(3))), now))
    }

    @Test
    fun shouldDeleteIsFalseWhenDisabledOrOpen() {
        val off = AutoClear(enabled = false, delay = AutoClearDelay.ONE_DAY)
        assertFalse(off.shouldDelete(task(1, doneAt = now.minus(Duration.ofDays(30))), now))
        assertFalse(twoDays.shouldDelete(task(1), now))
    }

    @Test
    fun autoClearRemovesOnlyExpiredDoneTasks() {
        val tasks = listOf(
            task(1),
            task(2, doneAt = now.minus(Duration.ofDays(5))),
            task(3, doneAt = now.minus(Duration.ofHours(1))),
        )
        assertEquals(listOf(1L, 3L), ids(TaskRules.autoClear(tasks, twoDays, now)))
        assertEquals(tasks, TaskRules.autoClear(tasks, AutoClear(), now))
    }

    @Test
    fun priorityStorageIdRoundTripsAndDefaultsToMedium() {
        TaskPriority.entries.forEach { assertEquals(it, TaskPriority.fromStorageId(it.storageId)) }
        assertEquals(TaskPriority.MEDIUM, TaskPriority.fromStorageId("urgent"))
        assertEquals(TaskPriority.MEDIUM, TaskPriority.fromStorageId(null))
    }
}
