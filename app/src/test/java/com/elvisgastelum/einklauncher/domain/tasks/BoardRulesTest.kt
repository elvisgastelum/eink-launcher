package com.elvisgastelum.einklauncher.domain.tasks

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.BACKLOG
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.DONE
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_PROGRESS
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_REVIEW
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.TO_DO
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority.HIGH
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority.LOW
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority.MEDIUM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import kotlin.random.Random

/** Moves on the computer's board (MVP-137): the state, the nearest place in the task's own priority group, and stale boards. */
class BoardRulesTest {
    private val now: Instant = Instant.parse("2026-12-12T10:00:00Z")
    private val earlier: Instant = Instant.parse("2026-12-12T09:22:00Z")

    private fun task(
        id: Long,
        state: DevelopmentState? = TO_DO,
        priority: TaskPriority = MEDIUM,
        order: Long = id,
        projectId: Long = 5L,
        startedAt: Instant? = null,
    ) = Task(
        id = id,
        text = "task $id",
        priority = priority,
        order = order,
        projectId = projectId,
        state = state,
        doneAt = earlier.takeIf { state == DONE },
        startedAt = startedAt,
    )

    private fun move(tasks: List<Task>, id: Long, from: DevelopmentState, to: DevelopmentState, before: Long? = null, after: Long? = null) =
        BoardRules.move(tasks, BoardMove(taskId = id, from = from, to = to, before = before, after = after), now)

    private fun column(tasks: List<Task>?, state: DevelopmentState, projectId: Long = 5L): List<Long> =
        DevelopmentStateRules.section(tasks!!.filter { it.projectId == projectId }, state).map { it.id }

    @Test
    fun theColumnsAreTheFourStatesWithoutBacklog() {
        assertEquals(listOf(TO_DO, IN_PROGRESS, IN_REVIEW, DONE), BoardRules.COLUMNS)
        assertEquals(DevelopmentStateRules.LIST_SECTIONS.toSet(), BoardRules.COLUMNS.toSet())
    }

    @Test
    fun aMoveWithoutAPlaceIsThePhonesStateChange() {
        val tasks = listOf(task(1), task(2, startedAt = earlier), task(3, state = DONE), task(4, state = BACKLOG))
        for (id in 1L..4L) {
            val from = DevelopmentStateRules.stateOf(tasks.first { it.id == id })
            DevelopmentState.entries.filter { it != from }.forEach { to ->
                assertEquals("$id to $to", DevelopmentStateRules.setState(tasks, id, to, now), move(tasks, id, from, to))
            }
        }
    }

    @Test
    fun aDropBetweenTwoTasksLandsBetweenThemUpAndDown() {
        val tasks = (1L..5L).map { task(it) }
        assertEquals(listOf(1L, 4L, 2L, 3L, 5L), column(move(tasks, 4, TO_DO, TO_DO, before = 2, after = 1), TO_DO))
        assertEquals(listOf(1L, 3L, 4L, 2L, 5L), column(move(tasks, 2, TO_DO, TO_DO, before = 5, after = 4), TO_DO))
        assertEquals(listOf(5L, 1L, 2L, 3L, 4L), column(move(tasks, 5, TO_DO, TO_DO, before = 1), TO_DO))
        assertEquals(listOf(2L, 3L, 4L, 5L, 1L), column(move(tasks, 1, TO_DO, TO_DO, after = 5), TO_DO))
    }

    @Test
    fun aDropInAnotherColumnSetsTheStateAndThePlace() {
        val tasks = listOf(task(1, state = IN_REVIEW), task(2, state = IN_REVIEW), task(3), task(4))
        val moved = move(tasks, 4, TO_DO, IN_REVIEW, before = 2, after = 1)
        assertEquals(listOf(1L, 4L, 2L), column(moved, IN_REVIEW))
        assertEquals(listOf(3L), column(moved, TO_DO))
    }

