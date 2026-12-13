package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Duration
import java.time.Instant

/** A state change the Undo bar can take back: the task, what it held before ([fromState], [fromDoneAt]) and its new state. */
data class StateChange(
    val taskId: Long,
    val fromState: DevelopmentState?,
    val fromDoneAt: Instant?,
    val to: DevelopmentState,
    /**
     * When the move stopped the task's running minutes (MVP-129), the start of that run ([TimerRules.runStart]), which
     * Undo puts back. Null when the move stopped none.
     */
    val resumeFrom: Instant? = null,
    /** The whole minutes of that run the stop added to the total, which Undo takes off again. */
    val foldedMinutes: Int = 0,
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

    /**
     * What moving task [id] to [state] at [now] would replace; null when there is no such task or it already shows
     * [state].
     */
    fun change(tasks: List<Task>, id: Long, state: DevelopmentState, now: Instant): StateChange? {
        val task = tasks.firstOrNull { it.id == id } ?: return null
        if (stateOf(task) == state) return null
        val stops = TimerRules.isRunning(task) && state in TimerRules.STOPPING_STATES
        return StateChange(
            taskId = id,
            fromState = task.state,
            fromDoneAt = task.doneAt,
            to = state,
            resumeFrom = if (stops) TimerRules.runStart(task, now) else null,
            foldedMinutes = if (stops) TimerRules.minutes(task, now) - task.spentMinutes else 0,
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
     * [StateChange.to]; once it shows another state, or is gone, nothing changes. Minutes the move stopped run again,
     * as if they never stopped, unless another task runs now (one at a time): from [StateChange.resumeFrom] with the
     * minutes the stop added taken off the total again ([StateChange.foldedMinutes]), so a change made to the total
     * since is kept. A total now below those minutes moves the start on by the difference instead.
     */
    fun undo(tasks: List<Task>, change: StateChange): List<Task> {
        val othersRun = tasks.any { it.id != change.taskId && TimerRules.isRunning(it) }
        return tasks.map {
            if (it.id == change.taskId && stateOf(it) == change.to) {
                val back = it.copy(state = change.fromState, doneAt = change.fromDoneAt)
                val resume = change.resumeFrom?.takeIf { back.startedAt == null && !othersRun }
                if (resume == null) {
                    back
                } else {
                    val shift = (change.foldedMinutes - back.spentMinutes).coerceAtLeast(0)
                    back.copy(
                        spentMinutes = (back.spentMinutes - change.foldedMinutes).coerceAtLeast(0),
                        startedAt = resume.plus(Duration.ofMinutes(shift.toLong())),
                    )
                }
            } else {
                it
            }
        }
    }
}
