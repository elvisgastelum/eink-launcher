package com.elvisgastelum.einklauncher

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Application entry point; owns the [AppContainer] for manual dependency wiring. */
class EinkLauncherApplication : Application() {
    lateinit var container: AppContainer
        private set

    /** The auto clear started by [onCreate]; tests join it before seeding data. */
    internal var startupAutoClear: Job? = null
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
        startupAutoClear = clearOldDoneTasks()
    }

    /**
     * Auto clear runs at every app start and each time Tasks opens; `runAutoClear` already swallows I/O failures.
     * Runs off the main thread, so it never blocks [onCreate].
     */
    internal fun clearOldDoneTasks(): Job = applicationScope.launch { container.tasksRepository.runAutoClear() }
}
