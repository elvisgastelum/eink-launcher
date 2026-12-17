package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Instant

/**
 * A move on the computer's board (MVP-137), named only by ids so a board drawn a while ago never moves another task:
 * task [taskId], which the board showed in [from], goes to [to], right above the task [before] or, without that one,
 * right below [after]. With neither only the state changes.
 */
data class BoardMove(
    val taskId: Long,
    val from: DevelopmentState,
    val to: DevelopmentState,
    val before: Long? = null,
    val after: Long? = null,
)

/** Pure moves between and within the columns of a Development project's board; each returns a new list. */
object BoardRules {
    /** The board's columns, left to right. Backlog is not one: it has its own screen. */
    val COLUMNS: List<DevelopmentState> = listOf(
        DevelopmentState.TO_DO,
        DevelopmentState.IN_PROGRESS,
        DevelopmentState.IN_REVIEW,
        DevelopmentState.DONE,
    )

    /**
     * [tasks] after [move] at [now]: the state as the phone sets it ([DevelopmentStateRules.setState]), then the place.
     * A column is in the phone's order ([DevelopmentStateRules.section]), so the task lands at the nearest place to the
     * drop among the tasks of its own priority, which never changes. Only `order` values change hands, and only among the
     * project's tasks of that priority in that column; the others keep their relative order, so one a filter hides does too.
     *
     * Null, when nothing may be moved because the board was out of date: the task is gone, shows neither
     * [BoardMove.from] nor [BoardMove.to] any more, or was dropped within its column next to tasks that all left it.
     */
    fun move(tasks: List<Task>, move: BoardMove, now: Instant): List<Task>? {
        val task = tasks.firstOrNull { it.id == move.taskId } ?: return null
        val current = DevelopmentStateRules.stateOf(task)
        if (current != move.from && current != move.to) return null
        // A task already there keeps its stored state as it is, one this build cannot read included.
        val moved = if (current == move.to) tasks else DevelopmentStateRules.setState(tasks, move.taskId, move.to, now)
        val placed = place(moved, move)
        val lostPlace = placed == null && move.from == move.to && (move.before != null || move.after != null)
        return if (lostPlace) null else placed ?: moved
    }

    /** [tasks], the state already set, with the task next to the ones [move] names; null when none of them is in its column. */
    private fun place(tasks: List<Task>, move: BoardMove): List<Task>? {
        val task = tasks.first { it.id == move.taskId }
        val column = DevelopmentStateRules.section(tasks.filter { it.projectId == task.projectId }, move.to)
            .filter { it.id != task.id }
        val above = column.indexOfFirst { it.id == move.before }
        val below = column.indexOfFirst { it.id == move.after }
        val slot = when {
            above >= 0 -> above
            below >= 0 -> below + 1
            else -> return null
        }
        // The running task leads its column whatever its order, so it is neither placed nor placed by.
        if (TimerRules.isRunning(task)) return tasks
        val group = column.filter { it.priority == task.priority }.sortedWith(TaskRules.priorityOrder)
        val isAnchor = { other: Task -> other.priority == task.priority && !TimerRules.isRunning(other) }
        val previous = column.take(slot).lastOrNull(isAnchor)
        val next = column.drop(slot).firstOrNull(isAnchor)
        val first = if (previous == null) 0 else group.indexOf(previous) + 1
        val last = if (next == null) group.size else group.indexOf(next)
        // Its own place when that already fits, else the nearest one that does.
        val own = group.count { TaskRules.priorityOrder.compare(it, task) < 0 }
        val index = own.coerceIn(first, last)
        val placed = group.take(index) + task + group.drop(index)
        val orders = placed.map { it.order }.sorted()
        val orderOf = placed.indices.associate { placed[it].id to orders[it] }
        return tasks.map { other -> orderOf[other.id]?.takeIf { it != other.order }?.let { other.copy(order = it) } ?: other }
    }
}
