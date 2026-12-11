package com.elvisgastelum.einklauncher.ui.tasks

import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The tabs of the Tasks screen, in order. */
internal val TASK_TABS: List<TaskFilter> = listOf(TaskFilter.ALL, TaskFilter.TODAY, TaskFilter.THIS_WEEK)

private const val SEPARATOR = " · "

internal fun TaskFilter.tabLabel(): String = when (this) {
    TaskFilter.ALL -> "All"
    TaskFilter.TODAY -> "Today"
    TaskFilter.THIS_WEEK -> "This week"
    TaskFilter.THIS_SPRINT -> "This sprint"
    TaskFilter.THIS_MONTH -> "This month"
}

/** The option of the Priority pop-up (screen C4): "! High", "Medium" or "Low". */
internal fun TaskPriority.choiceLabel(): String = when (this) {
    TaskPriority.HIGH -> "! High"
    TaskPriority.MEDIUM -> "Medium"
    TaskPriority.LOW -> "Low"
}

/** The title of [task] as shown in a row: High tasks start with "! ". */
internal fun taskTitle(task: Task): String =
    if (task.priority == TaskPriority.HIGH) "! ${task.text}" else task.text

/**
 * The line under an open task: null without a due date, "Overdue · Dec 8" when overdue, "Today", the
 * weekday form ("Sat, Dec 12") up to the end of this week, and the plain date after that.
 */
internal fun dueLabel(task: Task, calendar: TaskCalendar, locale: Locale): String? {
    val due = task.dueDate ?: return null
    val year = calendar.today.year
    return when {
        calendar.isOverdue(task) -> "Overdue$SEPARATOR${plainDate(due, year, locale)}"
        due == calendar.today -> "Today"
        due.isAfter(calendar.today) && !due.isAfter(calendar.endOfWeek) ->
            DateTimeFormatter.ofPattern("EEE, MMM d", locale).format(due)
        else -> plainDate(due, year, locale)
    }
}

/** The line under a done task: "Done today", "Done yesterday" or "Done Dec 1". */
internal fun doneLabel(doneAt: Instant, today: LocalDate, zone: ZoneId, locale: Locale): String {
    val day = doneAt.atZone(zone).toLocalDate()
    return when {
        !day.isBefore(today) -> "Done today"
        day == today.minusDays(1) -> "Done yesterday"
        else -> "Done ${plainDate(day, today.year, locale)}"
    }
}

/** [delay] in words: "1 day", "2 days", "5 days" or "7 days". */
internal fun autoClearDelayLabel(delay: AutoClearDelay): String =
    if (delay.days == 1) "1 day" else "${delay.days} days"

/** The text next to the auto clear box: "Auto clear after 2 days". */
internal fun autoClearLabel(delay: AutoClearDelay): String = "Auto clear after ${autoClearDelayLabel(delay)}"

/** The question of the Clear list confirmation (screen F1): "Clear 1 completed task?" or "Clear 2 completed tasks?". */
internal fun clearListQuestion(count: Int): String =
    if (count == 1) "Clear 1 completed task?" else "Clear $count completed tasks?"

/** The message under the Clear list question: "It is deleted from the phone." for one task, "They are ..." otherwise. */
internal fun clearListMessage(count: Int): String =
    if (count == 1) "It is deleted from the phone." else "They are deleted from the phone."

/** "MMM d" in [currentYear], "MMM d, yyyy" in any other year. */
private fun plainDate(date: LocalDate, currentYear: Int, locale: Locale): String {
    val pattern = if (date.year == currentYear) "MMM d" else "MMM d, yyyy"
    return DateTimeFormatter.ofPattern(pattern, locale).format(date)
}
