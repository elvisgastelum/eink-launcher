package com.elvisgastelum.einklauncher.ui.permissions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** The Android settings screen where the user turns [service] on. */
fun settingsIntent(service: OptInService): Intent {
    val action = when (service) {
        OptInService.NOTIFICATION_LISTENER -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
        OptInService.ACCESSIBILITY -> Settings.ACTION_ACCESSIBILITY_SETTINGS
    }
    return Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** Opens the settings screen for [service]; false (never an exception) when the device cannot show it. */
fun openServiceSettings(context: Context, service: OptInService): Boolean = try {
    context.startActivity(settingsIntent(service))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
