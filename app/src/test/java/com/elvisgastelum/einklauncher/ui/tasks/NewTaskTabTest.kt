package com.elvisgastelum.einklauncher.ui.tasks

import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

class NewTaskTabTest {
    private val calendar = TaskCalendar(LocalDate.of(2026, 12, 10), WeekFields.of(Locale.US))

    private fun task(due: LocalDate?) = Task(id = 1, text = "Task", dueDate = due, order = 1)

    @Test
    fun aTaskDueTodayStaysOnToday() {
        assertEquals(TaskFilter.TODAY, tabShowingNewTask(task(LocalDate.of(2026, 12, 10)), TaskFilter.TODAY, calendar))
    }

    @Test
    fun aTaskDueThisWeekStaysOnThisWeek() {
        assertEquals(TaskFilter.THIS_WEEK, tabShowingNewTask(task(LocalDate.of(2026, 12, 12)), TaskFilter.THIS_WEEK, calendar))
    }

    @Test
    fun anUndatedTaskOnTodayMovesToAll() {
        assertEquals(TaskFilter.ALL, tabShowingNewTask(task(null), TaskFilter.TODAY, calendar))
    }

    @Test
    fun aTaskDueTomorrowOnTodayMovesToAll() {
        assertEquals(TaskFilter.ALL, tabShowingNewTask(task(LocalDate.of(2026, 12, 11)), TaskFilter.TODAY, calendar))
    }

    @Test
    fun aTaskDueAfterTheWeekOnThisWeekMovesToAll() {
        assertEquals(TaskFilter.ALL, tabShowingNewTask(task(LocalDate.of(2026, 12, 20)), TaskFilter.THIS_WEEK, calendar))
    }

    @Test
    fun anythingOnAllStaysOnAll() {
        assertEquals(TaskFilter.ALL, tabShowingNewTask(task(null), TaskFilter.ALL, calendar))
        assertEquals(TaskFilter.ALL, tabShowingNewTask(task(LocalDate.of(2026, 12, 20)), TaskFilter.ALL, calendar))
    }
}
