package com.elvisgastelum.einklauncher.ui.settings.sections

import com.elvisgastelum.einklauncher.ui.settings.about.AboutScreen
import com.elvisgastelum.einklauncher.ui.settings.favorites.FavoritesOrderScreen
import com.elvisgastelum.einklauncher.ui.settings.hidden.HiddenAppsScreen

/** Favorites order, hidden apps and About, each opening its own full-screen sub-page. */
val moreSection = SettingsSection(
    id = "more",
    header = "More",
    rows = {
        listOf(
            SettingRow.Item("Favorites order") { openSubPage("favorites_order") },
            SettingRow.Item("Hidden apps") { openSubPage("hidden_apps") },
            SettingRow.Item("About & licences") { openSubPage("about") },
        )
    },
    subPages = mapOf(
        "favorites_order" to { FavoritesOrderScreen(repository, apps, onBack = onBack, modifier = modifier) },
        "hidden_apps" to { HiddenAppsScreen(repository, apps, onBack = onBack, modifier = modifier) },
        "about" to { AboutScreen(onBack = onBack, modifier = modifier) },
    ),
)
