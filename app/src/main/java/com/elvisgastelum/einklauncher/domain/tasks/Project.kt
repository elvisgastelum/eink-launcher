package com.elvisgastelum.einklauncher.domain.tasks

import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingData
import java.time.Instant
import java.time.LocalDate

/** The kind of a project, which decides how its tasks work. [storageId] is stored, so it never changes. */
enum class ProjectType(val storageId: String) {
    SIMPLE_LIST("simple_list"),
    SHOPPING("shopping"),
    CHECKLIST("checklist"),
    HABIT_TRACKER("habit_tracker"),
    TO_DO("to_do"),
    DEVELOPMENT("development"),
    ;

    companion object {
        /** Null for unknown or missing ids, so each caller picks its own fallback. */
        fun fromStorageId(id: String?): ProjectType? = entries.firstOrNull { it.storageId == id }
    }
}

/** A named list of tasks of one [type]. */
data class Project(
    val id: Long,
    val name: String,
    val type: ProjectType,
    /** Manual position among projects; lower comes first. */
    val order: Long,
    val createdAt: Instant,
    // Checklist (MVP-133). Optional, and kept under every type, so changing the type and back shows them again.
    /** The checklist's one date; null without one. */
    val date: LocalDate? = null,
    /** The checklist's groups, named by the user, in the order they show. Each step names its own ([Task.group]). */
    val groups: List<String> = emptyList(),
    /** The group used last, which Add puts the next step in while [groups] still lists it. */
    val lastGroup: String? = null,
    // Shopping (MVP-132).
    /** The Shopping list's aisles and items bought before; null until set. Kept whatever the type. */
    val shopping: ShoppingData? = null,
    // Epics (MVP-131): see [EpicRules]. Kept whatever the type.
    /** A Development project's epics, in the order they were made. Each task names its own ([Task.epicId]). */
    val epics: List<Epic> = emptyList(),
    /** The least id a new epic can take, so a deleted epic's id is never given again; null until one is made. */
    val nextEpicId: Long? = null,
) {
    companion object {
        /** Inbox, the To-do project that holds every task stored before projects existed. */
        const val INBOX_ID = 1L
        const val INBOX_NAME = "Inbox"
        const val INBOX_ORDER = 1L
    }
}
