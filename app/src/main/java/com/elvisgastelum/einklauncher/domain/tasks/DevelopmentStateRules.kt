package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Instant

/** A state change the Undo bar can take back: the task, what it held before ([fromState], [fromDoneAt]) and its new state. */
data class StateChange(
    val taskId: Long,
    val fromState: DevelopmentState?,
    val fromDoneAt: Instant?,
    val to: DevelopmentState,
)

/**
 * Pure state operations for a Development project's tasks; each returns a new list and leaves other tasks as they were.
 * Done is the task's done time ([Task.doneAt]), so Completed, Clear list and the counts see a Done task as done.
 */
object DevelopmentStateRules {
    /** The sections of a Development project's list, top to bottom. Backlog has its own page. */
    val LIST_SECTIONS: List<DevelopmentState> = listOf(
        DevelopmentState.IN_PROGRESS,
        DevelopmentState.IN_REVIEW,
        DevelopmentState.TO_DO,
        DevelopmentState.DONE,
    )

    /**
     * The state [task] shows: Done whenever it is done (a task ticked while its project was a Simple list included),
     * otherwise its stored state, and To do when it has none. A stored Done that was reopened elsewhere (Restore, or
     * unticked as a Simple list) shows To do.
     */
    fun stateOf(task: Task): DevelopmentState = when {
        task.isDone -> DevelopmentState.DONE
        task.state == null || task.state == DevelopmentState.DONE -> DevelopmentState.TO_DO
        else -> task.state
    }

    /** The tasks that show [state], in priority order ([TaskRules.priorityOrder]). */
    fun section(tasks: List<Task>, state: DevelopmentState): List<Task> =
        tasks.filter { stateOf(it) == state }.sortedWith(TaskRules.priorityOrder)

    /** What moving task [id] to [state] would replace; null when there is no such task or it already shows [state]. */
    fun change(tasks: List<Task>, id: Long, state: DevelopmentState): StateChange? {
        val task = tasks.firstOrNull { it.id == id } ?: return null
        if (stateOf(task) == state) return null
        return StateChange(taskId = id, fromState = task.state, fromDoneAt = task.doneAt, to = state)
    }

    /**
     * Moves task [id] to [state]. Only the state and the done time change: Done stamps [now] (keeping a done time the
     * task has, as [TaskRules.setDone]), any other state clears it. An unknown id changes nothing.
     */
    fun setState(tasks: List<Task>, id: Long, state: DevelopmentState, now: Instant): List<Task> {
        val withState = tasks.map { if (it.id == id) it.copy(state = state) else it }
        return TaskRules.setDone(withState, id, state == DevelopmentState.DONE, now)
    }

    /**
     * Puts back exactly what [change] replaced (the stored state and done time) while the task still shows
     * [StateChange.to]; once it shows another state, or is gone, nothing changes.
     */
    fun undo(tasks: List<Task>, change: StateChange): List<Task> = tasks.map {
        if (it.id == change.taskId && stateOf(it) == change.to) {
            it.copy(state = change.fromState, doneAt = change.fromDoneAt)
        } else {
            it
        }
    }
}
