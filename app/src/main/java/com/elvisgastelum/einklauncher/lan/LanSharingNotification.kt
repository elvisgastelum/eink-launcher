package com.elvisgastelum.einklauncher.lan

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.elvisgastelum.einklauncher.MainActivity
import com.elvisgastelum.einklauncher.R

/** The intent action that opens the LAN sharing screen; MainActivity handles it (the notification's tap). */
const val ACTION_OPEN_LAN_SHARING = "com.elvisgastelum.einklauncher.action.OPEN_LAN_SHARING"

/** The notification channel for sharing: silent, as the design asks. */
const val LAN_SHARING_CHANNEL_ID = "lan_sharing"

/** The notification's title while sharing runs. */
const val LAN_NOTIFICATION_TITLE = "LAN sharing is on"

/** The notification's action, the same words as the screen's button. */
const val LAN_NOTIFICATION_STOP = "Stop sharing"

/** The expanded notification's second sentence. */
const val LAN_NOTIFICATION_IDLE_NOTE = "It stops after 30 minutes with no computer connected."

/** The notification's text for [address], the address the computer opens. */
fun lanNotificationText(address: String): String = "Open $address on your computer."

/**
 * Makes sure the "LAN sharing" channel exists: low importance, so the notification makes no sound, vibration or
 * pop-up, and no badge on the launcher's icon.
 */
fun ensureLanSharingChannel(context: Context) {
    val channel = NotificationChannelCompat.Builder(LAN_SHARING_CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
        .setName("LAN sharing")
        .setDescription("Shows while LAN sharing runs, with the address to open and Stop sharing.")
        .setShowBadge(false)
        .build()
    NotificationManagerCompat.from(context).createNotificationChannel(channel)
}

/**
 * The notification while sharing runs ("Notification while sharing" in docs/design/redesign/README.md): "LAN sharing
 * is on", then the address the computer opens once [state] is Running (the `<name>.local` address while the name is
 * announced, otherwise the IP address), with the idle stop in the expanded text. Tapping it opens the LAN sharing
 * screen; its action stops sharing; swiping it away while sharing runs shows it again. It never carries the PIN, so the
 * PIN stays off the lock screen.
 */
fun lanSharingNotification(context: Context, state: LanServerState): Notification {
    val builder = NotificationCompat.Builder(context, LAN_SHARING_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_lan_sharing)
        .setContentTitle(LAN_NOTIFICATION_TITLE)
        .setContentIntent(openLanSharing(context))
        .setDeleteIntent(LanSharingService.pendingIntent(context, LanSharingService.ACTION_SHOW))
        .addAction(0, LAN_NOTIFICATION_STOP, LanSharingService.pendingIntent(context, LanSharingService.ACTION_STOP))
        .setOngoing(true)
        .setSilent(true)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        // Nothing secret in it, so the lock screen may show it whole.
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
    if (state is LanServerState.Running) {
        val text = lanNotificationText(state.localAddress ?: state.address)
        builder
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text $LAN_NOTIFICATION_IDLE_NOTE"))
    }
    return builder.build()
}

/** Opens the launcher on the LAN sharing screen. */
private fun openLanSharing(context: Context): PendingIntent = PendingIntent.getActivity(
    context,
    0,
    Intent(context, MainActivity::class.java)
        .setAction(ACTION_OPEN_LAN_SHARING)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)