    @Test
    fun aDropOutsideTheTasksPriorityLandsAtItsNearestEndAndKeepsThePriority() {
        val tasks = listOf(
            task(1, priority = HIGH),
            task(2, priority = HIGH),
            task(3),
            task(4),
            task(5),
            task(6, priority = LOW),
            task(7, priority = LOW),
        )
        assertEquals(listOf(1L, 2L, 5L, 3L, 4L, 6L, 7L), column(move(tasks, 5, TO_DO, TO_DO, before = 1), TO_DO))
        assertEquals(listOf(1L, 2L, 4L, 5L, 3L, 6L, 7L), column(move(tasks, 3, TO_DO, TO_DO, after = 7), TO_DO))
        assertEquals(listOf(1L, 2L, 4L, 5L, 3L, 6L, 7L), column(move(tasks, 3, TO_DO, TO_DO, before = 7, after = 6), TO_DO))
        // The only one of its priority stays where it is.
        val alone = listOf(task(1, priority = HIGH), task(2), task(3))
        assertEquals(alone, move(alone, 1, TO_DO, TO_DO, after = 3))
        assertEquals(tasks.map { it.priority }, move(tasks, 5, TO_DO, TO_DO, before = 1)!!.map { it.priority })
    }

    @Test
    fun onlyOrdersInTheTasksGroupChangeHandsAndTheyStayUnique() {
        val tasks = listOf(
            task(1, order = 10),
            task(2, order = 40, priority = HIGH),
            task(3, order = 20),
            task(4, order = 30, state = IN_PROGRESS),
            task(5, order = 25, projectId = 6L),
            task(6, order = 50),
        )
        val moved = move(tasks, 6, TO_DO, TO_DO, before = 1)!!
        assertEquals(mapOf(1L to 20L, 2L to 40L, 3L to 50L, 4L to 30L, 5L to 25L, 6L to 10L), moved.associate { it.id to it.order })
        assertEquals(tasks, moved.zip(tasks) { after, before -> after.copy(order = before.order) })
    }

    @Test
    fun hiddenTasksKeepTheirRelativeOrderWhenVisibleOnesAreReordered() {
        // 2 and 4 are hidden by an epic filter: the board shows 1, 3, 5.
        val tasks = (1L..5L).map { task(it) }
        val up = column(move(tasks, 5, TO_DO, TO_DO, before = 3, after = 1), TO_DO)
        assertEquals(listOf(1L, 5L, 3L), up.filter { it in setOf(1L, 3L, 5L) })
        assertEquals(listOf(2L, 4L), up.filter { it in setOf(2L, 4L) })
        val down = column(move(tasks, 1, TO_DO, TO_DO, before = 5, after = 3), TO_DO)
        assertEquals(listOf(3L, 1L, 5L), down.filter { it in setOf(1L, 3L, 5L) })
        assertEquals(listOf(2L, 4L), down.filter { it in setOf(2L, 4L) })
    }

    @Test
    fun theSameMoveAgainChangesNothing() {
        val tasks = (1L..5L).map { task(it) }
        val once = move(tasks, 4, TO_DO, TO_DO, before = 2, after = 1)!!
        assertEquals(once, move(once, 4, TO_DO, TO_DO, before = 2, after = 1))
        val across = move(tasks, 4, TO_DO, DONE)!!
        assertEquals(across, move(across, 4, TO_DO, DONE))
    }

    @Test
    fun theRunningTaskLeadsWhateverItsOrderAndIsNeitherPlacedNorAPlace() {
        val tasks = listOf(
            task(1, state = IN_PROGRESS),
            task(2, state = IN_PROGRESS),
            task(3, state = IN_PROGRESS, startedAt = earlier),
        )
        assertEquals(listOf(3L, 1L, 2L), column(tasks, IN_PROGRESS))
        assertEquals(tasks, move(tasks, 3, IN_PROGRESS, IN_PROGRESS, before = 1))
        assertEquals(tasks, move(tasks, 3, IN_PROGRESS, IN_PROGRESS, after = 2))
        // Dropped above or right under the running task: first of the others, and the running one's order stays after both.
        assertEquals(listOf(3L, 2L, 1L), column(move(tasks, 2, IN_PROGRESS, IN_PROGRESS, before = 3), IN_PROGRESS))
        val under = move(tasks, 2, IN_PROGRESS, IN_PROGRESS, before = 1, after = 3)!!
        assertEquals(listOf(3L, 2L, 1L), column(under, IN_PROGRESS))
        assertEquals(tasks[2], under[2])
        // In review stops it, so it is placed there as any other.
        val review = listOf(task(4, state = IN_REVIEW, order = 8), task(5, state = IN_REVIEW, order = 9))
        val moved = move(tasks + review, 3, IN_PROGRESS, IN_REVIEW, before = 5, after = 4)!!
        assertEquals(listOf(4L, 3L, 5L), column(moved, IN_REVIEW))
        assertEquals(38, moved.single { it.id == 3L }.spentMinutes)
        assertNull(moved.single { it.id == 3L }.startedAt)
    }

