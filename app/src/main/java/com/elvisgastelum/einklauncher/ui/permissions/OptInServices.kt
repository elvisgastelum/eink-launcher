package com.elvisgastelum.einklauncher.ui.permissions

import androidx.compose.runtime.staticCompositionLocalOf
import com.elvisgastelum.einklauncher.accessibility.AccessibilitySystemActions
import com.elvisgastelum.einklauncher.accessibility.SystemActions
import com.elvisgastelum.einklauncher.notifications.NotificationListenerSource
import com.elvisgastelum.einklauncher.notifications.NotificationStatusSource
import kotlinx.coroutines.flow.flowOf

/** The opt-in services screens can read from. */
data class OptInServices(val notificationStatus: NotificationStatusSource, val systemActions: SystemActions)

/**
 * Defaults to the real listener source with no notifications and a disconnected accessibility service,
 * so screens without a provider still render.
 */
val LocalOptInServices = staticCompositionLocalOf {
    OptInServices(NotificationListenerSource(flowOf(emptySet())), AccessibilitySystemActions())
}
