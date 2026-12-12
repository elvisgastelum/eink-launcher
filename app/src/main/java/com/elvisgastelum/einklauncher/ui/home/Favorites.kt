package com.elvisgastelum.einklauncher.ui.home

import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.domain.paging.Paging
import kotlinx.coroutines.flow.first
import kotlin.math.abs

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

/** Home shows at most this many favorites on a page, however many rows the text size fits (owner, 2026-12-12). */
const val MAX_FAVORITES_PER_PAGE = 9

/**
 * Favorites on one home page: as many rows [rowHeightPx] tall as [availableHeightPx] fits ([Paging.rowsPerPage], at
 * least 1), and at most [MAX_FAVORITES_PER_PAGE].
 */
fun favoriteRowsPerPage(availableHeightPx: Int, rowHeightPx: Int): Int =
    Paging.rowsPerPage(availableHeightPx, rowHeightPx).coerceAtMost(MAX_FAVORITES_PER_PAGE)

/** The [items] shown on [page] (0-based) at [rowsPerPage] rows each; empty when the page is out of range. */
fun <T> favoritesOnPage(items: List<T>, page: Int, rowsPerPage: Int): List<T> {
    if (page < 0 || rowsPerPage <= 0) return emptyList()
    return items.drop(page * rowsPerPage).take(rowsPerPage)
}

/**
 * How many single steps [key] takes in the [saved] order (moveFavoriteUp for a negative [direction],
 * moveFavoriteDown otherwise) to move one place among the favorites [shown] on home: past its neighbour
 * there, together with any saved favorite between them that home does not show (an app that is gone or
 * not loaded). 0 when it is already first (up) or last (down) on home, or not shown at all.
 */
fun favoriteMoveSteps(saved: List<AppKey>, shown: List<AppKey>, key: AppKey, direction: Int): Int {
    val at = shown.indexOf(key)
    if (at < 0) return 0
    val neighbour = shown.getOrNull(if (direction < 0) at - 1 else at + 1) ?: return 0
    val from = saved.indexOf(key)
    val to = saved.indexOf(neighbour)
    if (from < 0 || to < 0) return 0
    return abs(to - from)
}

/**
 * Moves [key] one place up (negative [direction]) or down among the favorites home shows from [apps]
 * (see [favoriteMoveSteps]), saving each single step through [repository] as it goes.
 */
suspend fun moveShownFavorite(repository: SettingsRepository, apps: List<AppEntry>, key: AppKey, direction: Int) {
    val saved = repository.favorites.first()
    val shown = resolveFavorites(saved, apps).map { it.key }
    repeat(favoriteMoveSteps(saved, shown, key, direction)) {
        if (direction < 0) repository.moveFavoriteUp(key) else repository.moveFavoriteDown(key)
    }
}
