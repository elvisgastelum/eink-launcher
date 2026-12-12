package com.elvisgastelum.einklauncher.domain.tasks

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.BACKLOG
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.DONE
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_PROGRESS
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_REVIEW
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.TO_DO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** A Development task's minutes (MVP-129): start, pause, one at a time, the stops, −5, +5 and Set…, and Undo. */
class TimerRulesTest {
    private val start: Instant = Instant.parse("2026-12-12T10:00:00Z")

    private fun at(minutes: Long, seconds: Long = 0): Instant = start.plusSeconds(minutes * 60 + seconds)

    private fun task(
        id: Long,
        state: DevelopmentState? = TO_DO,
        spentMinutes: Int = 0,
        startedAt: Instant? = null,
        doneAt: Instant? = null,
        priority: TaskPriority = TaskPriority.MEDIUM,
    ) = Task(
        id = id,
        text = "task $id",
        priority = priority,
        order = id,
        doneAt = doneAt,
        projectId = 5L,
        state = state,
        spentMinutes = spentMinutes,
        startedAt = startedAt,
    )

    private fun List<Task>.task(id: Long): Task = single { it.id == id }

    @Test
    fun startPutsTheTaskInProgressAndCountsWholeMinutesFromNow() {
        val tasks = listOf(task(1, TO_DO), task(2, BACKLOG))

        val started = TimerRules.start(tasks, 1, start)

        assertEquals(task(1, IN_PROGRESS, startedAt = start), started.task(1))
        assertEquals(tasks.task(2), started.task(2))
        assertEquals(0, TimerRules.minutes(started.task(1), at(0, 59)))
        assertEquals(1, TimerRules.minutes(started.task(1), at(1)))
        assertEquals(72, TimerRules.minutes(started.task(1), at(72, 30)))
        assertEquals(1L, TimerRules.running(started)?.id)
    }

    @Test
    fun startingAnotherTaskPausesTheRunningOneWithItsWholeMinutes() {
        val running = TimerRules.start(listOf(task(1), task(2, IN_PROGRESS, spentMinutes = 3)), 1, start)

        val switched = TimerRules.start(running, 2, at(25, 40))

        assertEquals(task(1, IN_PROGRESS, spentMinutes = 25), switched.task(1))
        assertEquals(task(2, IN_PROGRESS, spentMinutes = 3, startedAt = at(25, 40)), switched.task(2))
        assertEquals(listOf(2L), switched.filter(TimerRules::isRunning).map { it.id })
        assertEquals(25, TimerRules.minutes(switched.task(1), at(90)))
        assertEquals(4, TimerRules.minutes(switched.task(2), at(26, 40)))
    }

    @Test
    fun startOnTheRunningTaskChangesNothingAndStartOnADoneTaskReopensIt() {
        val running = TimerRules.start(listOf(task(1)), 1, start)
        assertEquals(running, TimerRules.start(running, 1, at(9)))

        val done = listOf(task(2, DONE, spentMinutes = 7, doneAt = at(-60)))
        assertEquals(listOf(task(2, IN_PROGRESS, spentMinutes = 7, startedAt = start)), TimerRules.start(done, 2, start))
        assertEquals(done, TimerRules.start(done, 9, start))
    }

    @Test
    fun pauseKeepsTheWholeMinutesAndAStartAgainCountsOnFromThem() {
        val paused = TimerRules.pause(TimerRules.start(listOf(task(1)), 1, start), 1, at(12, 59))
        assertEquals(task(1, IN_PROGRESS, spentMinutes = 12), paused.single())
        assertEquals(12, TimerRules.minutes(paused.single(), at(500)))
        assertNull(TimerRules.running(paused))

        val again = TimerRules.pause(TimerRules.start(paused, 1, at(20)), 1, at(23, 30))
        assertEquals(15, again.single().spentMinutes)
        assertEquals(again, TimerRules.pause(again, 1, at(30)))
    }

