package com.elvisgastelum.einklauncher.ui.home

import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesTest {
    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)

    private fun app(name: String, hidden: Boolean = false) =
        AppEntry(key(name), label = name, isSystemApp = false, isHidden = hidden)

    @Test
    fun keepsFavoriteOrderNotCatalogOrder() {
        val apps = listOf(app("a"), app("b"), app("c"))
        val result = resolveFavorites(listOf(key("c"), key("a"), key("b")), apps)
        assertEquals(listOf("c", "a", "b"), result.map { it.label })
    }

    @Test
    fun skipsHiddenApps() {
        val apps = listOf(app("a"), app("b", hidden = true), app("c"))
        val result = resolveFavorites(listOf(key("a"), key("b"), key("c")), apps)
        assertEquals(listOf("a", "c"), result.map { it.label })
    }

    @Test
    fun skipsKeysNotInTheCatalog() {
        val result = resolveFavorites(listOf(key("gone"), key("a")), listOf(app("a")))
        assertEquals(listOf("a"), result.map { it.label })
    }

    @Test
    fun dedupesRepeatedKeys() {
        val result = resolveFavorites(listOf(key("a"), key("b"), key("a")), listOf(app("a"), app("b")))
        assertEquals(listOf("a", "b"), result.map { it.label })
    }

    @Test
    fun capsAtMaxFavorites() {
        val names = (1..SettingsRepository.MAX_FAVORITES + 2).map { "app$it" }
        val result = resolveFavorites(names.map(::key), names.map { app(it) })
        assertEquals(SettingsRepository.MAX_FAVORITES, result.size)
        assertEquals(names.take(SettingsRepository.MAX_FAVORITES), result.map { it.label })
    }

    @Test
    fun keepsTwentyFourAndDropsTheTwentyFifth() {
        val names = (1..25).map { "app$it" }
        val result = resolveFavorites(names.map(::key), names.map { app(it) })
        assertEquals(24, result.size)
        assertEquals(names.take(24), result.map { it.label })
    }

    @Test
    fun emptyInputsGiveNothing() {
        assertEquals(emptyList<AppEntry>(), resolveFavorites(emptyList(), listOf(app("a"))))
        assertEquals(emptyList<AppEntry>(), resolveFavorites(listOf(key("a")), emptyList()))
    }

    @Test
    fun pageCountIsAtLeastOneAndRoundsUp() {
        assertEquals(1, favoritePageCount(0, 5))
        assertEquals(1, favoritePageCount(5, 5))
        assertEquals(2, favoritePageCount(6, 5))
        assertEquals(5, favoritePageCount(24, 5))
    }

    @Test
    fun rowsPerPageStopAtNineFavorites() {
        assertEquals(9, favoriteRowsPerPage(1000, 50))
        assertEquals(9, favoriteRowsPerPage(450, 50))
        assertEquals(8, favoriteRowsPerPage(449, 50))
        assertEquals(1, favoriteRowsPerPage(0, 50))
        assertEquals(9, MAX_FAVORITES_PER_PAGE)
    }

    @Test
    fun favoritesOnPageSlicesAndLastPageIsPartial() {
        val items = (1..24).toList()
        assertEquals(listOf(1, 2, 3, 4, 5), favoritesOnPage(items, 0, 5))
        assertEquals(listOf(6, 7, 8, 9, 10), favoritesOnPage(items, 1, 5))
        assertEquals(listOf(21, 22, 23, 24), favoritesOnPage(items, 4, 5))
    }

    @Test
    fun favoritesOnPageOutOfRangeIsEmpty() {
        val items = (1..24).toList()
        assertEquals(emptyList<Int>(), favoritesOnPage(items, 5, 5))
        assertEquals(emptyList<Int>(), favoritesOnPage(items, -1, 5))
        assertEquals(emptyList<Int>(), favoritesOnPage(emptyList<Int>(), 0, 5))
    }

    @Test
    fun moveStepIsOnePlaceWhenHomeShowsEverySavedFavorite() {
        val saved = listOf(key("a"), key("b"), key("c"))
        assertEquals(1, favoriteMoveSteps(saved, saved, key("b"), -1))
        assertEquals(1, favoriteMoveSteps(saved, saved, key("b"), +1))
    }

    @Test
    fun moveStepPassesSavedFavoritesThatHomeDoesNotShow() {
        // "x" and "y" are saved but not on home (an app that is gone or not loaded): one tap passes them too.
        val saved = listOf(key("a"), key("x"), key("y"), key("b"), key("c"))
        val shown = listOf(key("a"), key("b"), key("c"))
        assertEquals(3, favoriteMoveSteps(saved, shown, key("b"), -1))
        assertEquals(1, favoriteMoveSteps(saved, shown, key("b"), +1))
        assertEquals(3, favoriteMoveSteps(saved, shown, key("a"), +1))
    }

    @Test
    fun noMoveStepPastTheEndsOrForAFavoriteHomeDoesNotShow() {
        val saved = listOf(key("a"), key("x"), key("b"))
        val shown = listOf(key("a"), key("b"))
        assertEquals(0, favoriteMoveSteps(saved, shown, key("a"), -1))
        assertEquals(0, favoriteMoveSteps(saved, shown, key("b"), +1))
        assertEquals(0, favoriteMoveSteps(saved, shown, key("x"), -1))
        assertEquals(0, favoriteMoveSteps(saved, shown, key("x"), +1))
        assertEquals(0, favoriteMoveSteps(saved, shown, key("zzz"), +1))
    }
}
