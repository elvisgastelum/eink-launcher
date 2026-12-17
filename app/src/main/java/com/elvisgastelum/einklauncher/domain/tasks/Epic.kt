package com.elvisgastelum.einklauncher.domain.tasks

/** An epic of a Development project (MVP-131): a [name] and an optional [goal] over the tasks that name it ([Task.epicId]). */
data class Epic(val id: Long, val name: String, val goal: String? = null)

/**
 * What an epic's tasks add up to. Points are planned effort; a task without effort adds none. Minutes are whole.
 * [left] is the estimate of the points not done yet, null when nothing is planned: then nothing can be estimated.
 * [finished] is true when the epic has tasks and every one is done.
 */
data class EpicTotals(
    val planned: Int,
    val done: Int,
    val spent: Int,
    val left: Int?,
    val finished: Boolean,
) {
    /** [spent] plus [left] as it is shown, so the two add up; null when there is no estimate. */
    val total: Int? get() = left?.let { (spent.toLong() + it).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }
}
