package com.elvisgastelum.einklauncher.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.eink.RefreshEvent
import com.elvisgastelum.einklauncher.ui.actions.ActionSheet
import com.elvisgastelum.einklauncher.ui.firstrun.FirstRunScreen
import com.elvisgastelum.einklauncher.ui.home.HomeScreen
import com.elvisgastelum.einklauncher.ui.home.resolveFavorites
import com.elvisgastelum.einklauncher.ui.list.AppListScreen
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.launch

/**
 * Shows the current [Destination] and the action sheet on top of it. Screens swap in one frame
 * with plain `when` branches: no transitions. Back always stays inside the launcher.
 *
 * [settings] and [apps] are null until they first load; nothing but the background is drawn
 * before [settings] is known, so first run never flickers past. Hidden apps never reach home
 * or the list.
 */
@Composable
fun LauncherNavHost(
    navigator: LauncherNavigator,
    settings: LauncherSettings?,
    apps: List<AppEntry>?,
    favorites: List<AppKey>,
    repository: SettingsRepository,
    onLaunch: (AppEntry) -> Unit,
    onRefreshEvent: (RefreshEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val destination by navigator.destination.collectAsState()
    val actionTarget by navigator.actionTarget.collectAsState()
    val scope = rememberCoroutineScope()
    val visibleApps = remember(apps) { apps.orEmpty().filterNot { it.isHidden } }

    // A launcher never finishes on Back; at home the press is swallowed.
    BackHandler { navigator.back() }

    Box(modifier.fillMaxSize().background(EInkTheme.colors.background)) {
        when {
            settings == null -> Unit
            !settings.firstRunDone -> FirstRunScreen(
                repository = repository,
                apps = visibleApps,
                onDone = { scope.launch { repository.setFirstRunDone(true) } },
            )
            else -> when (destination) {
                Destination.HOME -> HomeScreen(
                    favorites = remember(favorites, apps) { resolveFavorites(favorites, apps.orEmpty()) },
                    settings = settings,
                    onLaunch = onLaunch,
                    onLongPress = { navigator.openActions(it.key) },
                    onSwipeUp = navigator::openList,
                    onClockMinute = { onRefreshEvent(RefreshEvent.CLOCK_MINUTE) },
                )
                Destination.LIST -> AppListScreen(
                    apps = visibleApps,
                    settings = settings,
                    onLaunch = onLaunch,
                    onLongPress = { navigator.openActions(it.key) },
                    onOpenSettings = navigator::openSettings,
                    onPageFlip = { onRefreshEvent(RefreshEvent.PAGE_FLIP) },
                )
                Destination.SETTINGS -> SettingsNavigation(
                    repository = repository,
                    settings = settings,
                    apps = apps.orEmpty(),
                    onClose = { navigator.back() },
                )
            }
        }

        val target = actionTarget?.let { key -> apps?.firstOrNull { it.key == key } }
        // The target vanished (uninstalled or hidden elsewhere): close instead of showing a stale sheet.
        LaunchedEffect(actionTarget, apps) {
            if (actionTarget != null && apps != null && target == null) navigator.closeActions()
        }
        if (settings?.firstRunDone == true) {
            ActionSheet(
                target = target,
                isFavorite = target != null && target.key in favorites,
                repository = repository,
                onDismiss = navigator::closeActions,
            )
        }
    }
}
