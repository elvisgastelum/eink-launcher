package com.elvisgastelum.einklauncher.ui.home

import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey

/**
 * The home rows: [favorites] in their saved order, resolved against the catalog [apps].
 * Hidden apps and favorites whose app is not installed (or not loaded yet) are skipped;
 * at most [SettingsRepository.MAX_FAVORITES] rows.
 */
fun resolveFavorites(favorites: List<AppKey>, apps: List<AppEntry>): List<AppEntry> {
    val byKey = apps.associateBy { it.key }
    return favorites
        .distinct()
        .mapNotNull { byKey[it] }
        .filterNot { it.isHidden }
        .take(SettingsRepository.MAX_FAVORITES)
}