    @Test
    fun movingToInReviewOrDoneStopsTheMinutesAndOtherStatesKeepThemRunning() {
        val running = TimerRules.start(listOf(task(1, spentMinutes = 2), task(2)), 1, start)

        listOf(IN_REVIEW, DONE).forEach { state ->
            val moved = DevelopmentStateRules.setState(running, 1, state, at(10, 30))
            assertEquals(12, moved.task(1).spentMinutes)
            assertNull(moved.task(1).startedAt)
            assertEquals(12, TimerRules.minutes(moved.task(1), at(60)))
            assertEquals(running.task(2), moved.task(2))
        }
        listOf(BACKLOG, TO_DO).forEach { state ->
            val moved = DevelopmentStateRules.setState(running, 1, state, at(10, 30))
            assertEquals(start, moved.task(1).startedAt)
            assertEquals(12, TimerRules.minutes(moved.task(1), at(10, 30)))
        }
    }

    @Test
    fun markingTheRunningTaskDoneAnyOtherWayStopsItsMinutes() {
        val running = TimerRules.start(listOf(task(1)), 1, start)

        val done = TaskRules.setDone(running, 1, true, at(7, 10))

        assertEquals(7, done.single().spentMinutes)
        assertNull(done.single().startedAt)
        assertEquals(at(7, 10), done.single().doneAt)
    }

    @Test
    fun minusFiveAndPlusFiveChangeTheTotalAndNeverGoBelowZero() {
        val stopped = listOf(task(1, spentMinutes = 3))
        assertEquals(0, TimerRules.addMinutes(stopped, 1, -TimerRules.STEP_MINUTES, start).single().spentMinutes)
        assertEquals(8, TimerRules.addMinutes(stopped, 1, TimerRules.STEP_MINUTES, start).single().spentMinutes)
        val none = listOf(task(1))
        assertEquals(none, TimerRules.addMinutes(none, 1, -TimerRules.STEP_MINUTES, start))
        val most = listOf(task(1, spentMinutes = TimerRules.MAX_MINUTES - 2))
        assertEquals(TimerRules.MAX_MINUTES, TimerRules.addMinutes(most, 1, 5, start).single().spentMinutes)
        assertEquals(stopped, TimerRules.addMinutes(stopped, 9, 5, start))
    }

    @Test
    fun aChangeWhileRunningChangesTheTotalAndKeepsCountingWithoutLosingThePartMinute() {
        val running = TimerRules.start(listOf(task(1)), 1, start)

        // 4 minutes counted: −5 takes the total to 0, and the 20 seconds past the 4th minute still count.
        val lower = TimerRules.addMinutes(running, 1, -5, at(4, 20)).single()
        assertEquals(0, TimerRules.minutes(lower, at(4, 20)))
        assertTrue(TimerRules.isRunning(lower))
        assertEquals(1, TimerRules.minutes(lower, at(5)))

        val higher = TimerRules.addMinutes(running, 1, 5, at(4, 20)).single()
        assertEquals(9, TimerRules.minutes(higher, at(4, 20)))
        assertEquals(10, TimerRules.minutes(higher, at(5)))
    }

    @Test
    fun setTakesWholeMinutesAndNeverGoesBelowZero() {
        val stopped = listOf(task(1, spentMinutes = 40))
        assertEquals(90, TimerRules.setMinutes(stopped, 1, 90, start).single().spentMinutes)
        assertEquals(0, TimerRules.setMinutes(stopped, 1, -1, start).single().spentMinutes)
        assertEquals(
            TimerRules.MAX_MINUTES,
            TimerRules.setMinutes(stopped, 1, TimerRules.MAX_MINUTES + 1, start).single().spentMinutes,
        )

        val running = TimerRules.setMinutes(TimerRules.start(stopped, 1, start), 1, 30, at(7, 10)).single()
        assertEquals(30, TimerRules.minutes(running, at(7, 10)))
        assertEquals(31, TimerRules.minutes(running, at(8)))
        assertTrue(TimerRules.isRunning(running))
    }

