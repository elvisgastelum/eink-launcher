package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO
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
 * The phone's Wi-Fi as LAN sharing sees it. [networks] maps each connected Wi-Fi network (by Android's network id) to
 * the IPv4 addresses the phone has on it; two overlap for a moment while the phone moves from one network to another,
 * and the new one may hand out the same address. [name] is the network's name when Android shares it: only to a watch
 * that asked for it and started while the launcher has precise location access, which the LAN sharing screen asks for
 * only to show the name, and only while location is on. [WifiWatcher.current] never has it.
 */
data class WifiState(val name: String?, val networks: Map<String, Set<String>>) {
    /** One Wi-Fi network with [addresses]. */
    constructor(name: String?, addresses: Set<String>) : this(name, mapOf(ONE_NETWORK to addresses))

    /** The phone's addresses on every connected Wi-Fi network. */
    val addresses: Set<String> get() = networks.values.flatMapTo(LinkedHashSet()) { it }

    private companion object {
        const val ONE_NETWORK = "wifi"
    }
}

/** Reports the phone's Wi-Fi: null means it is on no Wi-Fi network with an address. */
interface WifiWatcher {
    /** The Wi-Fi right now, read without waiting for a callback. */
    fun current(): WifiState?

    /**
     * The Wi-Fi now and after every change, for as long as it is collected. [includeName] asks Android for the
     * network's name: only for a watch that shows it, since Android counts every report with the name as a location
     * access.
     */
    fun updates(includeName: Boolean = false): Flow<WifiState?>
}

/**
 * Keeps what Android reported about each network and answers which of them count as Wi-Fi for sharing. A network
 * counts once it is known to be Wi-Fi (not mobile data, not a VPN) and has at least one address. Not thread-safe.
 */
internal class WifiNetworks {
    /** A null [wifi] or [addresses] means that part is not known yet. */
    private class Entry(var wifi: Boolean? = null, var name: String? = null, var addresses: Set<String>? = null)

    private val entries = LinkedHashMap<Any, Entry>()

    /** Networks reported lost; Android never reuses a network id, so none of them comes back. */
    private val gone = HashSet<Any>()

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
        gone += network
    }

    /**
     * Adds what was read for [network] outside the callbacks. It fills only the parts no callback has reported yet
     * (a callback is newer), so a seed that lands between a network's two callbacks completes it instead of being lost.
     * A network reported lost stays lost. Null [addresses] means they could not be read.
     */
    fun seed(network: Any, wifi: Boolean, name: String?, addresses: Set<String>?) {
        if (network in gone) return
        val entry = entries.getOrPut(network, ::Entry)
        if (entry.wifi == null) {
            entry.wifi = wifi
            entry.name = name
        }
        if (entry.addresses == null) entry.addresses = addresses
    }

    fun state(): WifiState? {
        val usable = entries.filterValues { it.wifi == true && !it.addresses.isNullOrEmpty() }
        if (usable.isEmpty()) return null
        // The newest network is the one the phone is moving to, so its name wins.
        val name = usable.values.lastOrNull { it.name != null }?.name
        val addresses = usable.entries.associate { (network, entry) -> network.toString() to entry.addresses.orEmpty() }
        return WifiState(name, addresses)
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
 * network [sharableWifiRequest] matches (Wi-Fi with or without internet) and skips VPNs, mobile data and loopback or
 * link-local addresses, so the address the server bound to is one of [WifiState.addresses] for as long as the phone
 * keeps it.
 */
class AndroidWifiWatcher(context: Context) : WifiWatcher {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    override fun current(): WifiState? = WifiNetworks().apply(::seedEveryNetwork).state()

    override fun updates(includeName: Boolean): Flow<WifiState?> = callbackFlow {
        val networks = WifiNetworks()
        val lock = Any()
        var seeded = false
        // Sent under the lock, so the values go out in the order the changes happened.
        fun update(change: WifiNetworks.() -> Unit) {
            synchronized(lock) {
                networks.change()
                // Before the seed, a half-reported network would look like no Wi-Fi.
                if (seeded) trySend(networks.state())
            }
        }
        val request = sharableWifiRequest()
        // Without this flag Android leaves the Wi-Fi name out of every callback, even with location access. With it,
        // Android adds the name only while the launcher has precise location access and location is on, and counts
        // each report as a location access, so only a watch that shows the name sets it.
        val flags = if (includeName) FLAG_INCLUDE_LOCATION_INFO else 0
        val callback = object : ConnectivityManager.NetworkCallback(flags) {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
                update { capabilities(network, capabilities.isWifi(), capabilities.wifiName()) }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) =
                update { addresses(network, linkProperties.ipv4Addresses()) }

            override fun onLost(network: Network) = update { lost(network) }
        }
        try {
            connectivity.registerNetworkCallback(request, callback)
        } catch (e: RuntimeException) {
            // Too many callbacks, or no permission: without a watch, report no Wi-Fi so sharing stops.
            trySend(null)
            close()
            return@callbackFlow
        }
        // Then add what is connected now. Registering first means a network lost in between is reported lost rather
        // than kept forever, and the first value never claims no Wi-Fi while the callbacks catch up.
        update {
            seedEveryNetwork(this)
            seeded = true
        }
        awaitClose { connectivity.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged()

    private fun seedEveryNetwork(networks: WifiNetworks) {
        val request = sharableWifiRequest()
        @Suppress("DEPRECATION") // No replacement lists every network without registering a callback.
        for (network in connectivity.allNetworks) {
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            // The callback never hears about a network its request does not match, so it would never be reported lost.
            if (!request.canBeSatisfiedBy(capabilities)) continue
            val addresses = connectivity.getLinkProperties(network)?.ipv4Addresses()
            networks.seed(network, capabilities.isWifi(), capabilities.wifiName(), addresses)
        }
    }
}

/**
 * The networks sharing may use: Wi-Fi of any kind, a network without internet included (Android's default request also
 * needs internet). Android's other defaults stay: not restricted, trusted and not a VPN. The server binds only to a
 * network this request matches, and the watch hears only about those, so it hears when the server's network goes.
 */
internal fun sharableWifiRequest(): NetworkRequest = NetworkRequest.Builder()
    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    .build()

internal fun NetworkCapabilities.isWifi(): Boolean =
    hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !hasTransport(NetworkCapabilities.TRANSPORT_VPN)

private fun NetworkCapabilities.wifiName(): String? = wifiName((transportInfo as? WifiInfo)?.ssid)

private fun LinkProperties.ipv4Addresses(): Set<String> = linkAddresses
    .map { it.address }
    .filterIsInstance<Inet4Address>()
    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
    .mapNotNullTo(LinkedHashSet()) { it.hostAddress }
