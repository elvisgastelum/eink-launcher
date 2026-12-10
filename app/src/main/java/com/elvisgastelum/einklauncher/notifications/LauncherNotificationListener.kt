package com.elvisgastelum.einklauncher.notifications

import android.app.Notification
import android.content.ComponentName
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.elvisgastelum.einklauncher.EinkLauncherApplication

/** Opt-in notification listener that feeds [NotificationListenerSource] with counts only. */
class LauncherNotificationListener : NotificationListenerService() {
    /** Test seam for the rebind request sent on disconnect. */
    internal var rebind: (ComponentName) -> Unit = { requestRebind(it) }

    private val source: NotificationListenerSource?
        get() = runCatching {
            (application as? EinkLauncherApplication)?.container?.notificationStatusSource
                as? NotificationListenerSource
        }.getOrNull()

    override fun onListenerConnected() {
        val source = source ?: return
        val active = runCatching { activeNotifications.orEmpty() }.getOrNull() ?: return
        source.onConnected(active.map(::toActive))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        source?.onPosted(toActive(sbn))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        source?.onRemoved(sbn.key)
    }

    override fun onListenerDisconnected() {
        source?.onDisconnected()
        runCatching { rebind(ComponentName(this, LauncherNotificationListener::class.java)) }
    }

    /**
     * Reads only the key, package, profile, ongoing flag and group-summary flag. The title, text,
     * extras and every other part of the notification are never touched.
     */
    private fun toActive(sbn: StatusBarNotification): ActiveNotification {
        val serial = getSystemService(UserManager::class.java).getSerialNumberForUser(sbn.user)
        return ActiveNotification(
            key = sbn.key,
            app = NotificationApp(sbn.packageName, serial),
            ongoing = sbn.isOngoing,
            groupSummary = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        )
    }
}
