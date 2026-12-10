package com.elvisgastelum.einklauncher

import android.app.Application

/** Application entry point; owns the [AppContainer] for manual dependency wiring. */
class EinkLauncherApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}
