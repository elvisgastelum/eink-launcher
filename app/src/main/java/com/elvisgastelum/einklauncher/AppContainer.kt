package com.elvisgastelum.einklauncher

import android.content.Context
import com.elvisgastelum.einklauncher.data.DataModule
import com.elvisgastelum.einklauncher.data.apps.AppCatalog
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.DomainModule
import com.elvisgastelum.einklauncher.eink.EinkModule

/**
 * Manual dependency wiring; no DI framework. [EinkLauncherApplication] creates exactly one
 * container per process, so the repositories exposed here are process-wide singletons.
 */
class AppContainer(val context: Context) {
    val dataModule = DataModule(context)
    val domainModule = DomainModule()
    val einkModule = EinkModule()

    /** The single settings repository; backed by the one `SettingsDataStore`. */
    val settingsRepository: SettingsRepository get() = dataModule.settingsRepository

    /** The single app catalog, backed by the launcher apps source. */
    val appCatalog: AppCatalog get() = dataModule.appCatalog
}
