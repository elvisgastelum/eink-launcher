package com.elvisgastelum.einklauncher.data.settings

import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class TasksOnHomeTest {
    @Test
    fun storageIdsAreStableAndInOrder() {
        assertEquals(
            listOf("off", "all", "today", "this_week", "this_sprint", "this_month"),
            TasksOnHome.entries.map { it.storageId },
        )
        assertEquals(
            listOf(
                TasksOnHome.OFF, TasksOnHome.ALL, TasksOnHome.TODAY,
                TasksOnHome.THIS_WEEK, TasksOnHome.THIS_SPRINT, TasksOnHome.THIS_MONTH,
            ),
            TasksOnHome.entries.toList(),
        )
    }

    @Test
    fun filtersMapToTheTaskFilters() {
        assertEquals(null, TasksOnHome.OFF.filter)
        assertEquals(TaskFilter.ALL, TasksOnHome.ALL.filter)
        assertEquals(TaskFilter.TODAY, TasksOnHome.TODAY.filter)
        assertEquals(TaskFilter.THIS_WEEK, TasksOnHome.THIS_WEEK.filter)
        assertEquals(TaskFilter.THIS_SPRINT, TasksOnHome.THIS_SPRINT.filter)
        assertEquals(TaskFilter.THIS_MONTH, TasksOnHome.THIS_MONTH.filter)
    }

    @Test
    fun tabOpensTodayAndThisWeekAndAllForEveryOtherChoice() {
        assertEquals(TaskFilter.TODAY, TasksOnHome.TODAY.tab)
        assertEquals(TaskFilter.THIS_WEEK, TasksOnHome.THIS_WEEK.tab)
        listOf(TasksOnHome.ALL, TasksOnHome.THIS_SPRINT, TasksOnHome.THIS_MONTH, TasksOnHome.OFF).forEach {
            assertEquals(it.name, TaskFilter.ALL, it.tab)
        }
    }

    @Test
    fun defaultIsThisWeek() {
        assertEquals(TasksOnHome.THIS_WEEK, TasksOnHome.DEFAULT)
    }

    @Test
    fun fromStorageIdRoundTripsEveryEntry() {
        TasksOnHome.entries.forEach { assertEquals(it, TasksOnHome.fromStorageId(it.storageId)) }
    }

    @Test
    fun unknownOrNullStorageIdFallsBackToTheDefault() {
        assertEquals(TasksOnHome.THIS_WEEK, TasksOnHome.fromStorageId("bogus"))
        assertEquals(TasksOnHome.THIS_WEEK, TasksOnHome.fromStorageId(null))
    }
}
