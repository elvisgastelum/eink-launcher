package com.elvisgastelum.einklauncher.domain.tasks.checklist

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ChecklistRulesTest {
    private val now = Instant.parse("2026-12-12T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 12)

    private fun project(id: Long, groups: List<String> = emptyList(), lastGroup: String? = null, date: LocalDate? = null) =
        Project(
            id = id,
            name = "P$id",
            type = ProjectType.CHECKLIST,
            order = id,
            createdAt = now,
            date = date,
            groups = groups,
            lastGroup = lastGroup,
        )

    private fun step(id: Long, group: String?, order: Long = id, done: Boolean = false, projectId: Long = 2) =
        Task(id = id, text = "s$id", order = order, doneAt = if (done) now else null, projectId = projectId, group = group)

    @Test
    fun stepsShowGroupByGroupInTheProjectsOrderWithUngroupedStepsFirstAndDoneStepsInPlace() {
        val steps = listOf(
            step(1, "Pack", order = 5),
            step(2, "Before you go", order = 9, done = true),
            step(3, null, order = 7),
            step(4, "Pack", order = 2, done = true),
            step(5, "Before you go", order = 1),
            step(6, "On the day", order = 3),
        )

        val shown = ChecklistRules.steps(steps, listOf("Before you go", "Pack", "On the day"))

        assertEquals(listOf(3L, 5L, 2L, 4L, 1L, 6L), shown.map { it.id })
    }

    @Test
    fun stepsOfAGroupTheProjectDoesNotListFollowTheListedOnesSoNoStepIsHidden() {
        val steps = listOf(step(1, "Gone", order = 1), step(2, "Pack", order = 2), step(3, "Other", order = 3), step(4, "Gone", order = 4))

        val shown = ChecklistRules.steps(steps, listOf("Pack"))

        assertEquals(listOf(2L, 1L, 4L, 3L), shown.map { it.id })
    }

    @Test
    fun eachGroupHeaderSitsOverTheFirstStepOfItsGroup() {
        val shown = ChecklistRules.steps(
            listOf(step(1, null), step(2, "Pack"), step(3, "Pack"), step(4, "On the day")),
            listOf("Pack", "On the day"),
        )

        assertEquals(mapOf(2L to "Pack", 4L to "On the day"), ChecklistRules.groupStarts(shown))
    }

    @Test
    fun addGoesToTheGroupUsedLastWhileTheProjectStillListsIt() {
        assertEquals("Pack", ChecklistRules.addTarget(project(2, listOf("Before you go", "Pack"), lastGroup = "Pack")))
        assertNull(ChecklistRules.addTarget(project(2, listOf("Before you go", "Pack"))))
        assertNull(ChecklistRules.addTarget(project(2, listOf("Before you go"), lastGroup = "Pack")))
    }

    @Test
    fun aNewGroupGoesLastAndBecomesTheGroupUsedLast() {
        val projects = listOf(project(1), project(2, listOf("Before you go"), lastGroup = "Before you go"))

        val next = ChecklistRules.addGroup(projects, 2, "  Pack  ")

        assertEquals(projects[0], next[0])
        assertEquals(listOf("Before you go", "Pack"), next[1].groups)
        assertEquals("Pack", next[1].lastGroup)
    }

    @Test
    fun aGroupNamedAsAnExistingOneInAnyCaseIsNotAddedTwiceButIsUsed() {
        val projects = listOf(project(2, listOf("Pack", "On the day"), lastGroup = "On the day"))

        val next = ChecklistRules.addGroup(projects, 2, "pack")

        assertEquals(listOf("Pack", "On the day"), next.single().groups)
        assertEquals("Pack", next.single().lastGroup)
    }

    @Test
    fun aBlankGroupNameChangesNothing() {
        val projects = listOf(project(2, listOf("Pack"), lastGroup = "Pack"))
        assertEquals(projects, ChecklistRules.addGroup(projects, 2, "   "))
    }

    @Test
    fun usingAGroupMakesItTheGroupUsedLastOnlyWhenTheProjectListsIt() {
        val projects = listOf(project(1, listOf("Pack")), project(2, listOf("Before you go", "Pack"), lastGroup = "Pack"))

        val used = ChecklistRules.useGroup(projects, 2, "Before you go")
        assertEquals("Before you go", used[1].lastGroup)
        assertNull(used[0].lastGroup)

        assertEquals(projects, ChecklistRules.useGroup(projects, 2, "Somewhere"))
    }

    @Test
    fun theDateIsSetAndClearedOnTheOneProjectOnly() {
        val projects = listOf(project(1), project(2))
        val date = LocalDate.of(2026, 12, 19)

        val dated = ChecklistRules.setDate(projects, 2, date)
        assertEquals(listOf(null, date), dated.map { it.date })

        assertEquals(projects, ChecklistRules.setDate(dated, 2, null))
    }

    @Test
    fun resetUnticksEveryStepOfTheProjectOnlyAndKeepsEveryOtherField() {
        val dated = Task(
            id = 1, text = "Passport", priority = TaskPriority.HIGH, dueDate = today, order = 4, doneAt = now,
            projectId = 2, group = "Pack",
        )
        val other = step(2, "Pack", done = true, projectId = 3)
        val open = step(3, null)

        val next = ChecklistRules.reset(listOf(dated, other, open), projectId = 2)

        assertEquals(listOf(dated.copy(doneAt = null), other, open), next)
    }

    @Test
    fun progressCountsTheDoneStepsOfAllSteps() {
        val progress = ChecklistRules.progress(listOf(step(1, null, done = true), step(2, "Pack"), step(3, "Pack", done = true)))
        assertEquals(ChecklistRules.Progress(done = 2, total = 3), progress)
        assertEquals(ChecklistRules.Progress(done = 0, total = 0), ChecklistRules.progress(emptyList()))
    }

    @Test
    fun daysUntilCountsWholeDaysFromToday() {
        assertEquals(7L, ChecklistRules.daysUntil(LocalDate.of(2026, 12, 19), today))
        assertEquals(0L, ChecklistRules.daysUntil(today, today))
        assertEquals(-3L, ChecklistRules.daysUntil(LocalDate.of(2026, 12, 9), today))
    }
}
