package com.elvisgastelum.einklauncher.domain.tasks

/** Date filters of the Tasks list. */
enum class TaskFilter(val storageId: String) {
    ALL("all"),
    TODAY("today"),
    THIS_WEEK("this_week"),
    THIS_SPRINT("this_sprint"),
    THIS_MONTH("this_month"),
    ;

    companion object {
        /** Null for unknown or missing ids, so each caller picks its own default. */
        fun fromStorageId(id: String?): TaskFilter? = entries.firstOrNull { it.storageId == id }
    }
}
