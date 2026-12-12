package com.elvisgastelum.einklauncher.data

import android.content.Context
import com.elvisgastelum.einklauncher.data.apps.AndroidLauncherAppsSource
import com.elvisgastelum.einklauncher.data.apps.AppCatalog
import com.elvisgastelum.einklauncher.data.apps.AppLauncher
import com.elvisgastelum.einklauncher.data.settings.DeviceNameSource
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Data layer wiring: the process-wide settings repository, app catalog and app launcher. */
class DataModule(context: Context) {
    private val appContext = context.applicationContext

    // Lives as long as the process; the catalog and its uninstall cleanup collect here.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(SettingsDataStore.get(appContext), DeviceNameSource.android(appContext))
    }

    // One LauncherApps wrapper lists apps for the catalog and starts them for the launcher.
    private val launcherAppsSource by lazy { AndroidLauncherAppsSource(appContext) }

    val appCatalog: AppCatalog by lazy {
        AppCatalog(
            source = launcherAppsSource,
            settings = settingsRepository,
            ownPackageName = appContext.packageName,
            scope = scope,
        )
    }

    val appLauncher: AppLauncher by lazy { AppLauncher(launcherAppsSource) }
}
