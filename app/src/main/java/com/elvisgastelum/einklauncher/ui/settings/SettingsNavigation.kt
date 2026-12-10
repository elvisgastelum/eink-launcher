package com.elvisgastelum.einklauncher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.settings.about.AboutScreen
import com.elvisgastelum.einklauncher.ui.settings.favorites.FavoritesOrderScreen
import com.elvisgastelum.einklauncher.ui.settings.hidden.HiddenAppsScreen

/** Where the settings flow currently is: the main list or one of its sub-screens. */
enum class SettingsRoute { MAIN, FAVORITES_ORDER, HIDDEN_APPS, ABOUT }

/**
 * Routes the settings rows to their screens. The route survives rotation; Back (system or the
 * screen's own row) on a sub-screen returns to [SettingsRoute.MAIN], and on MAIN leaves
 * the back handling to the caller, which closes settings through [onClose].
 */
@Composable
fun SettingsNavigation(
    repository: SettingsRepository,
    settings: LauncherSettings,
    apps: List<AppEntry>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var route by rememberSaveable { mutableStateOf(SettingsRoute.MAIN) }
    // Hoisted here so the main list's page survives opening a sub-screen and coming back.
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = route != SettingsRoute.MAIN) { route = SettingsRoute.MAIN }
    val back = { route = SettingsRoute.MAIN }
    when (route) {
        SettingsRoute.MAIN -> SettingsScreen(
            repository = repository,
            settings = settings,
            page = page,
            onPageChange = { page = it },
            onClose = onClose,
            onOpenFavoritesOrder = { route = SettingsRoute.FAVORITES_ORDER },
            onOpenHiddenApps = { route = SettingsRoute.HIDDEN_APPS },
            onOpenAbout = { route = SettingsRoute.ABOUT },
            modifier = modifier,
        )
        SettingsRoute.FAVORITES_ORDER -> FavoritesOrderScreen(repository, apps, onBack = back, modifier = modifier)
        SettingsRoute.HIDDEN_APPS -> HiddenAppsScreen(repository, apps, onBack = back, modifier = modifier)
        SettingsRoute.ABOUT -> AboutScreen(onBack = back, modifier = modifier)
    }
}
