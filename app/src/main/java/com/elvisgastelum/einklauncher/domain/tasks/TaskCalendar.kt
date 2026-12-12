package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/** Evaluates the date filters for one day. [weekFields] comes from the phone's locale. */
class TaskCalendar(val today: LocalDate, val weekFields: WeekFields) {
    /** Last day of the current week: the day before the locale's first day of week, on or after today. */
    val endOfWeek: LocalDate =
        today.with(TemporalAdjusters.nextOrSame(weekFields.firstDayOfWeek.minus(1)))

    /** Latest due date [filter] includes; null for ALL (no date bound). */
    fun lastDueDate(filter: TaskFilter): LocalDate? = when (filter) {
        TaskFilter.ALL -> null
        TaskFilter.TODAY -> today
        TaskFilter.THIS_WEEK -> endOfWeek
        TaskFilter.THIS_SPRINT -> today.plusDays(SPRINT_DAYS - 1)
        TaskFilter.THIS_MONTH -> today.with(TemporalAdjusters.lastDayOfMonth())
    }

    /** True for an open task with a due date before today. */
    fun isOverdue(task: Task): Boolean {
        val due = task.dueDate ?: return false
        return !task.isDone && due.isBefore(today)
    }

    /**
     * Open tasks only. ALL takes every open task; every other filter takes dated tasks due on or
     * before [lastDueDate], so overdue tasks match every filter and undated tasks only ALL.
     */
    fun matches(task: Task, filter: TaskFilter): Boolean {
        if (task.isDone) return false
        val last = lastDueDate(filter) ?: return true
        val due = task.dueDate ?: return false
        return !due.isAfter(last)
    }

    /** Open tasks matching [filter], in list order ([TaskRules.sortedOpen]). */
    fun openTasks(tasks: List<Task>, filter: TaskFilter): List<Task> =
        TaskRules.sortedOpen(tasks).filter { matches(it, filter) }

    fun count(tasks: List<Task>, filter: TaskFilter): Int = tasks.count { matches(it, filter) }

    fun counts(tasks: List<Task>): TaskCounts = TaskCounts(
        all = count(tasks, TaskFilter.ALL),
        today = count(tasks, TaskFilter.TODAY),
        thisWeek = count(tasks, TaskFilter.THIS_WEEK),
        thisSprint = count(tasks, TaskFilter.THIS_SPRINT),
        thisMonth = count(tasks, TaskFilter.THIS_MONTH),
    )

    companion object {
        const val SPRINT_DAYS = 14L

        /** Today in [zone] at [clock]'s instant, with the week rules of [locale]. */
        fun of(clock: Clock, zone: ZoneId, locale: Locale): TaskCalendar =
            TaskCalendar(LocalDate.now(clock.withZone(zone)), WeekFields.of(locale))
    }
}

/** Open task count per filter, and the habits left today, for home and the LAN hub. */
data class TaskCounts(
    val all: Int,
    val today: Int,
    val thisWeek: Int,
    val thisSprint: Int,
    val thisMonth: Int,
    /** Habits of Habit tracker projects left today (due and not done); not a task count, so [get] leaves it out. */
    val habitsLeft: Int = 0,
) {
    operator fun get(filter: TaskFilter): Int = when (filter) {
        TaskFilter.ALL -> all
        TaskFilter.TODAY -> today
        TaskFilter.THIS_WEEK -> thisWeek
        TaskFilter.THIS_SPRINT -> thisSprint
        TaskFilter.THIS_MONTH -> thisMonth
    }
}
