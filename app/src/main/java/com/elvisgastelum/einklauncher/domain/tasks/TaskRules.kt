package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Instant
import java.time.LocalDate

/** Pure list operations; each returns a new list and leaves untouched tasks as they were. */
object TaskRules {
    /** Open tasks by priority (High first), then manual order, then id. */
    fun sortedOpen(tasks: List<Task>): List<Task> = tasks.filter { !it.isDone }
        .sortedWith(compareBy<Task>({ it.priority.ordinal }, { it.order }, { it.id }))

    /** Done tasks, newest done first, then higher id first. */
    fun sortedDone(tasks: List<Task>): List<Task> = tasks.filter { it.isDone }
        .sortedWith(compareByDescending<Task> { it.doneAt }.thenByDescending { it.id })

    /** Trimmed text, or null when blank. */
    fun normalizeText(text: String): String? = text.trim().takeIf { it.isNotEmpty() }

    /** One past the highest order over all tasks, open and done; 1 for an empty list. */
    fun nextOrder(tasks: List<Task>): Long = (tasks.maxOfOrNull { it.order } ?: 0L) + 1

    /** Appends a Medium task at the end; blank text leaves the list unchanged. */
    fun add(tasks: List<Task>, id: Long, text: String, dueDate: LocalDate? = null): List<Task> {
        val normalized = normalizeText(text) ?: return tasks
        return tasks + Task(
            id = id,
            text = normalized,
            priority = TaskPriority.DEFAULT,
            dueDate = dueDate,
            order = nextOrder(tasks),
        )
    }

    fun setText(tasks: List<Task>, id: Long, text: String): List<Task> {
        val normalized = normalizeText(text) ?: return tasks
        return update(tasks, id) { it.copy(text = normalized) }
    }

    /** Marking done keeps an existing doneAt; restoring clears it and keeps priority, date and order. */
    fun setDone(tasks: List<Task>, id: Long, done: Boolean, now: Instant): List<Task> =
        update(tasks, id) { task ->
            task.copy(doneAt = if (done) task.doneAt ?: now else null)
        }

    /** A new priority sends the task to the end of its new group. */
    fun setPriority(tasks: List<Task>, id: Long, priority: TaskPriority): List<Task> {
        val order = nextOrder(tasks)
        return update(tasks, id) { task ->
            if (task.priority == priority) task else task.copy(priority = priority, order = order)
        }
    }

    fun setDueDate(tasks: List<Task>, id: Long, dueDate: LocalDate?): List<Task> =
        update(tasks, id) { it.copy(dueDate = dueDate) }

    /**
     * Swaps an open task with its neighbour in the same priority group; [offset] is -1 or +1.
     * [visible] limits neighbours to the tasks the current tab shows.
     */
    fun move(
        tasks: List<Task>,
        id: Long,
        offset: Int,
        visible: (Task) -> Boolean = { true },
    ): List<Task> {
        val task = tasks.firstOrNull { it.id == id && !it.isDone } ?: return tasks
        val group = sortedOpen(tasks).filter { it.priority == task.priority && (it.id == id || visible(it)) }
        val neighbour = group.getOrNull(group.indexOfFirst { it.id == id } + offset) ?: return tasks
        if (neighbour.id == id) return tasks
        return tasks.map {
            when (it.id) {
                task.id -> it.copy(order = neighbour.order)
                neighbour.id -> it.copy(order = task.order)
                else -> it
            }
        }
    }

    fun delete(tasks: List<Task>, id: Long): List<Task> = tasks.filter { it.id != id }

    /** Removes every done task. */
    fun clearDone(tasks: List<Task>): List<Task> = tasks.filter { !it.isDone }

    /** Removes done tasks that [autoClear] says have expired at [now]. */
    fun autoClear(tasks: List<Task>, autoClear: AutoClear, now: Instant): List<Task> =
        tasks.filter { !autoClear.shouldDelete(it, now) }

    private fun update(tasks: List<Task>, id: Long, change: (Task) -> Task): List<Task> =
        tasks.map { if (it.id == id) change(it) else it }
}
