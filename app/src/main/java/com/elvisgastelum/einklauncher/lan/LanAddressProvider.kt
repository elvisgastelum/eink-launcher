package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address

/** Finds the address the server listens on. Tests use 127.0.0.1. */
fun interface LanAddressProvider {
    /** The phone's IPv4 address on Wi-Fi, or null when it is not on Wi-Fi. */
    fun wifiAddress(): Inet4Address?
}

/**
 * The phone's IPv4 address on a connected Wi-Fi network. It looks at every network, not only the default
 * one, so a Wi-Fi without internet (where Android may keep mobile data as the default) still counts.
 * VPNs are skipped: they report the Wi-Fi under them, but their own address is not on the local network.
 */
class AndroidWifiAddressProvider(context: Context) : LanAddressProvider {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    override fun wifiAddress(): Inet4Address? {
        @Suppress("DEPRECATION") // No replacement lists every network without registering a callback.
        val networks = connectivity.allNetworks
        for (network in networks) {
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            val link = connectivity.getLinkProperties(network) ?: continue
            link.linkAddresses
                .map { it.address }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                ?.let { return it }
        }
        return null
    }
}
