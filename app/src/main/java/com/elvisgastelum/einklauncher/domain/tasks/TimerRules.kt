package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Duration
import java.time.Instant

/**
 * A Development task's time spent (MVP-129): whole minutes, from a stored total ([Task.spentMinutes]) and, while the
 * timer runs, a stored start ([Task.startedAt]). Nothing runs in the background: the minutes since the start are worked
 * out from the clock whenever they are read, so they keep counting while the phone is locked or after a restart.
 * Only one task runs at a time. Each operation returns a new list and leaves other tasks as they were.
 */
object TimerRules {
    /** What −5 and +5 take away and add. */
    const val STEP_MINUTES = 5

    /** The most minutes a task holds; more reads and adds up to this. */
    const val MAX_MINUTES = 999_999

    /** The states that stop a task's minutes when it moves to them. */
    val STOPPING_STATES: Set<DevelopmentState> = setOf(DevelopmentState.IN_REVIEW, DevelopmentState.DONE)

    /** True while [task]'s minutes count: it has a start and is open. A done task never counts. */
    fun isRunning(task: Task): Boolean = task.startedAt != null && !task.isDone

    /** The running task; null when none runs. */
    fun running(tasks: List<Task>): Task? = tasks.firstOrNull(::isRunning)

    /** The whole minutes [task] has spent at [now]: its total, plus the whole minutes since its start while it runs. */
    fun minutes(task: Task, now: Instant): Int = fold(task, now).spentMinutes

    /**
     * [task] at [now] with the whole minutes since its start added to its total and its start moved on by as many, so
     * the part of a minute counted so far is kept. A start after [now] (the clock was set back) moves to [now] and adds
     * nothing. A task that is not running is returned as it is.
     */
    fun fold(task: Task, now: Instant): Task {
        val started = task.startedAt?.takeIf { isRunning(task) } ?: return task
        if (now.isBefore(started)) return task.copy(startedAt = now)
        val elapsed = Duration.between(started, now).toMinutes().coerceAtMost(MAX_MINUTES.toLong())
        return task.copy(
            spentMinutes = clamp(task.spentMinutes + elapsed),
            startedAt = started.plus(Duration.ofMinutes(elapsed)),
        )
    }

    /** [task] with its minutes stopped at [now], keeping the whole minutes counted; one not running is left as is. */
    fun stop(task: Task, now: Instant): Task = if (isRunning(task)) fold(task, now).copy(startedAt = null) else task

    /**
     * Start task: moves task [id] to In progress ([DevelopmentStateRules.setState], reopening a done task) and starts
     * its minutes at [now]; any other running task stops. A task already running keeps its start; an unknown id
     * changes nothing.
     */
    fun start(tasks: List<Task>, id: Long, now: Instant): List<Task> {
        val task = tasks.firstOrNull { it.id == id } ?: return tasks
        val moved = if (DevelopmentStateRules.stateOf(task) == DevelopmentState.IN_PROGRESS) {
            tasks
        } else {
            DevelopmentStateRules.setState(tasks, id, DevelopmentState.IN_PROGRESS, now)
        }
        return moved.map {
            when {
                it.id == id -> if (isRunning(it)) it else it.copy(startedAt = now)
                else -> stop(it, now)
            }
        }
    }

    /** Pause: stops the minutes of task [id] at [now]. */
    fun pause(tasks: List<Task>, id: Long, now: Instant): List<Task> =
        tasks.map { if (it.id == id) stop(it, now) else it }

    /** −5 and +5: adds [minutes] to the total of task [id] at [now], from 0 to [MAX_MINUTES]; a running one runs on. */
    fun addMinutes(tasks: List<Task>, id: Long, minutes: Int, now: Instant): List<Task> = tasks.map {
        if (it.id != id) return@map it
        val folded = fold(it, now)
        folded.copy(spentMinutes = clamp(folded.spentMinutes.toLong() + minutes))
    }

    /** Set…: makes the total of task [id] at [now] [minutes], from 0 to [MAX_MINUTES]; a running timer runs on. */
    fun setMinutes(tasks: List<Task>, id: Long, minutes: Int, now: Instant): List<Task> = tasks.map {
        if (it.id == id) fold(it, now).copy(spentMinutes = clamp(minutes.toLong())) else it
    }

    /** [minutes] within 0 to [MAX_MINUTES]. */
    fun clamp(minutes: Long): Int = minutes.coerceIn(0L, MAX_MINUTES.toLong()).toInt()
}
