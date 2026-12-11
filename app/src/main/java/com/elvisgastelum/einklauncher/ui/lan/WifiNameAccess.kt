package com.elvisgastelum.einklauncher.ui.lan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * What the LAN sharing screen asks for with Android's own dialog so it can show the Wi-Fi network's name: Android tells
 * an app the name only while it has precise location access and location is on. Apps that target Android 12 or later
 * must ask for approximate location in the same request, so both go together; the owner may still pick approximate,
 * which keeps the name hidden.
 */
val WIFI_NAME_PERMISSIONS: Array<String> = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/**
 * Location access, asked for only to show the Wi-Fi name on the LAN sharing screen (screen 22). The launcher reads no
 * location: with this access Android adds the name to the Wi-Fi details the screen already watches.
 */
interface WifiNameAccess {
    /** Whether Android gives the launcher the Wi-Fi name now: precise location access is allowed. */
    fun granted(): Boolean

    /** Whether the screen should ask with Android's dialog: the access is not allowed and Android may still ask. */
    fun shouldAsk(): Boolean

    /**
     * The owner answered Android's dialog. [askAgain] is whether Android will show it again
     * (`shouldShowRequestPermissionRationale`); when it will not, the screen stops asking.
     * A dialog dismissed without an answer reads the same.
     */
    fun answered(askAgain: Boolean)
}

/**
 * The app's [WifiNameAccess]: one per process (in [AppContainer][com.elvisgastelum.einklauncher.AppContainer]), so a
 * refusal Android keeps is remembered from one visit of the screen to the next until the launcher restarts. Main
 * thread only.
 */
class AndroidWifiNameAccess(private val context: Context) : WifiNameAccess {
    /** Android refused for the owner and will not show its dialog again (asked twice, or "Don't ask again"). */
    private var refusedForGood = false

    override fun granted(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

    override fun shouldAsk(): Boolean = !refusedForGood && !granted()

    override fun answered(askAgain: Boolean) {
        if (!askAgain && !granted()) refusedForGood = true
    }
}
