package com.elvisgastelum.einklauncher.ui.launcheractions

import androidx.compose.runtime.staticCompositionLocalOf
import com.elvisgastelum.einklauncher.accessibility.GlobalAction
import com.elvisgastelum.einklauncher.accessibility.SystemActions
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import com.elvisgastelum.einklauncher.ui.permissions.OptInService

/** Runs one [LauncherAction]. */
fun interface LauncherActionRunner {
    fun run(action: LauncherAction)
}

/** The one shared runner screens use to run an action (provided by LauncherNavHost). */
val LocalLauncherActionRunner = staticCompositionLocalOf { LauncherActionRunner { } }

/**
 * Runs actions against the launcher: navigation through [navigator], apps through [launch],
 * and system actions through [systemActions]. A system action that cannot run (service off or
 * the action failed) opens the accessibility permission page instead.
 */
class NavigatingActionRunner(
    private val navigator: LauncherNavigator,
    private val apps: () -> List<AppEntry>,
    private val launch: (AppEntry) -> Unit,
    private val flash: () -> Unit,
    private val systemActions: SystemActions,
) : LauncherActionRunner {
    override fun run(action: LauncherAction) {
        when (action) {
            LauncherAction.RefreshScreen -> flash()
            is LauncherAction.OpenApp -> apps().firstOrNull { it.key == action.app }?.let(launch)
            LauncherAction.AppList -> navigator.openList()
            LauncherAction.Search -> navigator.openSearch()
            LauncherAction.Settings -> navigator.openSettings()
            LauncherAction.Tasks -> navigator.openTasks()
            LauncherAction.RecentApps -> perform(GlobalAction.RECENT_APPS)
            LauncherAction.LockScreen -> perform(GlobalAction.LOCK_SCREEN)
            LauncherAction.NotificationsPanel -> perform(GlobalAction.NOTIFICATIONS_PANEL)
            LauncherAction.DoNothing -> Unit
        }
    }

    private fun perform(action: GlobalAction) {
        if (systemActions.isEnabled.value && systemActions.perform(action)) return
        navigator.openPermission(OptInService.ACCESSIBILITY)
    }
}
