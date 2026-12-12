package com.elvisgastelum.einklauncher.data.settings

import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter

/**
 * Persisted setting enums. Each value carries an explicit [storageId] so renaming a Kotlin
 * constant never changes what is on disk. Unknown or missing ids decode to the default.
 */
enum class TextSize(val storageId: String) {
    S("s"),
    M("m"),
    L("l"),
    XL("xl");

    companion object {
        val DEFAULT = M
        fun fromStorageId(id: String?): TextSize = entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}

enum class ThemeMode(val storageId: String) {
    LIGHT("light"),
    DARK("dark");

    companion object {
        val DEFAULT = LIGHT
        fun fromStorageId(id: String?): ThemeMode = entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}

enum class LauncherTypeface(val storageId: String) {
    INTER("inter"),
    PUBLIC_SANS("public_sans"),
    ATKINSON_HYPERLEGIBLE("atkinson_hyperlegible"),
    SYSTEM("system");

    companion object {
        val DEFAULT = INTER
        fun fromStorageId(id: String?): LauncherTypeface =
            entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}

/** [AUTOMATIC] follows the device's 12/24-hour setting; the others override it. */
enum class ClockFormat(val storageId: String) {
    AUTOMATIC("auto"),
    H12("12h"),
    H24("24h");

    companion object {
        val DEFAULT = AUTOMATIC
        fun fromStorageId(id: String?): ClockFormat = entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}

enum class AppRowLayout(val storageId: String) {
    /** Left aligned. */
    LEFT("left"),

    /** Centered. */
    CENTERED("centered");

    companion object {
        val DEFAULT = LEFT

        /** What builds before the redesign stored for "Left with circles"; it loads as [LEFT]. */
        private const val LEGACY_LEFT_WITH_CIRCLES = "left_circles"

        fun fromStorageId(id: String?): AppRowLayout =
            if (id == LEGACY_LEFT_WITH_CIRCLES) LEFT else entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}

/**
 * "Tasks on home": the open task count at the end of the home status line, Off or the open tasks of one
 * period ([filter]; overdue tasks count in every period).
 */
enum class TasksOnHome(val storageId: String, val filter: TaskFilter?) {
    OFF("off", null),
    ALL("all", TaskFilter.ALL),
    TODAY("today", TaskFilter.TODAY),
    THIS_WEEK("this_week", TaskFilter.THIS_WEEK),
    THIS_SPRINT("this_sprint", TaskFilter.THIS_SPRINT),
    THIS_MONTH("this_month", TaskFilter.THIS_MONTH),
    ;

    /** The Tasks tab the count opens: Today and This week have their own tabs; every other period opens All. */
    val tab: TaskFilter
        get() = when (this) {
            TODAY -> TaskFilter.TODAY
            THIS_WEEK -> TaskFilter.THIS_WEEK
            OFF, ALL, THIS_SPRINT, THIS_MONTH -> TaskFilter.ALL
        }

    companion object {
        val DEFAULT = THIS_WEEK
        fun fromStorageId(id: String?): TasksOnHome = entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}

/** "Haptic feedback": the tick each page change the user makes gives, [OFF] for none. */
enum class HapticFeedback(val storageId: String) {
    OFF("off"),
    LIGHT("light"),
    STRONG("strong");

    companion object {
        val DEFAULT = LIGHT
        fun fromStorageId(id: String?): HapticFeedback = entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}

/** Global launcher settings. Per-app data (favorites, labels, hidden) lives in its own flows. */
data class LauncherSettings(
    val textSize: TextSize = TextSize.DEFAULT,
    val theme: ThemeMode = ThemeMode.DEFAULT,
    val typeface: LauncherTypeface = LauncherTypeface.DEFAULT,
    val clockFormat: ClockFormat = ClockFormat.DEFAULT,
    val showDate: Boolean = true,
    val refreshFlash: Boolean = false,
    /** Explicit user choice; null means "use the default for the current [theme]". */
    val flashEveryNFlipsOverride: Int? = null,
    val firstRunDone: Boolean = false,
    val appRowLayout: AppRowLayout = AppRowLayout.DEFAULT,
    /** Always a single line (see [singleLineFooter]); empty means no footer. */
    val footerNote: String = "",
    val showNotificationCount: Boolean = true,
    val showNotificationBadges: Boolean = true,
    val tasksOnHome: TasksOnHome = TasksOnHome.DEFAULT,
    /**
     * Always valid and lowercase (see [LanName]); the LAN page answers as `<lanName>.local`. [SettingsRepository] fills
     * in the default made from the phone's name when none is stored.
     */
    val lanName: String = LanName.FALLBACK,
    val hapticFeedback: HapticFeedback = HapticFeedback.DEFAULT,
) {
    /** Full refresh every N page flips; dark theme ghosts more, so its default is lower. */
    val flashEveryNFlips: Int
        get() = flashEveryNFlipsOverride ?: defaultFlashEveryNFlips(theme)

    companion object {
        const val DEFAULT_FLASH_EVERY_N_FLIPS_LIGHT = 10
        const val DEFAULT_FLASH_EVERY_N_FLIPS_DARK = 5
        val FLASH_EVERY_N_FLIPS_RANGE = 1..100

        private val LINE_BREAKS = Regex("\r\n|[\r\n\u2028\u2029\u0085]")

        /** Replaces every line break with one space. Does not trim: callers run per keystroke. */
        fun singleLineFooter(text: String): String = text.replace(LINE_BREAKS, " ")

        fun defaultFlashEveryNFlips(theme: ThemeMode): Int = when (theme) {
            ThemeMode.LIGHT -> DEFAULT_FLASH_EVERY_N_FLIPS_LIGHT
            ThemeMode.DARK -> DEFAULT_FLASH_EVERY_N_FLIPS_DARK
        }
    }
}

/** Outcome of [SettingsRepository.addFavorite]. */
enum class AddFavoriteResult { ADDED, ALREADY_FAVORITE, LIMIT_REACHED, HIDDEN }
