package com.elvisgastelum.einklauncher.accessibility

import android.accessibilityservice.AccessibilityService
import kotlinx.coroutines.flow.StateFlow

/** [SystemActions] backed by the opt-in accessibility service; enabled only while it is connected. */
class AccessibilitySystemActions(
    private val connection: AccessibilityConnection = AccessibilityConnection.process,
) : SystemActions {
    override val isEnabled: StateFlow<Boolean> = connection.isConnected

    override fun perform(action: GlobalAction): Boolean {
        val id = when (action) {
            GlobalAction.RECENT_APPS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            GlobalAction.LOCK_SCREEN -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            GlobalAction.NOTIFICATIONS_PANEL -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        }
        return connection.perform(id)
    }
}
