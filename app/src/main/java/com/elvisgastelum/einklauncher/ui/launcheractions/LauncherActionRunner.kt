package com.elvisgastelum.einklauncher.ui.launcheractions

import androidx.compose.runtime.staticCompositionLocalOf
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator

/** Runs one [LauncherAction]. */
fun interface LauncherActionRunner {
    fun run(action: LauncherAction)
}

/** The one shared runner screens use to run an action (provided by LauncherNavHost). */
val LocalLauncherActionRunner = staticCompositionLocalOf { LauncherActionRunner { } }

/** Runs actions against the launcher: navigation through [navigator] and the screen refresh through [flash]. */
class NavigatingActionRunner(
    private val navigator: LauncherNavigator,
    private val flash: () -> Unit,
) : LauncherActionRunner {
    override fun run(action: LauncherAction) {
        when (action) {
            LauncherAction.RefreshScreen -> flash()
            LauncherAction.AppList -> navigator.openList()
            LauncherAction.Settings -> navigator.openSettings()
            LauncherAction.Tasks -> navigator.openTasks()
        }
    }
}
