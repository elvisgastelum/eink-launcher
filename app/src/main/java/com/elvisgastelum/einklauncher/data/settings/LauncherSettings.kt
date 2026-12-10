package com.elvisgastelum.einklauncher.data.settings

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

/** Global launcher settings. Per-app data (favorites, labels, hidden) lives in its own flows. */
data class LauncherSettings(
    val textSize: TextSize = TextSize.DEFAULT,
    val theme: ThemeMode = ThemeMode.DEFAULT,
    val typeface: LauncherTypeface = LauncherTypeface.DEFAULT,
    val clockFormat: ClockFormat = ClockFormat.DEFAULT,
    val showDate: Boolean = true,
    val invertTapZones: Boolean = false,
    val refreshFlash: Boolean = false,
    /** Explicit user choice; null means "use the default for the current [theme]". */
    val flashEveryNFlipsOverride: Int? = null,
    val firstRunDone: Boolean = false,
) {
    /** Full refresh every N page flips; dark theme ghosts more, so its default is lower. */
    val flashEveryNFlips: Int
        get() = flashEveryNFlipsOverride ?: defaultFlashEveryNFlips(theme)

    companion object {
        const val DEFAULT_FLASH_EVERY_N_FLIPS_LIGHT = 10
        const val DEFAULT_FLASH_EVERY_N_FLIPS_DARK = 5
        val FLASH_EVERY_N_FLIPS_RANGE = 1..100

        fun defaultFlashEveryNFlips(theme: ThemeMode): Int = when (theme) {
            ThemeMode.LIGHT -> DEFAULT_FLASH_EVERY_N_FLIPS_LIGHT
            ThemeMode.DARK -> DEFAULT_FLASH_EVERY_N_FLIPS_DARK
        }
    }
}

/** Outcome of [SettingsRepository.addFavorite]. */
enum class AddFavoriteResult { ADDED, ALREADY_FAVORITE, LIMIT_REACHED, HIDDEN }
