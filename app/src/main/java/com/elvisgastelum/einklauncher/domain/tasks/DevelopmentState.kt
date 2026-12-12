package com.elvisgastelum.einklauncher.domain.tasks

/**
 * The state of a Development project's task, in forward order: Backlog, To do, In progress, In review, Done.
 * [storageId] is stored, so it never changes. Done is the task's [Task.doneAt] (see [DevelopmentStateRules.stateOf]).
 */
enum class DevelopmentState(val storageId: String) {
    BACKLOG("backlog"),
    TO_DO("to_do"),
    IN_PROGRESS("in_progress"),
    IN_REVIEW("in_review"),
    DONE("done"),
    ;

    /** One state forward, as a tap on the box moves a task; Done is the last and stays Done. */
    fun next(): DevelopmentState = entries.getOrElse(ordinal + 1) { DONE }

    companion object {
        /** Null for unknown or missing ids: such a task reads as To do, or Done when it is done. */
        fun fromStorageId(id: String?): DevelopmentState? = entries.firstOrNull { it.storageId == id }
    }
}
