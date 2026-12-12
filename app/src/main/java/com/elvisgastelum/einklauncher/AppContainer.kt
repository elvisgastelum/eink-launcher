package com.elvisgastelum.einklauncher

import android.content.Context
import com.elvisgastelum.einklauncher.accessibility.AccessibilitySystemActions
import com.elvisgastelum.einklauncher.accessibility.SystemActions
import com.elvisgastelum.einklauncher.data.DataModule
import com.elvisgastelum.einklauncher.data.apps.AppCatalog
import com.elvisgastelum.einklauncher.data.apps.AppLauncher
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.DomainModule
import com.elvisgastelum.einklauncher.eink.EinkModule
import com.elvisgastelum.einklauncher.eink.RefreshController
import com.elvisgastelum.einklauncher.lan.AndroidWifiWatcher
import com.elvisgastelum.einklauncher.lan.LanFileServer
import com.elvisgastelum.einklauncher.lan.LanSharingController
import com.elvisgastelum.einklauncher.lan.WifiWatcher
import com.elvisgastelum.einklauncher.lan.asControl
import com.elvisgastelum.einklauncher.notifications.NotificationListenerSource
import com.elvisgastelum.einklauncher.notifications.NotificationStatusSource
import com.elvisgastelum.einklauncher.ui.lan.AndroidNotificationAccess
import com.elvisgastelum.einklauncher.ui.lan.AndroidWifiNameAccess
import com.elvisgastelum.einklauncher.ui.lan.NotificationAccess
import com.elvisgastelum.einklauncher.ui.lan.WifiNameAccess
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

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

    /** The single tasks repository; backed by the one `TasksDataStore`. */
    val tasksRepository: TasksRepository by lazy { TasksRepository(TasksDataStore.get(context)) }

    /** The single app catalog, backed by the launcher apps source. */
    val appCatalog: AppCatalog get() = dataModule.appCatalog

    /** Opens apps without a window animation, through the same LauncherApps source as the catalog. */
    val appLauncher: AppLauncher get() = dataModule.appLauncher

    /** The single refresh controller; MainActivity feeds it the saved settings. */
    val refreshController: RefreshController get() = einkModule.refreshController

    /** Notification counts for the home screen, backed by [LauncherNotificationListener]. */
    val notificationStatusSource: NotificationStatusSource by lazy {
        NotificationListenerSource(settingsRepository.hiddenApps)
    }

    /** Global actions through the accessibility service; connected while the user keeps the service on. */
    val systemActions: SystemActions by lazy { AccessibilitySystemActions() }

    /**
     * The LAN file server for all of shared storage. It listens only while [lanSharing] has started it, announced as
     * the `<name>.local` stored in settings when it starts (read on the sharing worker thread, never the main one).
     * Its hub counts open tasks with [TasksRepository.counts], the counts home shows, read on a connection thread.
     */
    val lanFileServer: LanFileServer by lazy {
        LanFileServer.forDevice(
            context,
            taskCounts = { runBlocking { withTimeoutOrNull(HUB_TASK_COUNTS_TIMEOUT_MS) { tasksRepository.counts.first() } } },
        ) { runBlocking { settingsRepository.settings.first().lanName } }
    }

    /** The phone's Wi-Fi, for the LAN sharing screen and for stopping sharing when the Wi-Fi goes or changes. */
    val wifiWatcher: WifiWatcher by lazy { AndroidWifiWatcher(context) }

    /**
     * The one LAN sharing controller: starts and stops [lanFileServer] in order and watches [wifiWatcher] and the idle
     * time. The LAN sharing screen, its notification and the sharing service (`LanSharingService`) all use it.
     */
    val lanSharing: LanSharingController by lazy { LanSharingController(lanFileServer.asControl(), wifiWatcher) }

    /** The location access the LAN sharing screen asks for only to show the Wi-Fi name; one per process. */
    val wifiNameAccess: WifiNameAccess by lazy { AndroidWifiNameAccess(context) }

    /** The permission Start sharing asks for so the sharing notification shows; one per process. */
    val notificationAccess: NotificationAccess by lazy { AndroidNotificationAccess(context) }
}

/** How long the LAN hub waits for the task counts before it opens without them. */
private const val HUB_TASK_COUNTS_TIMEOUT_MS = 2_000L
