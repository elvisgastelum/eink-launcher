package com.elvisgastelum.einklauncher.domain.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Epics of a Development project (MVP-131): the names, ids, edits, the task's epic and what an epic adds up to. */
class EpicRulesTest {
    private val now: Instant = Instant.parse("2026-12-12T10:00:00Z")
    private val rate = EffortRate(minutes = 40, points = 1, taskCount = 12)
    private val hub = Epic(id = 1, name = "Hub launch", goal = "Edit files")
    private val dots = Epic(id = 2, name = "Dots")

    private fun project(id: Long, epics: List<Epic> = emptyList(), nextEpicId: Long? = null) = Project(
        id = id,
        name = "Project $id",
        type = ProjectType.DEVELOPMENT,
        order = id,
        createdAt = now,
        epics = epics,
        nextEpicId = nextEpicId,
    )

    private fun task(id: Long, projectId: Long = 1, epicId: Long? = null, effort: Int? = null, doneAt: Instant? = null) =
        Task(id = id, text = "Task $id", order = id, projectId = projectId, epicId = epicId, effort = effort, doneAt = doneAt)

    @Test
    fun namesAndGoalsAreTrimmedAndBlankOnesAreNone() {
        assertEquals("Hub launch", EpicRules.normalizeName("  Hub launch "))
        assertNull(EpicRules.normalizeName("   "))
        assertEquals("Edit files", EpicRules.normalizeGoal(" Edit files "))
        assertNull(EpicRules.normalizeGoal("  "))
        assertNull(EpicRules.normalizeGoal(null))
    }

    @Test
    fun nextIdIsAboveEveryIdThisProjectKnowsAndIgnoresOtherProjects() {
        assertEquals(1L, EpicRules.nextId(project(1), emptyList()))
        assertEquals(5L, EpicRules.nextId(project(1, nextEpicId = 5), emptyList()))
        assertEquals(3L, EpicRules.nextId(project(1, epics = listOf(hub, dots)), emptyList()))
        assertEquals(8L, EpicRules.nextId(project(1, nextEpicId = 2), emptyList(), storedIds = setOf(7L)))
        assertEquals(10L, EpicRules.nextId(project(1), listOf(task(1, epicId = 9))))
        assertEquals(1L, EpicRules.nextId(project(1), listOf(task(1, projectId = 2, epicId = 9))))
    }

    @Test
    fun createAppendsTheEpicToThatProjectOnlyAndAdvancesTheNextId() {
        val projects = listOf(project(1, epics = listOf(hub), nextEpicId = 2), project(2))

        val created = EpicRules.create(projects, projectId = 1, id = 2, name = " Dots ", goal = " ")

        assertEquals(listOf(hub, dots), created[0].epics)
        assertEquals(3L, created[0].nextEpicId)
        assertEquals(projects[1], created[1])
        assertEquals(projects, EpicRules.create(projects, projectId = 1, id = 2, name = "  ", goal = "x"))
    }

    @Test
    fun editChangesOnlyThatEpicsNameAndGoal() {
        val projects = listOf(project(1, epics = listOf(hub, dots), nextEpicId = 3), project(2, epics = listOf(hub)))

        val edited = EpicRules.edit(projects, projectId = 1, id = 1, name = " Hub 2 ", goal = "  ")

        assertEquals(listOf(Epic(1, name = "Hub 2", goal = null), dots), edited[0].epics)
        assertEquals(3L, edited[0].nextEpicId)
        assertEquals(projects[1], edited[1])
        assertEquals(projects, EpicRules.edit(projects, projectId = 1, id = 1, name = " ", goal = "x"))
    }

    @Test
    fun deleteRemovesTheEpicAndKeepsTheNextId() {
        val projects = listOf(project(1, epics = listOf(hub, dots), nextEpicId = 3), project(2, epics = listOf(hub)))

        val deleted = EpicRules.delete(projects, projectId = 1, id = 2)

        assertEquals(listOf(hub), deleted[0].epics)
        assertEquals(3L, deleted[0].nextEpicId)
        assertEquals(projects[1], deleted[1])
    }

    @Test
    fun deletingTheNewestEpicNeverFreesItsIdWhenTheStoredNextIdIsMissingOrTooLow() {
        val third = Epic(id = 3, name = "Third")
        listOf(null, 2L).forEach { stored ->
            val projects = listOf(project(1, epics = listOf(hub, third), nextEpicId = stored))

            val deleted = EpicRules.delete(projects, projectId = 1, id = 3)

            assertEquals("next $stored", 4L, EpicRules.nextId(deleted[0], emptyList()))
            assertEquals("an unknown id changes nothing", projects, EpicRules.delete(projects, projectId = 1, id = 9))
        }
    }

