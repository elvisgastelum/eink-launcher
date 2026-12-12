package com.elvisgastelum.einklauncher.ui.lan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/** What Start sharing asks for with Android's own dialog so the "LAN sharing is on" notification can show. */
val NOTIFICATION_PERMISSIONS: Array<String> = arrayOf(Manifest.permission.POST_NOTIFICATIONS)

/**
 * Permission to post notifications, asked for only so the notification shows while sharing runs (with the phone
 * locked or on another screen). Sharing runs without it too; Android then lists the launcher only in its list of
 * running apps.
 */
interface NotificationAccess {
    /** Whether the launcher may post notifications now. */
    fun granted(): Boolean

    /** Whether Start sharing should ask with Android's dialog: not allowed, and Android may still ask. */
    fun shouldAsk(): Boolean

    /**
     * The owner answered Android's dialog. [askAgain] is whether Android will show it again
     * (`shouldShowRequestPermissionRationale`); when it will not, Start sharing stops asking.
     * A dialog dismissed without an answer reads the same.
     */
    fun answered(askAgain: Boolean)
}

/**
 * The app's [NotificationAccess]: one per process (in [AppContainer][com.elvisgastelum.einklauncher.AppContainer]), so a
 * refusal Android keeps is remembered from one start to the next until the launcher restarts. Main thread only.
 */
class AndroidNotificationAccess(private val context: Context) : NotificationAccess {
    /** Android refused for the owner and will not show its dialog again (asked twice, or "Don't ask again"). */
    private var refusedForGood = false

    override fun granted(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED

    override fun shouldAsk(): Boolean = !refusedForGood && !granted()

    override fun answered(askAgain: Boolean) {
        if (!askAgain && !granted()) refusedForGood = true
    }
}
