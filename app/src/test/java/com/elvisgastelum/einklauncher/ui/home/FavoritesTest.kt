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
}