    @Test
    fun aStaleBoardNeverMovesATaskThatWentElsewhere() {
        val tasks = listOf(task(1, state = DONE), task(2), task(3))
        assertNull(move(tasks, 1, TO_DO, IN_PROGRESS))
        assertNull(move(tasks, 1, TO_DO, TO_DO, before = 2))
        assertNull(move(tasks, 9, TO_DO, DONE))
        // Already where the move sends it: the state, its done time included, stays and nothing else changes.
        assertEquals(tasks, move(tasks, 1, TO_DO, DONE))
    }

    @Test
    fun aNeighbourThatLeftIsNoPlace() {
        val tasks = listOf(task(1), task(2), task(3), task(4, state = DONE), task(5, projectId = 6L))
        // The other neighbour still tells the place.
        assertEquals(listOf(1L, 3L, 2L), column(move(tasks, 3, TO_DO, TO_DO, before = 4, after = 1), TO_DO))
        // With none left nothing is reordered; a move to another column still changes the state.
        assertNull(move(tasks, 3, TO_DO, TO_DO, before = 4))
        assertNull(move(tasks, 3, TO_DO, TO_DO, before = 5))
        assertNull(move(tasks, 3, TO_DO, TO_DO, before = 3, after = 9))
        assertEquals(DevelopmentStateRules.setState(tasks, 3, IN_PROGRESS, now), move(tasks, 3, TO_DO, IN_PROGRESS, before = 9))
    }

    @Test
    fun aTaskWithoutAStateIsReorderedAndStaysWithoutOne() {
        val tasks = listOf(task(1, state = null), task(2, state = null))
        assertEquals(listOf(null, null), move(tasks, 2, TO_DO, TO_DO, before = 1)!!.map { it.state })
        assertEquals(listOf(2L, 1L), column(move(tasks, 2, TO_DO, TO_DO, before = 1), TO_DO))
    }

    /** Any move of any board keeps every order unique and every other field of every other task. */
    @Test
    fun randomMovesOnlyPermuteOrdersAndPutTheTaskNextToItsNeighbours() {
        val random = Random(137)
        repeat(2_000) { round ->
            val orders = (1L..12L).shuffled(random)
            val tasks = (1L..12L).map { id ->
                task(
                    id = id,
                    state = listOf(TO_DO, IN_PROGRESS).random(random),
                    priority = TaskPriority.entries.random(random),
                    order = orders[(id - 1).toInt()],
                    startedAt = earlier.takeIf { id == 1L },
                )
            }
            val moving = tasks.random(random)
            val to = listOf(TO_DO, IN_PROGRESS).random(random)
            val others = DevelopmentStateRules.section(tasks, to).filter { it.id != moving.id }
            val slot = random.nextInt(others.size + 1)
            val before = others.getOrNull(slot)
            val after = others.getOrNull(slot - 1)
            if (before == null && after == null) return@repeat
            val moved = move(tasks, moving.id, DevelopmentStateRules.stateOf(moving), to, before = before?.id, after = after?.id)!!

            assertEquals("round $round", (1L..12L).toList(), moved.map { it.order }.sorted())
            assertEquals(
                "round $round",
                tasks.filter { it.id != moving.id },
                moved.zip(tasks) { new, old -> new.copy(order = old.order) }.filter { it.id != moving.id },
            )
            val result = DevelopmentStateRules.section(moved, to)
            assertEquals("round $round", others.map { it.id }, result.map { it.id }.filter { it != moving.id })
            if (TimerRules.isRunning(moving)) return@repeat
            // The nearest place: the drop's slot held to the task's own priority group.
            val firstOwn = others.count { TimerRules.isRunning(it) || it.priority < moving.priority }
            val lastOwn = others.count { TimerRules.isRunning(it) || it.priority <= moving.priority }
            assertEquals("round $round", slot.coerceIn(firstOwn, lastOwn), result.indexOfFirst { it.id == moving.id })
        }
    }
}
