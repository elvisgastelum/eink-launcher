package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.elvisgastelum.einklauncher.ui.permissions.OptInService
import com.elvisgastelum.einklauncher.ui.permissions.PermissionExplanationScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Notification access (opens its explanation page), and the two switches for the count in the status line and
 * the asterisk badges on favorites.
 */
val notificationSection = SettingsSection(
    id = "notifications",
    header = "Notifications",
    rows = {
        val accessOn = rememberNotificationAccess()
        listOf(
            SettingRow.Item("Notification access", accessOn.onOff()) { openSubPage("access") },
            SettingRow.Item("Count on home", settings.showNotificationCount.onOff()) {
                scope.launch {
                    repository.setShowNotificationCount(!repository.settings.first().showNotificationCount)
                }
            },
            SettingRow.Item("Badges on favorites", settings.showNotificationBadges.onOff()) {
                scope.launch {
                    repository.setShowNotificationBadges(!repository.settings.first().showNotificationBadges)
                }
            },
        )
    },
    subPages = mapOf(
        "access" to {
            PermissionExplanationScreen(service = OptInService.NOTIFICATION_LISTENER, onBack = onBack, modifier = modifier)
        },
    ),
)

private fun Boolean.onOff() = if (this) "On" else "Off"

/** Whether this app is an enabled notification listener; read again on every resume. */
@Composable
private fun rememberNotificationAccess(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(isNotificationAccessOn(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = isNotificationAccessOn(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return enabled
}

private fun isNotificationAccessOn(context: android.content.Context) =
    context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
