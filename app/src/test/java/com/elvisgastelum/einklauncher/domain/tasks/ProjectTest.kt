package com.elvisgastelum.einklauncher.domain.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ProjectTest {
    @Test
    fun thereAreExactlySixProjectTypesWithStableStoredIds() {
        assertEquals(
            listOf(
                "simple_list",
                "shopping",
                "checklist",
                "habit_tracker",
                "to_do",
                "development",
            ),
            ProjectType.entries.map { it.storageId },
        )
        assertEquals(
            listOf(
                ProjectType.SIMPLE_LIST,
                ProjectType.SHOPPING,
                ProjectType.CHECKLIST,
                ProjectType.HABIT_TRACKER,
                ProjectType.TO_DO,
                ProjectType.DEVELOPMENT,
            ),
            ProjectType.entries.map { ProjectType.fromStorageId(it.storageId) },
        )
    }

    @Test
    fun unknownOrMissingTypeIdsReadAsNull() {
        assertNull(ProjectType.fromStorageId("kanban"))
        assertNull(ProjectType.fromStorageId("To-do"))
        assertNull(ProjectType.fromStorageId(""))
        assertNull(ProjectType.fromStorageId(null))
    }

    @Test
    fun everyTaskHasAProjectAndNewTasksGoToInbox() {
        assertEquals(1L, Project.INBOX_ID)
        assertEquals(Project.INBOX_ID, Task(id = 1, text = "a", order = 1).projectId)
        assertEquals(Project.INBOX_ID, TaskRules.add(emptyList(), id = 5, text = "b").single().projectId)
        val inOther = Task(id = 2, text = "c", order = 2, projectId = 7)
        assertEquals(7L, TaskRules.setDone(listOf(inOther), 2, true, Instant.EPOCH).single().projectId)
    }
}
