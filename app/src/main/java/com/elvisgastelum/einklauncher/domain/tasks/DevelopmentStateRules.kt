package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Instant

/** A state change the Undo bar can take back: the task, what it held before ([fromState], [fromDoneAt]) and its new state. */
data class StateChange(
    val taskId: Long,
    val fromState: DevelopmentState?,
    val fromDoneAt: Instant?,
    val to: DevelopmentState,
    /** True when the move stopped the task's running minutes (MVP-129), which Undo then starts again. */
    val stoppedTimer: Boolean = false,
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

    /**
     * The tasks that show [state], in priority order ([TaskRules.priorityOrder]); the running task (MVP-129) leads its
     * section, so Start task puts it at the top of In progress.
     */
    fun section(tasks: List<Task>, state: DevelopmentState): List<Task> =
        tasks.filter { stateOf(it) == state }
            .sortedWith(compareBy<Task> { !TimerRules.isRunning(it) }.then(TaskRules.priorityOrder))

    /** What moving task [id] to [state] would replace; null when there is no such task or it already shows [state]. */
    fun change(tasks: List<Task>, id: Long, state: DevelopmentState): StateChange? {
        val task = tasks.firstOrNull { it.id == id } ?: return null
        if (stateOf(task) == state) return null
        return StateChange(
            taskId = id,
            fromState = task.state,
            fromDoneAt = task.doneAt,
            to = state,
            stoppedTimer = TimerRules.isRunning(task) && state in TimerRules.STOPPING_STATES,
        )
    }

    /**
     * Moves task [id] to [state]. Only the state and the done time change: Done stamps [now] (keeping a done time the
     * task has, as [TaskRules.setDone]), any other state clears it. In review and Done also stop its minutes at [now]
     * (MVP-129, [TimerRules.stop]). An unknown id changes nothing.
     */
    fun setState(tasks: List<Task>, id: Long, state: DevelopmentState, now: Instant): List<Task> {
        val withState = tasks.map {
            if (it.id != id) return@map it
            val stopped = if (state in TimerRules.STOPPING_STATES) TimerRules.stop(it, now) else it
            stopped.copy(state = state)
        }
        return TaskRules.setDone(withState, id, state == DevelopmentState.DONE, now)
    }

    /**
     * Puts back exactly what [change] replaced (the stored state and done time) while the task still shows
     * [StateChange.to]; once it shows another state, or is gone, nothing changes. Minutes the move stopped run again
     * from [now], the moment of the Undo, so the time between the move and the Undo is not counted; the total stays as
     * it is, a change made to it since included. They stay stopped while another task runs (one at a time).
     */
    fun undo(tasks: List<Task>, change: StateChange, now: Instant): List<Task> {
        val othersRun = tasks.any { it.id != change.taskId && TimerRules.isRunning(it) }
        return tasks.map {
            if (it.id == change.taskId && stateOf(it) == change.to) {
                val open = if (change.fromDoneAt == null) TimerRules.reopen(it) else it
                val back = open.copy(state = change.fromState, doneAt = change.fromDoneAt)
                if (change.stoppedTimer && !othersRun) back.copy(startedAt = now) else back
            } else {
                it
            }
        }
    }
}
