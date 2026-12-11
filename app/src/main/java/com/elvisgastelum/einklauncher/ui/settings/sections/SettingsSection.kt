package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import kotlinx.coroutines.CoroutineScope

/** One line of the settings list. */
sealed interface SettingRow {
    /** A line whose tap does [onClick]; the label already carries the current value. */
    data class Item(val label: String, val onClick: () -> Unit) : SettingRow

    /** The flash-interval line: a label with "-" and "+" text buttons. */
    data class Stepper(val label: String, val onMinus: () -> Unit, val onPlus: () -> Unit) : SettingRow
}

/**
 * What a section's rows can use: the [repository] to write, the current [settings] (for labels), a
 * [scope] for writes, the installed [apps] (to name an app in a label; empty by default), and [openSubPage]
 * to open one of this section's own sub-pages by its key. [apps] sits before [openSubPage] so a trailing
 * lambda still binds to it.
 */
class SettingsSectionScope(
    val repository: SettingsRepository,
    val settings: LauncherSettings,
    val scope: CoroutineScope,
    val apps: List<AppEntry> = emptyList(),
    val openSubPage: (page: String) -> Unit,
)

/**
 * What a section's sub-page can use: the [repository], the current [settings], the installed [apps],
 * [onBack] to return to the main list, and the [modifier] it must apply to its root.
 */
class SettingsSubPageScope(
    val repository: SettingsRepository,
    val settings: LauncherSettings,
    val apps: List<AppEntry>,
    val onBack: () -> Unit,
    val modifier: Modifier,
)

/**
 * A group of settings rows, plus the full-screen sub-pages those rows can open. The settings screen
 * only knows this type, so a feature adds rows or sub-pages by editing its own section file.
 *
 * [id] must be unique among the sections and contain no '/'. [rows] appear on the main list in
 * section order; a row opens a sub-page with `openSubPage(key)`. The sub-page registered under that
 * key in [subPages] is drawn full screen instead of the list; Back (system or its own [SettingsSubPageScope.onBack])
 * returns to the main list on the same page.
 */
class SettingsSection(
    val id: String,
    val rows: @Composable SettingsSectionScope.() -> List<SettingRow> = { emptyList() },
    val subPages: Map<String, @Composable SettingsSubPageScope.() -> Unit> = emptyMap(),
) {
    init {
        require(id.isNotBlank() && '/' !in id) { "Section id must be non-blank and contain no '/': \"$id\"" }
    }
}

/** The route of [page] in the section [sectionId]: "$sectionId/$page". */
internal fun settingsRoute(sectionId: String, page: String): String = "$sectionId/$page"

/** Splits a route at its first '/' into the section id and page key, or null when it has no '/'. */
internal fun parseSettingsRoute(route: String): Pair<String, String>? {
    val slash = route.indexOf('/')
    return if (slash < 0) null else route.substring(0, slash) to route.substring(slash + 1)
}
