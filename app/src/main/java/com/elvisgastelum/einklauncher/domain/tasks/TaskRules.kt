package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Instant
import java.time.LocalDate

/** Pure list operations; each returns a new list and leaves untouched tasks as they were. */
object TaskRules {
    /** Priority order: High first, then manual order, then id. */
    val priorityOrder: Comparator<Task> = compareBy({ it.priority.ordinal }, { it.order }, { it.id })

    /** Open tasks in [priorityOrder]. */
    fun sortedOpen(tasks: List<Task>): List<Task> = tasks.filter { !it.isDone }.sortedWith(priorityOrder)

    /** Done tasks, newest done first, then higher id first. */
    fun sortedDone(tasks: List<Task>): List<Task> = tasks.filter { it.isDone }
        .sortedWith(compareByDescending<Task> { it.doneAt }.thenByDescending { it.id })

    /** Trimmed text, or null when blank. */
    fun normalizeText(text: String): String? = text.trim().takeIf { it.isNotEmpty() }

    /** One past the highest order over all tasks, open and done; 1 for an empty list. */
    fun nextOrder(tasks: List<Task>): Long = (tasks.maxOfOrNull { it.order } ?: 0L) + 1

    /**
     * Appends a Medium task to [projectId] at the end, in [state] when given (a Development project's) and in checklist
     * [group] when given (a Checklist's); blank text leaves the list unchanged.
     */
    fun add(
        tasks: List<Task>,
        id: Long,
        text: String,
        dueDate: LocalDate? = null,
        projectId: Long = Project.INBOX_ID,
        state: DevelopmentState? = null,
        group: String? = null,
    ): List<Task> {
        val normalized = normalizeText(text) ?: return tasks
        return tasks + Task(
            id = id,
            text = normalized,
            priority = TaskPriority.DEFAULT,
            dueDate = dueDate,
            order = nextOrder(tasks),
            projectId = projectId,
            state = state,
            group = group,
        )
    }

    /**
     * A Simple list (screen "Ideas"): open items in their manual order, then the checked ones in theirs. Priority is a
     * To-do field, so it is kept but plays no part here.
     */
    fun simpleList(tasks: List<Task>): List<Task> {
        val byOrder = tasks.sortedWith(compareBy<Task>({ it.order }, { it.id }))
        return byOrder.filter { !it.isDone } + byOrder.filter { it.isDone }
    }

    /**
     * Every open task for All projects: project by project in [ProjectRules.sorted] order, each in its own list order
     * (a To-do project's [sortedOpen], a Simple list's [simpleList]), then the open tasks whose project is missing.
     */
    fun allProjectsOpen(tasks: List<Task>, projects: List<Project>): List<Task> {
        val open = tasks.filter { !it.isDone }
        val known = projects.map { it.id }.toSet()
        return ProjectRules.sorted(projects).flatMap { project ->
            val own = open.filter { it.projectId == project.id }
            if (project.type == ProjectType.TO_DO) sortedOpen(own) else simpleList(own)
        } + sortedOpen(open.filter { it.projectId !in known })
    }

    /**
     * The tasks auto clear clears: those of To-do projects, and those whose project is not stored at all (a damaged
     * list), which count as every task did before projects. [storedProjectIds] holds the id of every stored project
     * entry, readable or not. Tasks of every other type, and of a stored project this build cannot read (a type from a
     * newer build), stay out. Home and the LAN hub use [countedTasks], which adds Development projects.
     */
    fun toDoTasks(
        tasks: List<Task>,
        projects: List<Project>,
        storedProjectIds: Set<Long> = projects.mapTo(HashSet()) { it.id },
    ): List<Task> = tasksOfTypes(tasks, projects, storedProjectIds, setOf(ProjectType.TO_DO))

    /**
     * The tasks home and the LAN hub count: those of To-do and Development projects, and, as in [toDoTasks], those
     * whose project is not stored at all. Tasks of every other type, and of a stored project this build cannot read,
     * stay out. A task is open until it is done, in every Development state.
     */
    fun countedTasks(
        tasks: List<Task>,
        projects: List<Project>,
        storedProjectIds: Set<Long> = projects.mapTo(HashSet()) { it.id },
    ): List<Task> = tasksOfTypes(tasks, projects, storedProjectIds, setOf(ProjectType.TO_DO, ProjectType.DEVELOPMENT))

    private fun tasksOfTypes(
        tasks: List<Task>,
        projects: List<Project>,
        storedProjectIds: Set<Long>,
        counted: Set<ProjectType>,
    ): List<Task> {
        val types = projects.associate { it.id to it.type }
        return tasks.filter { task ->
            val type = types[task.projectId]
            if (type != null) type in counted else task.projectId !in storedProjectIds
        }
    }

    /** Removes every task of [projectId], open and done. */
    fun deleteProject(tasks: List<Task>, projectId: Long): List<Task> = tasks.filter { it.projectId != projectId }

    fun setText(tasks: List<Task>, id: Long, text: String): List<Task> {
        val normalized = normalizeText(text) ?: return tasks
        return update(tasks, id) { it.copy(text = normalized) }
    }

    /**
     * Marking done keeps an existing doneAt and stops running minutes at [now] ([TimerRules.stop]); restoring clears it
     * and keeps priority, date and order.
     */
    fun setDone(tasks: List<Task>, id: Long, done: Boolean, now: Instant): List<Task> =
        update(tasks, id) { task ->
            val stopped = if (done) TimerRules.stop(task, now) else task
            stopped.copy(doneAt = if (done) task.doneAt ?: now else null)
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
     * Swaps an open task with its neighbour in the same priority group of the same project; [offset] is -1 or +1.
     * [visible] limits neighbours to the tasks the current tab shows.
     */
    fun move(
        tasks: List<Task>,
        id: Long,
        offset: Int,
        visible: (Task) -> Boolean = { true },
    ): List<Task> {
        val task = tasks.firstOrNull { it.id == id && !it.isDone } ?: return tasks
        val group = sortedOpen(tasks).filter {
            it.priority == task.priority && it.projectId == task.projectId && (it.id == id || visible(it))
        }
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

    /** Removes the done tasks of [projectId] only. */
    fun clearDone(tasks: List<Task>, projectId: Long): List<Task> =
        tasks.filter { !it.isDone || it.projectId != projectId }

    /** Removes done tasks that [autoClear] says have expired at [now]. */
    fun autoClear(tasks: List<Task>, autoClear: AutoClear, now: Instant): List<Task> =
        tasks.filter { !autoClear.shouldDelete(it, now) }

    /** As the other [autoClear], but only among [toDoTasks]: the done items of every other type stay. */
    fun autoClear(
        tasks: List<Task>,
        autoClear: AutoClear,
        now: Instant,
        projects: List<Project>,
        storedProjectIds: Set<Long> = projects.mapTo(HashSet()) { it.id },
    ): List<Task> {
        val toDo = toDoTasks(tasks, projects, storedProjectIds).map { it.id }.toSet()
        return tasks.filter { it.id !in toDo || !autoClear.shouldDelete(it, now) }
    }

    private fun update(tasks: List<Task>, id: Long, change: (Task) -> Task): List<Task> =
        tasks.map { if (it.id == id) change(it) else it }
}
