package com.elvisgastelum.einklauncher.notifications

import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Stub [NotificationStatusSource]: always [NotificationStatus.Unavailable]. MVP-47 fills it with
 * the counts from [LauncherNotificationListener], excluding the [hiddenApps].
 */
class NotificationListenerSource(private val hiddenApps: Flow<Set<AppKey>>) : NotificationStatusSource {
    override val status: StateFlow<NotificationStatus> = MutableStateFlow(NotificationStatus.Unavailable)
}
