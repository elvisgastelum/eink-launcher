package com.elvisgastelum.einklauncher.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/** Opt-in accessibility service used only to perform global actions. Stub; MVP-48 fills it. */
class LauncherAccessibilityService : AccessibilityService() {
    // Subscribes to no events and reads no window content.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
