package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import java.net.Inet4Address

/**
 * Where the server listens: [address] on the Wi-Fi network [network] (its `android.net.Network` id, the same id
 * [WifiState.networks] uses), or null when the provider cannot tell the network. [prefixLength] is the length of
 * the Wi-Fi subnet's prefix (24 for 192.168.1.0/24) and [androidNetwork] the network itself, so the `.local` name is
 * answered only to computers on that subnet and through that network; both are null when not known.
 */
data class WifiBinding(
    val address: Inet4Address,
    val network: String?,
    val prefixLength: Int? = null,
    val androidNetwork: Network? = null,
)

/** Finds the address the server listens on. Tests use 127.0.0.1. */
fun interface LanAddressProvider {
    /** The phone's IPv4 address on Wi-Fi, or null when it is not on Wi-Fi. */
    fun wifiAddress(): Inet4Address?

    /** [wifiAddress] with the network it belongs to, so sharing can stop when that network goes. */
    fun wifiBinding(): WifiBinding? = wifiAddress()?.let { WifiBinding(it, network = null) }
}

/**
 * The phone's IPv4 address on a connected Wi-Fi network. It looks at every network, not only the default
 * one, so a Wi-Fi without internet (where Android may keep mobile data as the default) still counts.
 * VPNs are skipped: they report the Wi-Fi under them, but their own address is not on the local network.
 * It uses only a network [sharableWifiRequest] matches, the networks [AndroidWifiWatcher] hears about, so sharing
 * stops when that network goes.
 */
class AndroidWifiAddressProvider(context: Context) : LanAddressProvider {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    override fun wifiAddress(): Inet4Address? = wifiBinding()?.address

    override fun wifiBinding(): WifiBinding? {
        val request = sharableWifiRequest()
        @Suppress("DEPRECATION") // No replacement lists every network without registering a callback.
        val networks = connectivity.allNetworks
        for (network in networks) {
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            if (!request.canBeSatisfiedBy(capabilities) || !capabilities.isWifi()) continue
            val link = connectivity.getLinkProperties(network) ?: continue
            for (linkAddress in link.linkAddresses) {
                val address = linkAddress.address as? Inet4Address ?: continue
                if (address.isLoopbackAddress || address.isLinkLocalAddress) continue
                return WifiBinding(address, network.toString(), linkAddress.prefixLength, network)
            }
        }
        return null
    }
}
