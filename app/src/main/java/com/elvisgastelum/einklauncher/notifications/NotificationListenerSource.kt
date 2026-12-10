package com.elvisgastelum.einklauncher.notifications

import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * What the listener reads from one `StatusBarNotification`: nothing else is read or stored.
 * [key] is `StatusBarNotification.key`, used only as an in-memory identity for removal.
 */
data class ActiveNotification(
    val key: String,
    val app: NotificationApp,
    val ongoing: Boolean,
    val groupSummary: Boolean,
) {
    /** Ongoing notifications and group summaries are not counted. */
    val counted: Boolean get() = !ongoing && !groupSummary
}

/**
 * [NotificationStatusSource] fed by [LauncherNotificationListener]. The status is
 * [NotificationStatus.Unavailable] until the listener is connected and again after it disconnects.
 *
 * A package and profile is hidden when ANY of its components is in [hiddenApps]; its notifications
 * are then not counted, and they count again once it is unhidden. The status only changes when the
 * total or the set of apps changes. Hidden apps are only read while someone collects [status]; the
 * listener's notifications are tracked either way. Collect [status]: without a collector its
 * `value` keeps the last computed status and does not follow new notifications.
 */
class NotificationListenerSource(
    hiddenApps: Flow<Set<AppKey>>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : NotificationStatusSource {
    /** Null while unbound; otherwise the counted notifications by key. */
    private val active = MutableStateFlow<Map<String, NotificationApp>?>(null)

    override val status: StateFlow<NotificationStatus> =
        // A hidden-apps read failure must not crash the process or count hidden apps: without a
        // first value the status stays Unavailable; after one, the last hidden set keeps applying.
        combine(active, hiddenApps.catch { }) { notifications, hidden ->
            if (notifications == null) {
                NotificationStatus.Unavailable
            } else {
                val hiddenPackages = hidden.mapNotNullTo(HashSet()) { key ->
                    key.flattenedComponent.substringBefore('/', missingDelimiterValue = "")
                        .takeIf { it.isNotEmpty() }
                        ?.let { NotificationApp(it, key.userSerial) }
                }
                val visible = notifications.values.filter { it !in hiddenPackages }
                NotificationStatus.Available(visible.size, visible.toSet())
            }
        }.stateIn(scope, SharingStarted.WhileSubscribed(), NotificationStatus.Unavailable)

    /** The listener connected with these active notifications. */
    fun onConnected(notifications: Collection<ActiveNotification>) {
        active.value = notifications.filter { it.counted }.associate { it.key to it.app }
    }

    /** A notification was posted or updated; ignored while unbound. */
    fun onPosted(notification: ActiveNotification) {
        active.update { current ->
            when {
                current == null -> null
                notification.counted -> current + (notification.key to notification.app)
                else -> current - notification.key
            }
        }
    }

    /** A notification was removed; ignored while unbound. */
    fun onRemoved(key: String) {
        active.update { current -> current?.minus(key) }
    }

    /** The listener disconnected. */
    fun onDisconnected() {
        active.value = null
    }
}
