package com.elvisgastelum.einklauncher.domain.tasks

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.BACKLOG
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.DONE
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_PROGRESS
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_REVIEW
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.TO_DO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.Instant

/** The five states of a Development project's task, and how Done lines up with the task's done time. */
class DevelopmentStateRulesTest {
    private val now: Instant = Instant.parse("2026-12-12T10:00:00Z")
    private val earlier: Instant = Instant.parse("2026-12-01T09:00:00Z")

    private fun task(
        id: Long,
        state: DevelopmentState? = null,
        doneAt: Instant? = null,
        priority: TaskPriority = TaskPriority.MEDIUM,
        order: Long = id,
    ) = Task(id = id, text = "task $id", priority = priority, order = order, doneAt = doneAt, projectId = 5L, state = state)

    @Test
    fun aTapMovesOneStateForwardAndDoneStaysDone() {
        assertEquals(TO_DO, BACKLOG.next())
        assertEquals(IN_PROGRESS, TO_DO.next())
        assertEquals(IN_REVIEW, IN_PROGRESS.next())
        assertEquals(DONE, IN_REVIEW.next())
        assertEquals(DONE, DONE.next())
    }

    @Test
    fun storageIdsAreStableAndUnknownOnesReadAsNoState() {
        assertEquals(
            listOf("backlog", "to_do", "in_progress", "in_review", "done"),
            DevelopmentState.entries.map { it.storageId },
        )
        DevelopmentState.entries.forEach { assertEquals(it, DevelopmentState.fromStorageId(it.storageId)) }
        assertNull(DevelopmentState.fromStorageId("blocked"))
        assertNull(DevelopmentState.fromStorageId(null))
    }

    @Test
    fun theListHasNoBacklogSection() {
        assertEquals(listOf(IN_PROGRESS, IN_REVIEW, TO_DO, DONE), DevelopmentStateRules.LIST_SECTIONS)
    }

    @Test
    fun aTaskIsDoneWhenItHasADoneTimeAndOtherwiseItsStoredStateOrToDo() {
        assertEquals(TO_DO, DevelopmentStateRules.stateOf(task(1)))
        DevelopmentState.entries.filter { it != DONE }.forEach {
            assertEquals(it, DevelopmentStateRules.stateOf(task(1, state = it)))
        }
        // Done is the done time: a task ticked while the project was a Simple list reads as Done, whatever it stores.
        assertEquals(DONE, DevelopmentStateRules.stateOf(task(1, state = IN_PROGRESS, doneAt = earlier)))
        assertEquals(DONE, DevelopmentStateRules.stateOf(task(1, doneAt = earlier)))
        // A stored Done that was reopened elsewhere (Restore, or unticked as a Simple list) reads as To do.
        assertEquals(TO_DO, DevelopmentStateRules.stateOf(task(1, state = DONE)))
    }

    @Test
    fun eachSectionHoldsItsStateInPriorityOrder() {
        val tasks = listOf(
            task(1, IN_PROGRESS, priority = TaskPriority.LOW, order = 1),
            task(2, IN_PROGRESS, priority = TaskPriority.HIGH, order = 9),
            task(3, IN_PROGRESS, priority = TaskPriority.MEDIUM, order = 3),
            task(4, IN_PROGRESS, priority = TaskPriority.MEDIUM, order = 2),
            task(5, TO_DO),
            task(6),
            task(7, BACKLOG),
            task(8, IN_REVIEW),
            task(9, IN_REVIEW, doneAt = earlier, priority = TaskPriority.HIGH),
            task(10, DONE, doneAt = now),
        )
        assertEquals(listOf(2L, 4L, 3L, 1L), DevelopmentStateRules.section(tasks, IN_PROGRESS).map { it.id })
        assertEquals(listOf(8L), DevelopmentStateRules.section(tasks, IN_REVIEW).map { it.id })
        assertEquals(listOf(5L, 6L), DevelopmentStateRules.section(tasks, TO_DO).map { it.id })
        assertEquals(listOf(9L, 10L), DevelopmentStateRules.section(tasks, DONE).map { it.id })
        assertEquals(listOf(7L), DevelopmentStateRules.section(tasks, BACKLOG).map { it.id })
    }