    @Test
    fun clearEmptiesTheEpicOnlyOnTasksOfThatProjectWithThatEpic() {
        val tasks = listOf(
            task(1, projectId = 1, epicId = 1),
            task(2, projectId = 1, epicId = 2),
            task(3, projectId = 2, epicId = 1),
            task(4, projectId = 1),
        )

        assertEquals(
            listOf(tasks[0].copy(epicId = null), tasks[1], tasks[2], tasks[3]),
            EpicRules.clear(tasks, projectId = 1, epicId = 1),
        )
    }

    @Test
    fun setEpicSetsOnlyWhenTheTasksOwnProjectListsIt() {
        val projects = listOf(project(1, epics = listOf(hub)), project(2, epics = listOf(dots)))
        val tasks = listOf(task(1, projectId = 1), task(2, projectId = 1, epicId = 1))

        assertEquals(listOf(tasks[0].copy(epicId = 1), tasks[1]), EpicRules.setEpic(tasks, projects, id = 1, epicId = 1))
        assertEquals(listOf(tasks[0], tasks[1].copy(epicId = null)), EpicRules.setEpic(tasks, projects, id = 2, epicId = null))
        assertEquals(tasks, EpicRules.setEpic(tasks, projects, id = 1, epicId = 2))
        assertEquals(tasks, EpicRules.setEpic(tasks, projects, id = 1, epicId = 9))
    }

    @Test
    fun epicOfIsTheEpicOrNoneWhenTheTaskHasNoneOrItIsMissing() {
        val epics = listOf(hub, dots)

        assertEquals(dots, EpicRules.epicOf(task(1, epicId = 2), epics))
        assertNull(EpicRules.epicOf(task(1), epics))
        assertNull(EpicRules.epicOf(task(1, epicId = 9), epics))
    }

    @Test
    fun pointsAddUpTheEffortAndATaskWithoutOneAddsNone() {
        assertEquals(0, EpicRules.points(emptyList()))
        assertEquals(10, EpicRules.points(listOf(task(1, effort = 8), task(2), task(3, effort = 2))))
    }

    @Test
    fun totalsOfTheDesignsDataSetAre34Planned21Done580SpentAnd540Left() {
        val tasks = listOf(
            task(1, effort = 8, doneAt = now).copy(spentMinutes = 300),
            task(2, effort = 13, doneAt = now).copy(spentMinutes = 200),
            task(3, effort = 13).copy(spentMinutes = 80),
        )

        val totals = EpicRules.totals(tasks, rate, now)

        assertEquals(EpicTotals(planned = 34, done = 21, spent = 580, left = 540, finished = false), totals)
        assertEquals(1120, totals.total)
    }

    @Test
    fun aRunningTasksMinutesSinceItStartedCountAsSpent() {
        val running = task(1, effort = 3).copy(spentMinutes = 10, startedAt = now.minusSeconds(25 * 60))

        assertEquals(35, EpicRules.totals(listOf(running), rate, now).spent)
    }

    @Test
    fun anEpicIsFinishedWhenItHasTasksAndEveryOneIsDone() {
        assertFalse(EpicRules.totals(emptyList(), rate, now).finished)
        assertFalse(EpicRules.totals(listOf(task(1, doneAt = now), task(2)), rate, now).finished)
        assertTrue(EpicRules.totals(listOf(task(1, doneAt = now), task(2, doneAt = now)), rate, now).finished)
    }

    @Test
    fun withNothingPlannedThereIsNoEstimateAndNoTotal() {
        val totals = EpicRules.totals(listOf(task(1).copy(spentMinutes = 15)), rate, now)

        assertEquals(0, totals.planned)
        assertNull(totals.left)
        assertNull(totals.total)
    }

    @Test
    fun leftMinutesRoundToTheMinuteBelowAnHourAndToTheHourFromAnHour() {
        assertEquals(0, EpicRules.leftMinutes(0, rate))
        assertEquals(40, EpicRules.leftMinutes(1, rate))
        assertEquals(540, EpicRules.leftMinutes(13, rate))
        assertEquals(1500, EpicRules.leftMinutes(37, rate))
    }

    @Test
    fun leftMinutesRoundHalvesUpAndNeverBelowOneMinute() {
        // 90 minutes is 1.5 hours: up to 2. 89 minutes is 1.48 hours: down to 1.
        assertEquals(120, EpicRules.leftMinutes(3, EffortRate(minutes = 30, points = 1, taskCount = 12)))
        assertEquals(60, EpicRules.leftMinutes(1, EffortRate(minutes = 89, points = 1, taskCount = 12)))
        // A point is 33.33 minutes: one is 33, two are 66.67 minutes (an hour), three are 100 minutes (two hours).
        val thirds = EffortRate(minutes = 100, points = 3, taskCount = 12)
        assertEquals(33, EpicRules.leftMinutes(1, thirds))
        assertEquals(60, EpicRules.leftMinutes(2, thirds))
        assertEquals(120, EpicRules.leftMinutes(3, thirds))
        assertEquals(1, EpicRules.leftMinutes(1, EffortRate(minutes = 1, points = 3, taskCount = 12)))
    }
}
