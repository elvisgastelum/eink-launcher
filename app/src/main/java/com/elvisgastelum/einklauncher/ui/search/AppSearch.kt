package com.elvisgastelum.einklauncher.ui.search

import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.search.FuzzyMatcher
import com.elvisgastelum.einklauncher.domain.search.SearchItem
import com.elvisgastelum.einklauncher.domain.search.enterTarget

/** What pressing Enter (the keyboard Go action) does for the current search. */
sealed interface EnterAction {
    /** Launch [app]. */
    data class Launch(val app: AppEntry) : EnterAction

    /** Open the launcher settings. */
    data object OpenSettings : EnterAction

    /** Do nothing: no result, or the result is ambiguous. */
    data object None : EnterAction
}

/**
 * The filtered [apps] in ranked order and the [enter] action for them. [matchesSettings] is true when the query
 * also matches the launcher's Settings entry (always false for a blank query).
 */
data class AppSearchResult(val apps: List<AppEntry>, val enter: EnterAction, val matchesSettings: Boolean = false)

private const val SETTINGS_KEY = -1

/**
 * Searches [apps] (and the launcher's Settings entry) for [query] with [FuzzyMatcher]. A blank
 * query returns [apps] unchanged and [EnterAction.None]. The Enter action follows [enterTarget].
 */
fun searchApps(query: String, apps: List<AppEntry>): AppSearchResult {
    if (query.isBlank()) return AppSearchResult(apps, EnterAction.None)
    val items = apps.mapIndexed { index, app ->
        SearchItem(key = index, label = app.label, hidden = app.isHidden)
    } + SearchItem(key = SETTINGS_KEY, label = "Settings", hidden = false, isSettings = true)
    val results = FuzzyMatcher.match(query, items)
    val matched = results.mapNotNull { result -> apps.getOrNull(result.item.key) }
    val enter = when (val target = enterTarget(results)) {
        null -> EnterAction.None
        else -> if (target.isSettings) {
            EnterAction.OpenSettings
        } else {
            apps.getOrNull(target.key)?.let { EnterAction.Launch(it) } ?: EnterAction.None
        }
    }
    return AppSearchResult(matched, enter, matchesSettings = results.any { it.item.isSettings })
}