    @Test
    fun movingToDoneStampsTheDoneTimeAndKeepsOneItHas() {
        val tasks = listOf(task(1, IN_REVIEW), task(2, BACKLOG))
        val moved = DevelopmentStateRules.setState(tasks, 1, DONE, now)
        assertEquals(task(1, DONE, doneAt = now), moved[0])
        assertSame(tasks[1], moved[1])
        val again = DevelopmentStateRules.setState(listOf(task(1, IN_REVIEW, doneAt = earlier)), 1, DONE, now)
        assertEquals(earlier, again.single().doneAt)
    }

    @Test
    fun movingOutOfDoneClearsTheDoneTimeAndChangesNothingElse() {
        val done = Task(
            id = 1, text = "Ship", priority = TaskPriority.HIGH, dueDate = java.time.LocalDate.of(2026, 12, 20),
            order = 4, doneAt = earlier, projectId = 5L, state = DONE,
        )
        val moved = DevelopmentStateRules.setState(listOf(done), 1, IN_PROGRESS, now).single()
        assertEquals(done.copy(state = IN_PROGRESS, doneAt = null), moved)
    }

    @Test
    fun anUnknownIdChangesNothing() {
        val tasks = listOf(task(1, TO_DO))
        assertEquals(tasks, DevelopmentStateRules.setState(tasks, 9, DONE, now))
        assertNull(DevelopmentStateRules.change(tasks, 9, DONE, now = now))
    }

    @Test
    fun aChangeRemembersWhatTheTaskHeldAndNoChangeIsMadeToTheStateItAlreadyShows() {
        val tasks = listOf(task(1), task(2, DONE, doneAt = earlier), task(3, IN_REVIEW))
        assertEquals(
            StateChange(1, null, null, IN_PROGRESS),
            DevelopmentStateRules.change(tasks, 1, IN_PROGRESS, now = now),
        )
        assertEquals(StateChange(2, DONE, earlier, TO_DO), DevelopmentStateRules.change(tasks, 2, TO_DO, now = now))
        assertNull(DevelopmentStateRules.change(tasks, 1, TO_DO, now = now))
        assertNull(DevelopmentStateRules.change(tasks, 3, IN_REVIEW, now = now))
    }

    @Test
    fun undoPutsBackExactlyWhatTheTaskHeld() {
        val before = listOf(task(1, DONE, doneAt = earlier), task(2))
        val change = DevelopmentStateRules.change(before, 1, TO_DO, now = now)!!
        val after = DevelopmentStateRules.setState(before, 1, TO_DO, now)
        assertEquals(before, DevelopmentStateRules.undo(after, change))

        val fromNone = DevelopmentStateRules.change(before, 2, DONE, now = now)!!
        val done = DevelopmentStateRules.setState(before, 2, DONE, now)
        assertEquals(before, DevelopmentStateRules.undo(done, fromNone))
    }

    @Test
    fun undoChangesNothingOnceTheTaskShowsAnotherStateOrIsGone() {
        val before = listOf(task(1, TO_DO))
        val change = DevelopmentStateRules.change(before, 1, IN_PROGRESS, now = now)!!
        val movedAgain = DevelopmentStateRules.setState(before, 1, IN_REVIEW, now)
        assertEquals(movedAgain, DevelopmentStateRules.undo(movedAgain, change))
        assertEquals(emptyList<Task>(), DevelopmentStateRules.undo(emptyList(), change))
    }

    @Test
    fun addTakesAStateOnlyWhenGiven() {
        val plain = TaskRules.add(emptyList(), 1, "Plain", projectId = 5L).single()
        assertNull(plain.state)
        val backlog = TaskRules.add(emptyList(), 1, "Idea", projectId = 5L, state = BACKLOG).single()
        assertEquals(BACKLOG, backlog.state)
        assertEquals(plain.copy(text = "Idea", state = BACKLOG), backlog)
    }
}
