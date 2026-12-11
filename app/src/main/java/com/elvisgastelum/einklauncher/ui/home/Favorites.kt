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

/** Number of favorites pages for [count] favorites at [rowsPerPage] rows each; at least 1, even when empty. */
fun favoritePageCount(count: Int, rowsPerPage: Int): Int {
    if (count <= 0 || rowsPerPage <= 0) return 1
    return (count + rowsPerPage - 1) / rowsPerPage
}

/** The [items] shown on [page] (0-based) at [rowsPerPage] rows each; empty when the page is out of range. */
fun <T> favoritesOnPage(items: List<T>, page: Int, rowsPerPage: Int): List<T> {
    if (page < 0 || rowsPerPage <= 0) return emptyList()
    return items.drop(page * rowsPerPage).take(rowsPerPage)
}
