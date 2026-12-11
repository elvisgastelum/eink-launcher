package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import java.net.Inet4Address
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The phone's Wi-Fi as LAN sharing sees it. [addresses] are the IPv4 addresses the phone has on every connected
 * Wi-Fi network (two overlap for a moment while it moves from one network to another). [name] is the network's name
 * when Android shares it: Android hides it from apps without location access, which the launcher does not ask for.
 */
data class WifiState(val name: String?, val addresses: Set<String>)

/** Reports the phone's Wi-Fi: null means it is on no Wi-Fi network with an address. */
interface WifiWatcher {
    /** The Wi-Fi right now, read without waiting for a callback. */
    fun current(): WifiState?

    /** The Wi-Fi now and after every change, for as long as it is collected. */
    fun updates(): Flow<WifiState?>
}

/**
 * Keeps what Android reported about each network and answers which of them count as Wi-Fi for sharing. A network
 * counts once it is known to be Wi-Fi (not mobile data, not a VPN) and has at least one address. Not thread-safe.
 */
internal class WifiNetworks {
    private class Entry(var wifi: Boolean? = null, var name: String? = null, var addresses: Set<String> = emptySet())

    private val entries = LinkedHashMap<Any, Entry>()

    fun capabilities(network: Any, wifi: Boolean, name: String?) {
        val entry = entries.getOrPut(network, ::Entry)
        entry.wifi = wifi
        entry.name = name
    }

    fun addresses(network: Any, addresses: Set<String>) {
        entries.getOrPut(network, ::Entry).addresses = addresses
    }

    fun lost(network: Any) {
        entries.remove(network)
    }

    fun state(): WifiState? {
        val usable = entries.values.filter { it.wifi == true && it.addresses.isNotEmpty() }
        if (usable.isEmpty()) return null
        // The newest network is the one the phone is moving to, so its name wins.
        return WifiState(usable.lastOrNull { it.name != null }?.name, usable.flatMapTo(LinkedHashSet()) { it.addresses })
    }
}

/** The Wi-Fi name without the quotes Android adds, or null when it is hidden or empty. */
internal fun wifiName(ssid: String?): String? {
    val name = ssid?.removeSurrounding("\"")?.takeIf { it.isNotBlank() } ?: return null
    return if (name == UNKNOWN_SSID) null else name
}

/** What Android returns instead of the name when the app may not see it (`WifiManager.UNKNOWN_SSID`). */
private const val UNKNOWN_SSID = "<unknown ssid>"

/**
 * Watches Wi-Fi through a [ConnectivityManager.NetworkCallback]. Like [AndroidWifiAddressProvider], it counts every
 * Wi-Fi network (one without internet too) and skips VPNs, mobile data and loopback or link-local addresses, so the
 * address the server bound to is one of [WifiState.addresses] for as long as the phone keeps it.
 */
class AndroidWifiWatcher(context: Context) : WifiWatcher {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    override fun current(): WifiState? = WifiNetworks().apply(::addEveryNetwork).state()

    override fun updates(): Flow<WifiState?> = callbackFlow {
        val networks = WifiNetworks()
        val lock = Any()
        fun update(change: WifiNetworks.() -> Unit) {
            val state = synchronized(lock) { networks.change(); networks.state() }
            trySend(state)
        }
        // Wi-Fi of any kind, including a network without internet; the default request would also need internet.
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
                update { capabilities(network, capabilities.isWifi(), capabilities.wifiName()) }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) =
                update { addresses(network, linkProperties.ipv4Addresses()) }

            override fun onLost(network: Network) = update { lost(network) }
        }
        // Start from what is connected now, so the first value never claims no Wi-Fi while the callbacks catch up.
        update { addEveryNetwork(this) }
        try {
            connectivity.registerNetworkCallback(request, callback)
        } catch (e: RuntimeException) {
            // Too many callbacks, or no permission: without a watch, report no Wi-Fi so sharing stops.
            trySend(null)
            close()
            return@callbackFlow
        }
        awaitClose { connectivity.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged()

    private fun addEveryNetwork(networks: WifiNetworks) {
        @Suppress("DEPRECATION") // No replacement lists every network without registering a callback.
        for (network in connectivity.allNetworks) {
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            networks.capabilities(network, capabilities.isWifi(), capabilities.wifiName())
            connectivity.getLinkProperties(network)?.let { networks.addresses(network, it.ipv4Addresses()) }
        }
    }
}

private fun NetworkCapabilities.isWifi(): Boolean =
    hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !hasTransport(NetworkCapabilities.TRANSPORT_VPN)

private fun NetworkCapabilities.wifiName(): String? = wifiName((transportInfo as? WifiInfo)?.ssid)

private fun LinkProperties.ipv4Addresses(): Set<String> = linkAddresses
    .map { it.address }
    .filterIsInstance<Inet4Address>()
    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
    .mapNotNullTo(LinkedHashSet()) { it.hostAddress }
