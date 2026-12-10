package com.elvisgastelum.einklauncher.accessibility

import kotlinx.coroutines.flow.StateFlow

/** System-wide actions the launcher can trigger through the accessibility service. */
enum class GlobalAction { RECENT_APPS, LOCK_SCREEN, NOTIFICATIONS_PANEL }

/** Performs [GlobalAction]s on behalf of the launcher. */
interface SystemActions {
    /** True while the accessibility service is connected. */
    val isEnabled: StateFlow<Boolean>

    /** Returns false when the service is not connected or the action failed; never throws. */
    fun perform(action: GlobalAction): Boolean
}
