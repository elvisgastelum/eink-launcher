package com.elvisgastelum.einklauncher.ui.lan

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Android's local network permission, `Manifest.permission.ACCESS_LOCAL_NETWORK`, added in Android 17 (API 37). Written
 * out so the launcher builds and checks it on Android 14 to 16 too, where it does not exist.
 */
const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

/** The first Android version that asks apps targeting it for [ACCESS_LOCAL_NETWORK]: Android 17 (API 37). */
const val LOCAL_NETWORK_PERMISSION_SDK = 37

/** What Start sharing asks for with Android's own dialog on Android 17 and later, so computers can reach the phone. */
val LOCAL_NETWORK_PERMISSIONS: Array<String> = arrayOf(ACCESS_LOCAL_NETWORK)

/**
 * Local network access. On Android 17 and later, Android lets an app that targets it accept connections from devices on
 * the Wi-Fi, and send or receive multicast (the `<name>.local` answers), only with [ACCESS_LOCAL_NETWORK], a runtime
 * permission in the Nearby devices group; without it no computer reaches the phone, so sharing never starts. Android 16
 * and lower have no such permission: there it always reads as allowed and is never asked for.
 */
interface LocalNetworkAccess {
    /** Whether sharing may use the local network now: always on Android 16 and lower. */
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
 * The app's [LocalNetworkAccess] on Android version [sdkInt] (this phone's unless a test gives another). One per visit
 * of the LAN sharing screen: a refusal Android keeps is remembered until the screen is left, and after that Android
 * answers the next request at once, without its dialog, so Start sharing shows the refused state either way. Main
 * thread only.
 */
class AndroidLocalNetworkAccess(
    private val context: Context,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : LocalNetworkAccess {
    /** Android refused for the owner and will not show its dialog again (asked twice, or "Don't ask again"). */
    private var refusedForGood = false

    override fun granted(): Boolean = sdkInt < LOCAL_NETWORK_PERMISSION_SDK ||
        ContextCompat.checkSelfPermission(context, ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    override fun shouldAsk(): Boolean = !refusedForGood && !granted()

    override fun answered(askAgain: Boolean) {
        if (!askAgain && !granted()) refusedForGood = true
    }
}
