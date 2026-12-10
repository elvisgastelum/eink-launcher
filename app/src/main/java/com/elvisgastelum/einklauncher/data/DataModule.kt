package com.elvisgastelum.einklauncher.data

import android.content.Context
import com.elvisgastelum.einklauncher.data.apps.AndroidLauncherAppsSource
import com.elvisgastelum.einklauncher.data.apps.AppCatalog
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Data layer wiring: the process-wide settings repository and app catalog. */
class DataModule(context: Context) {
    private val appContext = context.applicationContext

    // Lives as long as the process; the catalog and its uninstall cleanup collect here.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(SettingsDataStore.get(appContext))
    }

    val appCatalog: AppCatalog by lazy {
        AppCatalog(
            source = AndroidLauncherAppsSource(appContext),
            settings = settingsRepository,
            ownPackageName = appContext.packageName,
            scope = scope,
        )
    }
}