    @Test
    fun theMinutesCountAcrossMidnight() {
        val lateStart = Instant.parse("2026-12-12T23:50:00Z")
        val running = TimerRules.start(listOf(task(1)), 1, lateStart).single()

        assertEquals(20, TimerRules.minutes(running, Instant.parse("2026-12-13T00:10:30Z")))
        assertEquals(1450, TimerRules.minutes(running, Instant.parse("2026-12-14T00:00:00Z")))
    }

    @Test
    fun aClockSetBackCountsNothingAndADoneTaskNeverCounts() {
        val running = task(1, IN_PROGRESS, spentMinutes = 6, startedAt = at(10))
        assertEquals(6, TimerRules.minutes(running, at(5)))
        assertEquals(at(5), TimerRules.fold(running, at(5)).startedAt)

        val doneWithAStart = task(2, DONE, spentMinutes = 4, startedAt = start, doneAt = at(3))
        assertFalse(TimerRules.isRunning(doneWithAStart))
        assertEquals(4, TimerRules.minutes(doneWithAStart, at(100)))
        assertNull(TimerRules.running(listOf(doneWithAStart)))
    }

    @Test
    fun theRunningTaskLeadsItsSection() {
        val tasks = listOf(
            task(1, IN_PROGRESS, priority = TaskPriority.HIGH),
            task(2, IN_PROGRESS, priority = TaskPriority.LOW),
            task(3, IN_PROGRESS),
        )

        val started = TimerRules.start(tasks, 2, start)

        assertEquals(listOf(2L, 1L, 3L), DevelopmentStateRules.section(started, IN_PROGRESS).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), DevelopmentStateRules.section(tasks, IN_PROGRESS).map { it.id })
    }

    @Test
    fun undoOfAMoveThatStoppedTheMinutesRunsThemAgainAsIfTheyNeverStopped() {
        val running = TimerRules.start(listOf(task(1, spentMinutes = 4), task(2)), 1, start)
        val change = DevelopmentStateRules.change(running, 1, DONE, now = at(10, 30))!!
        val done = DevelopmentStateRules.setState(running, 1, DONE, at(10, 30))

        val undone = DevelopmentStateRules.undo(done, change)

        assertEquals(at(10), change.resumeFrom)
        assertEquals(IN_PROGRESS, undone.task(1).state)
        assertNull(undone.task(1).doneAt)
        assertTrue(TimerRules.isRunning(undone.task(1)))
        assertEquals(
            TimerRules.minutes(running.task(1), at(20, 30)),
            TimerRules.minutes(undone.task(1), at(20, 30)),
        )

        // A change made to its minutes since the move is kept.
        val raised = TimerRules.addMinutes(done, 1, 5, at(11))
        assertEquals(29, TimerRules.minutes(DevelopmentStateRules.undo(raised, change).task(1), at(20, 30)))
    }

    @Test
    fun undoKeepsTheMinutesStoppedWhenAnotherTaskRunsNow() {
        val running = TimerRules.start(listOf(task(1), task(2)), 1, start)
        val change = DevelopmentStateRules.change(running, 1, IN_REVIEW, now = at(10))!!
        val other = TimerRules.start(DevelopmentStateRules.setState(running, 1, IN_REVIEW, at(10)), 2, at(11))

        val undone = DevelopmentStateRules.undo(other, change)

        assertEquals(IN_PROGRESS, undone.task(1).state)
        assertEquals(10, undone.task(1).spentMinutes)
        assertNull(undone.task(1).startedAt)
        assertEquals(listOf(2L), undone.filter(TimerRules::isRunning).map { it.id })
    }

    @Test
    fun aMoveThatStopsNoMinutesRemembersNoTimer() {
        val running = TimerRules.start(listOf(task(1), task(2, IN_PROGRESS, spentMinutes = 9)), 1, start)

        assertNull(DevelopmentStateRules.change(running, 1, TO_DO, now = at(5))!!.resumeFrom)
        assertNull(DevelopmentStateRules.change(running, 2, DONE, now = at(5))!!.resumeFrom)
        val stopped = DevelopmentStateRules.setState(running, 2, DONE, at(5))
        assertEquals(running.task(2).copy(state = DONE, doneAt = at(5)), stopped.task(2))
    }
}
