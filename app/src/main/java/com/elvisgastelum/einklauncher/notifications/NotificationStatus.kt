package com.elvisgastelum.einklauncher.notifications

import kotlinx.coroutines.flow.StateFlow

/**
 * An app that has posted notifications. [userSerial] matches `AppKey.userSerial`, the value of
 * `UserManager.getSerialNumberForUser`.
 */
data class NotificationApp(val packageName: String, val userSerial: Long)

/** What the launcher knows about active notifications. */
sealed interface NotificationStatus {
    /** The notification access is not granted or the listener is not connected. */
    data object Unavailable : NotificationStatus

    /** [total] active notifications from the visible [apps]. */
    data class Available(val total: Int, val apps: Set<NotificationApp>) : NotificationStatus
}

/** Source of the current [NotificationStatus]. */
interface NotificationStatusSource {
    val status: StateFlow<NotificationStatus>
}
