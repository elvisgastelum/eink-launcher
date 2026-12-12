package com.elvisgastelum.einklauncher.ui.lan

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings

/**
 * True when the launcher has All files access, which reading and writing all of shared storage needs. When Android
 * cannot answer, the launcher counts as having no access, so nothing is shared.
 */
fun hasAllFilesAccess(): Boolean = try {
    Environment.isExternalStorageManager()
} catch (_: RuntimeException) {
    false
}

/**
 * Opens Android's All files access page for the launcher, or the list of every app's access when this phone has no
 * page for one app. False (never an exception) when it has neither.
 */
fun openAllFilesAccess(context: Context): Boolean = startFirst(
    context,
    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", context.packageName, null)),
    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
)

/** Opens Android's Wi-Fi settings; false (never an exception) when the phone cannot show them. */
fun openWifiSettings(context: Context): Boolean = startFirst(context, Intent(Settings.ACTION_WIFI_SETTINGS))

/**
 * Opens Android's settings page for the launcher (App info), where its permissions are allowed or refused; false (never
 * an exception) when the phone cannot show it.
 */
fun openAppSettings(context: Context): Boolean = startFirst(
    context,
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
)

private fun startFirst(context: Context, vararg intents: Intent): Boolean {
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: ActivityNotFoundException) {
            // Try the next page.
        } catch (_: SecurityException) {
            // Try the next page.
        }
    }
    return false
}
