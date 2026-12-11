package com.elvisgastelum.einklauncher.lan

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.net.NetworkRequest
import java.net.InetAddress
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowConnectivityManager
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo

/** Builds the networks Android reports, for Robolectric tests of the Wi-Fi watcher and the address provider. */
internal object RobolectricNetworks {
    fun network(id: Int): Network = ShadowNetwork.newInstance(id)

    /**
     * Capabilities with [transports] and what an ordinary network carries: not restricted, trusted, not a VPN and not
     * managed by a virtual carrier network (all four are in Android's default request).
     */
    fun capabilities(vararg transports: Int): NetworkCapabilities {
        val capabilities = ShadowNetworkCapabilities.newInstance()
        transports.forEach { shadowOf(capabilities).addTransportType(it) }
        ORDINARY.forEach { shadowOf(capabilities).addCapability(it) }
        if (NetworkCapabilities.TRANSPORT_VPN in transports) {
            shadowOf(capabilities).removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
        return capabilities
    }

    /** A Wi-Fi network only some system apps may use, such as one an operator or a car maker set up. */
    fun restrictedWifiCapabilities(): NetworkCapabilities = capabilities(NetworkCapabilities.TRANSPORT_WIFI).also {
        shadowOf(it).removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
    }

    /** LinkProperties and LinkAddress have no public way to add an address, so build them the way the platform does. */
    fun linkProperties(vararg addresses: String): LinkProperties {
        val properties = LinkProperties()
        val linkAddress = Class.forName("android.net.LinkAddress")
        val constructor = linkAddress.getDeclaredConstructor(InetAddress::class.java, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
        val add = LinkProperties::class.java.getDeclaredMethod("addLinkAddress", linkAddress)
            .apply { isAccessible = true }
        addresses.forEach { add.invoke(properties, constructor.newInstance(InetAddress.getByName(it), 24)) }
        return properties
    }

    /** Makes [network] one of the networks [connectivity] lists now, with [capabilities] and [addresses]. */
    fun connect(connectivity: ConnectivityManager, network: Network, capabilities: NetworkCapabilities, vararg addresses: String) {
        val shadow = shadowOf(connectivity)
        val info = ShadowNetworkInfo.newInstance(
            NetworkInfo.DetailedState.CONNECTED,
            ConnectivityManager.TYPE_WIFI,
            0,
            true,
            NetworkInfo.State.CONNECTED,
        )
        shadow.addNetwork(network, info)
        shadow.setNetworkCapabilities(network, capabilities)
        shadow.setLinkProperties(network, linkProperties(*addresses))
    }

    private val ORDINARY = listOf(
        NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED,
        NetworkCapabilities.NET_CAPABILITY_TRUSTED,
        NetworkCapabilities.NET_CAPABILITY_NOT_VPN,
        // Hidden from apps, but in the platform Robolectric runs.
        NetworkCapabilities::class.java.getField("NET_CAPABILITY_NOT_VCN_MANAGED").getInt(null),
    )
}

/** A ConnectivityManager that refuses every network callback, as Android does past its limit of callbacks per app. */
@Implements(ConnectivityManager::class)
class RefusingConnectivityManager : ShadowConnectivityManager() {
    @Implementation
    override fun registerNetworkCallback(request: NetworkRequest, networkCallback: ConnectivityManager.NetworkCallback) {
        throw SecurityException("Too many network callbacks")
    }
}
