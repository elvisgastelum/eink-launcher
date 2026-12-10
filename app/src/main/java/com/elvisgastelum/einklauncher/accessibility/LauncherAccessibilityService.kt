package com.elvisgastelum.einklauncher.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Opt-in accessibility service used only to perform global actions.
 *
 * It ignores every event and never reads windows, nodes or any screen content.
 */
class LauncherAccessibilityService : AccessibilityService() {
    // One stable instance so disconnect matches the performer that connected.
    private val performer = GlobalActionPerformer { performGlobalAction(it) }

    public override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityConnection.process.connect(performer)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        AccessibilityConnection.process.disconnect(performer)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        AccessibilityConnection.process.disconnect(performer)
        super.onDestroy()
    }

    // Ignores all events: nothing is read from the event or the screen.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
