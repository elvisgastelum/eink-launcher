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

    /** The most minutes a task holds: adding or setting more gives this. A stored value above it reads as none. */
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

    /**
     * Where [task]'s run counts from at [now], the time "Running since" shows: its start, or [now] when the clock was
     * set back before it; null when it is not running.
     */
    fun runStart(task: Task, now: Instant): Instant? =
        task.startedAt?.takeIf { isRunning(task) }?.let { if (now.isBefore(it)) now else it }

    /** [task] with its minutes stopped at [now], keeping the whole minutes counted; one not running is left as is. */
    fun stop(task: Task, now: Instant): Task = if (isRunning(task)) fold(task, now).copy(startedAt = null) else task

    /**
     * [task] open again when it was done, stopped: a start a done task still holds never counted, so it goes with the
     * done time. An open task is returned as it is.
     */
    fun reopen(task: Task): Task = if (task.isDone) task.copy(doneAt = null, startedAt = null) else task

    /**
     * Start task: moves task [id] to In progress ([DevelopmentStateRules.setState], reopening a done task) and starts
     * its minutes at [now]; any other running task stops. A task already running keeps its start (a done one never
     * runs, whatever start it holds); an unknown id changes nothing.
     */
    fun start(tasks: List<Task>, id: Long, now: Instant): List<Task> {
        val task = tasks.firstOrNull { it.id == id } ?: return tasks
        val wasRunning = isRunning(task)
        val moved = if (DevelopmentStateRules.stateOf(task) == DevelopmentState.IN_PROGRESS) {
            tasks
        } else {
            DevelopmentStateRules.setState(tasks, id, DevelopmentState.IN_PROGRESS, now)
        }
        return moved.map {
            when {
                it.id == id -> if (wasRunning) it else it.copy(startedAt = now)
                else -> stop(it, now)
            }
        }
    }

    /** Pause: stops the minutes of task [id] at [now]. */
    fun pause(tasks: List<Task>, id: Long, now: Instant): List<Task> =
        tasks.map { if (it.id == id) stop(it, now) else it }

    /** −5 and +5: adds [minutes] to the total of task [id] at [now], from 0 to [MAX_MINUTES]; a running one runs on. */
    fun addMinutes(tasks: List<Task>, id: Long, minutes: Int, now: Instant): List<Task> = tasks.map {
        if (it.id == id) withTotal(it, minutes(it, now).toLong() + minutes, now) else it
    }

    /** Set…: makes the total of task [id] at [now] [minutes], from 0 to [MAX_MINUTES]; a running timer runs on. */
    fun setMinutes(tasks: List<Task>, id: Long, minutes: Int, now: Instant): List<Task> = tasks.map {
        if (it.id == id) withTotal(it, minutes.toLong(), now) else it
    }

    /**
     * [task] with [total] minutes at [now], from 0 to [MAX_MINUTES]. A running task keeps its start, so "Running since"
     * stays when the run began; only a total below the whole minutes of the run moves the start on, by just enough, and
     * the part of a minute counted so far is kept.
     */
    private fun withTotal(task: Task, total: Long, now: Instant): Task {
        val target = clamp(total)
        val started = runStart(task, now) ?: return task.copy(spentMinutes = target)
        val run = Duration.between(started, now).toMinutes()
        return if (target >= run) {
            task.copy(spentMinutes = (target - run).toInt(), startedAt = started)
        } else {
            task.copy(spentMinutes = 0, startedAt = started.plus(Duration.ofMinutes(run - target)))
        }
    }

    /** [minutes] within 0 to [MAX_MINUTES]. */
    fun clamp(minutes: Long): Int = minutes.coerceIn(0L, MAX_MINUTES.toLong()).toInt()
}
