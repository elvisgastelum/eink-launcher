package com.elvisgastelum.einklauncher.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException

/**
 * Launcher settings and per-app overrides backed by one Preferences DataStore.
 *
 * Storage format (stable; changing a key name or encoding loses user data):
 * - enums are stored by their `storageId`, booleans and ints natively;
 * - favorites are one string of [AppKey.serialized] values joined by '\n', in display order;
 * - hidden apps are a string set of [AppKey.serialized];
 * - each custom label is its own string key `label:<AppKey.serialized>`.
 * - `action:<gesture>` keys hold the gesture bindings of earlier versions. Gestures are fixed now, so nothing
 *   reads or writes them; they stay in the store exactly as saved (no migration, no deletion).
 * Unknown or malformed stored values decode to defaults and are dropped on the next write.
 */
class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
    private val deviceName: DeviceNameSource = DeviceNameSource { null },
) {
    // A read failure must not crash the home screen: show defaults once, then keep retrying with
    // backoff so long-lived collectors pick up the real values when the file is readable again.
    private val preferences: Flow<Preferences> = dataStore.data.retryWhen { error, attempt ->
        if (error !is IOException) return@retryWhen false
        if (attempt == 0L) emit(emptyPreferences())
        delay((READ_RETRY_BASE_MS shl attempt.coerceAtMost(5L).toInt()).coerceAtMost(READ_RETRY_MAX_MS))
        true
    }

    // The phone-made default name follows a renamed phone while the settings are collected.
    val settings: Flow<LauncherSettings> =
        combine(preferences, deviceName.changes().onStart { emit(Unit) }) { prefs, _ -> readSettings(prefs) }
            .distinctUntilChanged()
    val favorites: Flow<List<AppKey>> = preferences.map(::readFavorites).distinctUntilChanged()
    val hiddenApps: Flow<Set<AppKey>> = preferences.map(::readHidden).distinctUntilChanged()
    val customLabels: Flow<Map<AppKey, String>> = preferences.map(::readLabels).distinctUntilChanged()

    suspend fun setTextSize(value: TextSize) = edit { it[Keys.TEXT_SIZE] = value.storageId }
    suspend fun setTheme(value: ThemeMode) = edit { it[Keys.THEME] = value.storageId }
    suspend fun setTypeface(value: LauncherTypeface) = edit { it[Keys.TYPEFACE] = value.storageId }
    suspend fun setClockFormat(value: ClockFormat) = edit { it[Keys.CLOCK_FORMAT] = value.storageId }
    suspend fun setShowDate(value: Boolean) = edit { it[Keys.SHOW_DATE] = value }
    suspend fun setRefreshFlash(value: Boolean) = edit { it[Keys.REFRESH_FLASH] = value }

    /** Null clears the override; non-null must be in [LauncherSettings.FLASH_EVERY_N_FLIPS_RANGE]. */
    suspend fun setFlashEveryNFlips(value: Int?) {
        require(value == null || value in LauncherSettings.FLASH_EVERY_N_FLIPS_RANGE) {
            "flashEveryNFlips must be in ${LauncherSettings.FLASH_EVERY_N_FLIPS_RANGE}, was $value"
        }
        edit { if (value == null) it.remove(Keys.FLASH_EVERY_N_FLIPS) else it[Keys.FLASH_EVERY_N_FLIPS] = value }
    }

    suspend fun setFirstRunDone(value: Boolean) = edit { it[Keys.FIRST_RUN_DONE] = value }
    suspend fun setAppRowLayout(value: AppRowLayout) = edit { it[Keys.APP_ROW_LAYOUT] = value.storageId }
    suspend fun setShowNotificationCount(value: Boolean) = edit { it[Keys.SHOW_NOTIFICATION_COUNT] = value }
    suspend fun setShowNotificationBadges(value: Boolean) = edit { it[Keys.SHOW_NOTIFICATION_BADGES] = value }
    suspend fun setTasksOnHome(value: TasksOnHome) = edit { it[Keys.TASKS_ON_HOME] = value.storageId }
    suspend fun setHapticFeedback(value: HapticFeedback) = edit { it[Keys.HAPTIC_FEEDBACK] = value.storageId }

    /**
     * Stores the [LanName.normalize]d [value] and returns true, or stores nothing and returns false when it is not
     * valid. Saving the default made from the phone's name removes the stored name instead, so the name keeps
     * following the phone; the default is never stored.
     */
    suspend fun setLanName(value: String): Boolean {
        val name = LanName.validOrNull(value) ?: return false
        val isDefault = name == defaultLanName()
        edit { if (isDefault) it.remove(Keys.LAN_NAME) else it[Keys.LAN_NAME] = name }
        return true
    }

    /** Stored as a single line; an empty result removes the key. Not trimmed (called per keystroke). */
    suspend fun setFooterNote(value: String) = edit {
        val line = LauncherSettings.singleLineFooter(value)
        if (line.isEmpty()) it.remove(Keys.FOOTER_NOTE) else it[Keys.FOOTER_NOTE] = line
    }

    suspend fun addFavorite(key: AppKey): AddFavoriteResult {
        var result = AddFavoriteResult.ADDED
        edit { prefs ->
            val current = readFavorites(prefs)
            result = when {
                key in current -> AddFavoriteResult.ALREADY_FAVORITE
                key in readHidden(prefs) -> AddFavoriteResult.HIDDEN
                current.size >= MAX_FAVORITES -> AddFavoriteResult.LIMIT_REACHED
                else -> AddFavoriteResult.ADDED.also { writeFavorites(prefs, current + key) }
            }
        }
        return result
    }

    suspend fun removeFavorite(key: AppKey) = edit { prefs ->
        val current = readFavorites(prefs)
        if (key in current) writeFavorites(prefs, current - key)
    }

    /**
     * Forgets an uninstalled package in one profile: drops every favorite, hidden flag and custom
     * label whose component belongs to [packageName] and whose profile is [userSerial], in one
     * atomic edit. The same package in other profiles keeps its data. Saved `action:` keys of
     * earlier versions are left alone, even one naming the removed app. Call it only for a real
     * package-removed event, never for an app that is merely missing, unavailable or suspended.
     */
    suspend fun removeAppDataForPackage(packageName: String, userSerial: Long) = edit { prefs ->
        fun matches(key: AppKey) =
            key.userSerial == userSerial && key.componentName()?.packageName == packageName

        val favorites = readFavorites(prefs)
        val keptFavorites = favorites.filterNot(::matches)
        if (keptFavorites.size != favorites.size) writeFavorites(prefs, keptFavorites)

        val hidden = readHidden(prefs)
        val keptHidden = hidden.filterNot(::matches)
        if (keptHidden.size != hidden.size) {
            prefs[Keys.HIDDEN] = keptHidden.mapTo(mutableSetOf()) { it.serialized }
        }

        // Remove by the stored key name, which may not round-trip through AppKey.serialized.
        prefs.asMap().keys
            .filter { pref ->
                pref.name.startsWith(LABEL_PREFIX) &&
                    AppKey.parse(pref.name.removePrefix(LABEL_PREFIX))?.let(::matches) == true
            }
            .forEach { prefs.remove(it) }
    }

    suspend fun moveFavoriteUp(key: AppKey) = moveFavorite(key, -1)
    suspend fun moveFavoriteDown(key: AppKey) = moveFavorite(key, +1)

    /** Hiding also removes [key] from favorites in the same write; unhiding does not restore it. */
    suspend fun setHidden(key: AppKey, hidden: Boolean) = edit { prefs ->
        val hiddenSet = readHidden(prefs)
        if (hidden) {
            prefs[Keys.HIDDEN] = (hiddenSet + key).mapTo(mutableSetOf()) { it.serialized }
            val current = readFavorites(prefs)
            if (key in current) writeFavorites(prefs, current - key)
        } else {
            prefs[Keys.HIDDEN] = (hiddenSet - key).mapTo(mutableSetOf()) { it.serialized }
        }
    }

    /** Null or blank clears the label. */
    suspend fun setCustomLabel(key: AppKey, label: String?) = edit { prefs ->
        val prefKey = labelKey(key)
        if (label.isNullOrBlank()) prefs.remove(prefKey) else prefs[prefKey] = label
    }

    private suspend fun moveFavorite(key: AppKey, delta: Int) = edit { prefs ->
        val current = readFavorites(prefs).toMutableList()
        val from = current.indexOf(key)
        val to = from + delta
        if (from >= 0 && to in current.indices) {
            current.add(to, current.removeAt(from))
            writeFavorites(prefs, current)
        }
    }

    // Every mutation is one DataStore.edit, which is atomic and serialized across callers.
    private suspend fun edit(transform: (MutablePreferences) -> Unit) {
        dataStore.edit { transform(it) }
    }

    private fun readSettings(prefs: Preferences) = LauncherSettings(
        textSize = TextSize.fromStorageId(prefs[Keys.TEXT_SIZE]),
        theme = ThemeMode.fromStorageId(prefs[Keys.THEME]),
        typeface = LauncherTypeface.fromStorageId(prefs[Keys.TYPEFACE]),
        clockFormat = ClockFormat.fromStorageId(prefs[Keys.CLOCK_FORMAT]),
        showDate = prefs[Keys.SHOW_DATE] ?: true,
        refreshFlash = prefs[Keys.REFRESH_FLASH] ?: false,
        flashEveryNFlipsOverride = prefs[Keys.FLASH_EVERY_N_FLIPS]
            ?.takeIf { it in LauncherSettings.FLASH_EVERY_N_FLIPS_RANGE },
        firstRunDone = prefs[Keys.FIRST_RUN_DONE] ?: false,
        appRowLayout = AppRowLayout.fromStorageId(prefs[Keys.APP_ROW_LAYOUT]),
        footerNote = LauncherSettings.singleLineFooter(prefs[Keys.FOOTER_NOTE] ?: ""),
        showNotificationCount = prefs[Keys.SHOW_NOTIFICATION_COUNT] ?: true,
        showNotificationBadges = prefs[Keys.SHOW_NOTIFICATION_BADGES] ?: true,
        // Added with Tasks; stores written before it load as This week.
        tasksOnHome = TasksOnHome.fromStorageId(prefs[Keys.TASKS_ON_HOME]),
        // Added with MVP-80; while no valid name is stored (stores written before it, or a stored name that is not
        // valid, which is left as stored), the name is the phone-made default, never written.
        lanName = prefs[Keys.LAN_NAME]?.let(LanName::validOrNull) ?: defaultLanName(),
        // Added with MVP-103; stores written before it load as Light.
        hapticFeedback = HapticFeedback.fromStorageId(prefs[Keys.HAPTIC_FEEDBACK]),
    )

    /**
     * The LAN name used while no valid one is stored: made from the phone's own name each time it is read
     * ([settings] reads it again when the phone is renamed) and never stored.
     */
    fun defaultLanName(): String = LanName.fromDeviceName(deviceName.deviceName())

    private fun readFavorites(prefs: Preferences): List<AppKey> =
        prefs[Keys.FAVORITES].orEmpty()
            .split(FAVORITES_SEPARATOR)
            .mapNotNull(AppKey::parse)
            .distinct()
            .take(MAX_FAVORITES)

    private fun writeFavorites(prefs: MutablePreferences, keys: List<AppKey>) {
        if (keys.isEmpty()) {
            prefs.remove(Keys.FAVORITES)
        } else {
            prefs[Keys.FAVORITES] = keys.joinToString(FAVORITES_SEPARATOR) { it.serialized }
        }
    }

    private fun readHidden(prefs: Preferences): Set<AppKey> =
        prefs[Keys.HIDDEN].orEmpty().mapNotNullTo(mutableSetOf(), AppKey::parse)

    private fun readLabels(prefs: Preferences): Map<AppKey, String> =
        prefs.asMap().entries.mapNotNull { (prefKey, value) ->
            val name = prefKey.name
            if (!name.startsWith(LABEL_PREFIX) || value !is String) return@mapNotNull null
            AppKey.parse(name.removePrefix(LABEL_PREFIX))?.let { it to value }
        }.toMap()

    private fun labelKey(key: AppKey) = stringPreferencesKey(LABEL_PREFIX + key.serialized)

    private object Keys {
        val TEXT_SIZE = stringPreferencesKey("text_size")
        val THEME = stringPreferencesKey("theme")
        val TYPEFACE = stringPreferencesKey("typeface")
        val CLOCK_FORMAT = stringPreferencesKey("clock_format")
        val SHOW_DATE = booleanPreferencesKey("show_date")
        // "invert_tap_zones" was retired; old stores may still hold it and it is ignored. Never reuse the name.
        val REFRESH_FLASH = booleanPreferencesKey("refresh_flash")
        val FLASH_EVERY_N_FLIPS = intPreferencesKey("flash_every_n_flips")
        val FIRST_RUN_DONE = booleanPreferencesKey("first_run_done")
        val FAVORITES = stringPreferencesKey("favorites")
        val HIDDEN = stringSetPreferencesKey("hidden_apps")
        val APP_ROW_LAYOUT = stringPreferencesKey("app_row_layout")
        val FOOTER_NOTE = stringPreferencesKey("footer_note")
        val SHOW_NOTIFICATION_COUNT = booleanPreferencesKey("show_notification_count")
        val SHOW_NOTIFICATION_BADGES = booleanPreferencesKey("show_notification_badges")
        val TASKS_ON_HOME = stringPreferencesKey("tasks_on_home")
        val LAN_NAME = stringPreferencesKey("lan_name")
        val HAPTIC_FEEDBACK = stringPreferencesKey("haptic_feedback")
    }

    companion object {
        const val MAX_FAVORITES = 24
        private const val FAVORITES_SEPARATOR = "\n"
        private const val LABEL_PREFIX = "label:"
        private const val READ_RETRY_BASE_MS = 500L
        private const val READ_RETRY_MAX_MS = 15_000L
    }
}
