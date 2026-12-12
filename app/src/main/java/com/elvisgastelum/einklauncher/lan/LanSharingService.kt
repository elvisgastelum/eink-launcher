package com.elvisgastelum.einklauncher.lan

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.annotation.VisibleForTesting
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.elvisgastelum.einklauncher.EinkLauncherApplication
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

/**
 * The foreground service that keeps LAN sharing running when the phone locks, the screen turns off or the owner leaves
 * the LAN sharing screen or the launcher. It owns sharing's life: the screen starts sharing on the process-wide
 * [LanSharingController] and then this service ([start]); the service's [LanSharingKeeper] shows the "LAN sharing is
 * on" notification, holds a partial wake lock so the server and the name answer with the screen off, and ends the
 * service once sharing ends, for whatever reason. Its type is `specialUse` (a local web page the owner opens on their
 * computer fits none of Android's other types), which has no time limit. It is never restarted by Android: after the
 * process dies, sharing is off until the owner starts it again, with a new PIN.
 */
class LanSharingService : Service() {
    private val scope = MainScope()
    private lateinit var keeper: LanSharingKeeper
    private var wakeLock: PowerManager.WakeLock? = null

    /** The newest start command, so ending never stops a service a newer command started again. */
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        keeper = LanSharingKeeper(controllerFor(this), Host(), scope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_STOP -> keeper.stop()
            ACTION_SHOW -> keeper.reshow()
            else -> keeper.keep()
        }
        // A Stop or a swipe that came after sharing ended: nothing to keep.
        if (!keeper.keeping) stopSelfResult(startId)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        keeper.destroyed()
        holdWakeLock(false)
        scope.cancel()
        super.onDestroy()
    }

    // Released as soon as sharing ends; the idle stop ends sharing after 30 minutes nobody uses it.
    @SuppressLint("WakelockTimeout")
    private fun holdWakeLock(on: Boolean) {
        val held = wakeLock
        if (on) {
            if (held?.isHeld == true) return
            val power = getSystemService(PowerManager::class.java) ?: return
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
                setReferenceCounted(false)
                acquire()
            }
        } else {
            if (held?.isHeld == true) held.release()
            wakeLock = null
        }
    }

    private inner class Host : LanSharingKeeper.Host {
        override fun show(state: LanServerState) {
            val context = this@LanSharingService
            ensureLanSharingChannel(context)
            ServiceCompat.startForeground(
                context,
                NOTIFICATION_ID,
                lanSharingNotification(context, state),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        }

        override fun keepAwake(on: Boolean) = holdWakeLock(on)

        override fun end() {
            ServiceCompat.stopForeground(this@LanSharingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelfResult(lastStartId)
        }
    }

    companion object {
        /** Keep sharing running: sent by the screen right after it starts sharing. */
        const val ACTION_START = "com.elvisgastelum.einklauncher.lan.action.KEEP_SHARING"

        /** The notification's Stop sharing. */
        const val ACTION_STOP = "com.elvisgastelum.einklauncher.lan.action.STOP_SHARING"

        /** The notification was swiped away: show it again while sharing runs. */
        const val ACTION_SHOW = "com.elvisgastelum.einklauncher.lan.action.SHOW_NOTIFICATION"

        const val NOTIFICATION_ID = 108
        private const val WAKE_LOCK_TAG = "einklauncher:lan-sharing"

        /** The controller the service keeps: the app's one. Tests give a fake one and put this back after. */
        @VisibleForTesting
        internal var controllerFor: (Service) -> LanSharingController = { service ->
            (service.application as EinkLauncherApplication).container.lanSharing
        }

        /**
         * Starts the service after the screen started sharing; false when Android refused it, and then the screen
         * stops sharing.
         */
        fun start(context: Context): Boolean = try {
            ContextCompat.startForegroundService(context, intent(context, ACTION_START))
            true
        } catch (e: IllegalStateException) {
            // Includes ForegroundServiceStartNotAllowedException.
            false
        } catch (e: SecurityException) {
            false
        }

        /** [action] for this service as a pending intent, for the notification. */
        fun pendingIntent(context: Context, action: String): PendingIntent = PendingIntent.getService(
            context,
            action.hashCode(),
            intent(context, action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun intent(context: Context, action: String): Intent =
            Intent(context, LanSharingService::class.java).setAction(action)
    }
}
