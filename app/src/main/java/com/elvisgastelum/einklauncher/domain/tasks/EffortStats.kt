package com.elvisgastelum.einklauncher.domain.tasks

import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

/** A project's learned rate: [minutes] for [points], from [taskCount] finished tasks (0..12). */
data class EffortRate(val minutes: Long, val points: Long, val taskCount: Int) {
    /** False while fewer than [EffortStats.MIN_TASKS] tasks count: the rate is then the default. */
    val isLearned: Boolean get() = taskCount >= EffortStats.MIN_TASKS

    /** Whole minutes of one point, for showing only: nearest (half up), at least 1. */
    val minutesPerPoint: Int get() = ((2 * minutes + points) / (2 * points)).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
}

/** A finished task compared: planned and spent points. */
data class FinishedEffort(val task: Task, val planned: Int, val spent: Int)

/** Finished tasks with their totals. */
data class EffortSummary(val finished: List<FinishedEffort>) {
    /** The planned points of the listed tasks. */
    val planned: Int get() = finished.sumOf { it.planned }

    /** The spent points of the listed tasks, each already rounded to the scale. */
    val spent: Int get() = finished.sumOf { it.spent }

    /**
     * Spent against planned in whole percent, to the nearest, a half going away from zero (+12.5 is 13, −12.5 is −13);
     * null when nothing was planned.
     */
    val differencePercent: Int?
        get() {
            val plan = planned.toLong()
            if (plan <= 0L) return null
            val difference = (spent - planned).toLong()
            val rounded = (abs(difference) * 200 + plan) / (2 * plan)
            return (if (difference < 0) -rounded else rounded).toInt()
        }
}

/** One group's summary; [K] is whatever groups the tasks, such as an epic (null for none). */
data class GroupSummary<K>(val group: K, val summary: EffortSummary)

/**
 * What finished Development tasks took against what was planned (MVP-130). A project's rate is learned from its last
 * [MAX_TASKS] finished tasks that count, whichever month or group is shown. Done tasks never run, so their
 * [Task.spentMinutes] is their whole time. All sums are exact integers: no floating point.
 */
object EffortStats {
    /** The fewest counting tasks a rate is learned from; below it the default rate is used. */
    const val MIN_TASKS = 5

    /** The most counting tasks a rate is learned from: the newest ones. */
    const val MAX_TASKS = 12

    /** The rate used until one is learned. */
    const val DEFAULT_MINUTES_PER_POINT = 60

    /** True when [task] is finished, planned on the scale ([EffortRules.normalize]) and has some minutes spent. */
    fun counts(task: Task): Boolean =
        task.isDone && EffortRules.normalize(task.effort) != null && task.spentMinutes > 0

    /**
     * The rate of project [projectId]: its counting tasks, newest done first ([TaskRules.sortedDone]), the first
     * [MAX_TASKS] of them, total minutes over total points. Fewer than [MIN_TASKS] give the default rate, with the
     * number that count.
     */
    fun rate(tasks: List<Task>, projectId: Long): EffortRate {
        val learning = counting(tasks, projectId).take(MAX_TASKS)
        if (learning.size < MIN_TASKS) {
            return EffortRate(minutes = DEFAULT_MINUTES_PER_POINT.toLong(), points = 1, taskCount = learning.size)
        }
        return EffortRate(
            minutes = learning.sumOf { it.spentMinutes.toLong() },
            points = learning.sumOf { (EffortRules.normalize(it.effort) ?: 0).toLong() },
            taskCount = learning.size,
        )
    }

    /**
     * The effort [minutes] make at [rate]: minutes divided by the rate, to the nearest point of [EffortRules.SCALE];
     * a tie goes to the larger, and more than the top gives the top. Null when [minutes] is 0 or less. Compared as
     * whole numbers: point s is nearer when abs(minutes × rate points − s × rate minutes) is smaller.
     */
    fun spentEffort(minutes: Int, rate: EffortRate): Int? {
        if (minutes <= 0) return null
        val scaled = minutes.toLong() * rate.points
        var best = EffortRules.SCALE.first()
        var bestDistance = Long.MAX_VALUE
        for (point in EffortRules.SCALE) {
            val distance = abs(scaled - point * rate.minutes)
            if (distance <= bestDistance) {
                best = point
                bestDistance = distance
            }
        }
        return best
    }

    /** Every counting finished task of project [projectId], newest first, each compared at the project's rate. */
    fun summary(tasks: List<Task>, projectId: Long): EffortSummary = summarize(tasks, projectId) { true }

    /** [summary] of only the tasks done in the month of [calendar]'s today, in [zone]; the rate is still the project's. */
    fun thisMonth(tasks: List<Task>, projectId: Long, calendar: TaskCalendar, zone: ZoneId): EffortSummary {
        val month = YearMonth.from(calendar.today)
        return summarize(tasks, projectId) { task ->
            task.doneAt?.let { YearMonth.from(it.atZone(zone)) } == month
        }
    }

    /**
     * One [GroupSummary] for each of [groups], in that order, also when it holds nothing; a task goes to the group
     * [groupOf] names, and to none when that is not listed. The rate is still the project's.
     */
    fun <K> byGroup(
        tasks: List<Task>,
        projectId: Long,
        groups: List<K>,
        groupOf: (Task) -> K,
    ): List<GroupSummary<K>> {
        val all = summary(tasks, projectId).finished
        return groups.map { group ->
            GroupSummary(group, EffortSummary(all.filter { groupOf(it.task) == group }))
        }
    }

    /** The counting finished tasks of [projectId], newest done first. */
    private fun counting(tasks: List<Task>, projectId: Long): List<Task> =
        TaskRules.sortedDone(tasks.filter { it.projectId == projectId && counts(it) })

    /** The summary of the counting tasks of [projectId] that [include] takes, compared at the project's rate. */
    private fun summarize(tasks: List<Task>, projectId: Long, include: (Task) -> Boolean): EffortSummary {
        val rate = rate(tasks, projectId)
        val finished = counting(tasks, projectId).filter(include).mapNotNull { task ->
            val planned = EffortRules.normalize(task.effort) ?: return@mapNotNull null
            val spent = spentEffort(task.spentMinutes, rate) ?: return@mapNotNull null
            FinishedEffort(task, planned = planned, spent = spent)
        }
        return EffortSummary(finished)
    }
}
