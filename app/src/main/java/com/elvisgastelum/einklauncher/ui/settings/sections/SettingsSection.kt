package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.components.MAX_POP_UP_CHOICES
import kotlinx.coroutines.CoroutineScope

/** One line of the settings list. */
sealed interface SettingRow {
    /** A setting whose tap does [onClick] (an On/Off switch, or a row opening a sub-page); [value], when set, shows below [name]. */
    data class Item(val name: String, val value: String? = null, val onClick: () -> Unit) : SettingRow

    /**
     * A setting with a short list of [options]: its value is `options[current]`, and a tap opens a choice pop-up titled
     * [name] with that option underlined; [onChoose] gets the chosen index.
     */
    data class Choice(val name: String, val options: List<String>, val current: Int, val onChoose: (Int) -> Unit) : SettingRow {
        init {
            require(options.size in 1..MAX_POP_UP_CHOICES) {
                "A choice lists 1 to $MAX_POP_UP_CHOICES options, not ${options.size}: \"$name\""
            }
            require(current in options.indices) { "current $current is not an index of the ${options.size} options of \"$name\"" }
        }
    }

    /** The flash interval: [name], then "−", [value] and "+" on the line below. */
    data class Stepper(val name: String, val value: String, val onMinus: () -> Unit, val onPlus: () -> Unit) : SettingRow

    /** A grey line of [text] that cannot be tapped, for a setting that never changes. */
    data class Note(val text: String) : SettingRow
}

/** A [SettingRow.Choice] over every entry of [E] in declaration order, labelled by [label]; [onChoose] gets the chosen entry. */
inline fun <reified E : Enum<E>> choiceRow(
    name: String,
    current: E,
    crossinline label: (E) -> String,
    crossinline onChoose: (E) -> Unit,
): SettingRow.Choice {
    val entries = enumValues<E>()
    return SettingRow.Choice(name, entries.map { label(it) }, current.ordinal) { onChoose(entries[it]) }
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
 * [onBack] to return to the list it was opened from, and the [modifier] it must apply to its root.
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
 * [id] must be unique among the sections and contain no '/'. [header] names the section the rows belong to: the main
 * list shows one row per header, which opens a sub-screen titled with it listing the [rows] of every section with that
 * header, in section order (so two sections can share one sub-screen). A null header puts the section's rows on the main
 * list itself. A row opens a sub-page with `openSubPage(key)`. The sub-page registered under that key in [subPages] is
 * drawn full screen instead of the list; Back (system or its own [SettingsSubPageScope.onBack]) returns to the list it
 * was opened from, on the same page.
 */
class SettingsSection(
    val id: String,
    val header: String? = null,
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
