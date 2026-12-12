package com.elvisgastelum.einklauncher.domain.tasks

/** A Development task's planned effort (MVP-128): what the task is expected to take, in points, or none. */
object EffortRules {
    /** The points a task can be planned at, smallest first. */
    val SCALE: List<Int> = listOf(1, 2, 3, 5, 8, 13)

    /** [points] when it is on [SCALE]; null otherwise, which is none. */
    fun normalize(points: Int?): Int? = points?.takeIf { it in SCALE }

    /** Plans task [id] at [points]; null, or a value off [SCALE], clears it. Other tasks are left as they were. */
    fun setEffort(tasks: List<Task>, id: Long, points: Int?): List<Task> =
        tasks.map { if (it.id == id) it.copy(effort = normalize(points)) else it }
}
