package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** Every stored key of the tasks file. The names are stable: renaming one orphans what is saved under it. */
internal object TasksKeys {
    /**
     * The task list before projects (`format_version` 1). The Inbox move reads it once and nothing writes it again, so
     * a downgraded build still reads the tasks it had.
     */
    val LEGACY_FORMAT_VERSION = intPreferencesKey("format_version")
    val LEGACY_TASKS = stringPreferencesKey("tasks")

    /**
     * Set by the Inbox move in the same edit as [PROJECTS] and, when there are tasks, [PROJECT_TASKS]; once set, only
     * those are read.
     */
    val STORE_VERSION = intPreferencesKey("store_version")

    /** Every project (JSON, see [ProjectCodec]). */
    val PROJECTS = stringPreferencesKey("projects")

    /** Every task of every project (JSON, see [TaskCodec]). */
    val PROJECT_TASKS = stringPreferencesKey("project_tasks")

    /** The id the next project gets, so a deleted project's id is never given again. */
    val NEXT_PROJECT_ID = longPreferencesKey("next_project_id")

    // Shared by both layouts; each means the same in both.
    val NEXT_ID = longPreferencesKey("next_id")
    val AUTO_CLEAR = booleanPreferencesKey("auto_clear")
    val AUTO_CLEAR_DAYS = intPreferencesKey("auto_clear_days")
    val LAST_TAB = stringPreferencesKey("last_tab")

    // Habit tracker (MVP-134). Optional: a file without them has no habits.

    /** Every habit of every Habit tracker project (JSON, see [HabitCodec]). */
    val HABITS = stringPreferencesKey("habits")

    /** Every habit's count per day, kept for every day (JSON, see [HabitHistoryCodec]). */
    val HABIT_HISTORY = stringPreferencesKey("habit_history")

    /** The id the next habit gets, so a deleted habit's id is never given again. */
    val NEXT_HABIT_ID = longPreferencesKey("next_habit_id")
}
