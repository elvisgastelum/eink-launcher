package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Instant
import java.time.LocalDate

/** Sort order is declaration order: High first, then Medium, then Low. */
enum class TaskPriority(val storageId: String) {
    HIGH("high"),
    MEDIUM("medium"),
    LOW("low"),
    ;

    companion object {
        /** New tasks are Medium. */
        val DEFAULT = MEDIUM

        /** Unknown or missing ids decode to [DEFAULT]. */
        fun fromStorageId(id: String?): TaskPriority =
            entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}

/** One entry of the Tasks list. */
data class Task(
    val id: Long,
    val text: String,
    val priority: TaskPriority = TaskPriority.DEFAULT,
    val dueDate: LocalDate? = null,
    /** Manual position; lower comes first within a priority group. Unique across all tasks. */
    val order: Long,
    /** When the task was marked done; null while it is open. */
    val doneAt: Instant? = null,
    /** The project the task belongs to; Inbox until projects can be chosen. */
    val projectId: Long = Project.INBOX_ID,
    /**
     * A Development project's state (MVP-127); null for every other type, which never sets it, and for a task that never
     * had one. Kept when the project changes type. Done is [doneAt]: see [DevelopmentStateRules.stateOf].
     */
    val state: DevelopmentState? = null,
    /** The checklist group the step is in, by name ([Project.groups]); null for none. Kept under every type (MVP-133). */
    val group: String? = null,
    // Shopping (MVP-132): kept whatever the project's type; null when not set.
    /** How many to buy, shown as ×2; 1 to ShoppingData.MAX_AMOUNT. */
    val amount: Int? = null,
    /** The aisle the item is in, by name. */
    val aisle: String? = null,
    /** A Development task's planned effort (MVP-128): a point of [EffortRules.SCALE], or null for none. Kept under every type. */
    val effort: Int? = null,
    // Time spent (MVP-129): see [TimerRules]. Kept under every type.
    /** Whole minutes counted before [startedAt], or in all while the timer is stopped; 0 for none. */
    val spentMinutes: Int = 0,
    /** When the running timer started counting; null while it is stopped. Only one open task has one. */
    val startedAt: Instant? = null,
    /**
     * The epic of the task's project it is in, by id ([Project.epics], MVP-131); null for none. An id the project does not
     * list is no epic ([EpicRules.epicOf]). Kept under every type.
     */
    val epicId: Long? = null,
) {
    val isDone: Boolean get() = doneAt != null
}
