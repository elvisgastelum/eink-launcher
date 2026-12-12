package com.elvisgastelum.einklauncher.domain.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ProjectRulesTest {
    private val now = Instant.parse("2026-12-10T10:00:00Z")

    private fun project(id: Long, type: ProjectType, order: Long = id, name: String = "P$id") =
        Project(id = id, name = name, type = type, order = order, createdAt = now)

    private fun task(id: Long, projectId: Long, order: Long = id, done: Boolean = false, priority: TaskPriority = TaskPriority.MEDIUM) =
        Task(id = id, text = "t$id", priority = priority, order = order, doneAt = if (done) now else null, projectId = projectId)

    @Test
    fun projectsSortByOrderThenId() {
        val projects = listOf(project(3, ProjectType.TO_DO, order = 2), project(2, ProjectType.TO_DO, order = 2), project(1, ProjectType.TO_DO, order = 5))
        assertEquals(listOf(2L, 3L, 1L), ProjectRules.sorted(projects).map { it.id })
    }

    @Test
    fun theFirstProjectToOpenIsTheFirstToDoOneElseTheFirstElseNone() {
        val list = project(1, ProjectType.SIMPLE_LIST)
        val work = project(2, ProjectType.TO_DO)
        val home = project(3, ProjectType.TO_DO)
        assertEquals(work, ProjectRules.firstToOpen(listOf(home, list, work)))
        assertEquals(list, ProjectRules.firstToOpen(listOf(project(4, ProjectType.SHOPPING), list)))
        assertNull(ProjectRules.firstToOpen(emptyList()))
    }

    @Test
    fun createAppendsAfterTheLastOrderWithATrimmedName() {
        val inbox = project(1, ProjectType.TO_DO, order = 7)
        val next = ProjectRules.create(listOf(inbox), id = 5, name = "  Groceries ", type = ProjectType.SHOPPING, now = now)
        assertEquals(project(5, ProjectType.SHOPPING, order = 8, name = "Groceries"), next.last())
        assertEquals(listOf(inbox), ProjectRules.create(listOf(inbox), id = 5, name = "  ", type = ProjectType.SHOPPING, now = now))
    }

    @Test
    fun renameSetTypeAndDeleteTouchOnlyTheirProject() {
        val a = project(1, ProjectType.TO_DO)
        val b = project(2, ProjectType.SIMPLE_LIST)
        assertEquals(listOf(a.copy(name = "Home"), b), ProjectRules.rename(listOf(a, b), 1, " Home "))
        assertEquals(listOf(a, b), ProjectRules.rename(listOf(a, b), 1, " "))
        assertEquals(listOf(a, b.copy(type = ProjectType.HABIT_TRACKER)), ProjectRules.setType(listOf(a, b), 2, ProjectType.HABIT_TRACKER))
        assertEquals(listOf(b), ProjectRules.delete(listOf(a, b), 1))
    }

    @Test
    fun theNextIdIsAboveEveryProjectEveryTasksProjectAndTheStoredOne() {
        val projects = listOf(project(1, ProjectType.TO_DO), project(4, ProjectType.TO_DO))
        assertEquals(5L, ProjectRules.nextId(projects, emptyList(), storedNext = null))
        assertEquals(10L, ProjectRules.nextId(projects, listOf(task(1, projectId = 9)), storedNext = null))
        assertEquals(12L, ProjectRules.nextId(projects, emptyList(), storedNext = 12))
        assertEquals(2L, ProjectRules.nextId(emptyList(), emptyList(), storedNext = null))
    }

    @Test
    fun aSimpleListShowsOpenItemsInTheirOrderThenTheCheckedOnesIgnoringPriority() {
        val tasks = listOf(
            task(1, 1, order = 4, done = true),
            task(2, 1, order = 3, priority = TaskPriority.LOW),
            task(3, 1, order = 1, done = true),
            task(4, 1, order = 2, priority = TaskPriority.HIGH),
        )
        assertEquals(listOf(4L, 2L, 3L, 1L), TaskRules.simpleList(tasks).map { it.id })
    }

    @Test
    fun allProjectsListsEveryOpenItemProjectByProjectInEachProjectsOwnOrder() {
        val inbox = project(1, ProjectType.TO_DO, order = 2)
        val ideas = project(2, ProjectType.SIMPLE_LIST, order = 1)
        val tasks = listOf(
            task(1, projectId = 1, order = 1),
            task(2, projectId = 1, order = 2, priority = TaskPriority.HIGH),
            task(3, projectId = 2, order = 3, priority = TaskPriority.LOW),
            task(4, projectId = 2, order = 4, priority = TaskPriority.HIGH),
            task(5, projectId = 2, order = 5, done = true),
            task(6, projectId = 9, order = 6),
        )
        assertEquals(listOf(3L, 4L, 2L, 1L, 6L), TaskRules.allProjectsOpen(tasks, listOf(inbox, ideas)).map { it.id })
    }

    @Test
    fun toDoTasksAreThoseOfToDoProjectsAndThoseWhoseProjectIsMissing() {
        val projects = ProjectType.entries.mapIndexed { index, type -> project(index + 1L, type) }
        val tasks = projects.map { task(it.id, projectId = it.id) } + task(99, projectId = 99)
        val toDo = projects.single { it.type == ProjectType.TO_DO }.id
        assertEquals(listOf(toDo, 99L), TaskRules.toDoTasks(tasks, projects).map { it.id })
    }

    @Test
    fun countedTasksAreThoseOfToDoAndDevelopmentProjectsAndThoseWhoseProjectIsMissing() {
        val projects = ProjectType.entries.mapIndexed { index, type -> project(index + 1L, type) }
        val tasks = projects.map { task(it.id, projectId = it.id) } + task(99, projectId = 99) + task(98, projectId = 98)
        val counted = projects.filter { it.type == ProjectType.TO_DO || it.type == ProjectType.DEVELOPMENT }.map { it.id }
        // Project 98 is stored but unreadable by this build: its id is in the stored ids, not in the projects.
        val stored = projects.mapTo(HashSet()) { it.id } + 98L
        assertEquals(counted + 99L, TaskRules.countedTasks(tasks, projects, stored).map { it.id })
        assertEquals(counted + listOf(99L, 98L), TaskRules.countedTasks(tasks, projects).map { it.id })
    }

    @Test
    fun autoClearsToDoTasksStillLeaveDevelopmentOut() {
        val projects = listOf(project(1, ProjectType.TO_DO), project(2, ProjectType.DEVELOPMENT))
        val tasks = listOf(task(1, projectId = 1), task(2, projectId = 2), task(3, projectId = 99))
        assertEquals(listOf(1L, 3L), TaskRules.toDoTasks(tasks, projects).map { it.id })
    }
}
