package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.net.InetAddress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidWifiWatcherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val watcher = AndroidWifiWatcher(context)

    private fun registeredCallbacks() = shadowOf(connectivity).networkCallbacks

    private fun network(id: Int): Network = ShadowNetwork.newInstance(id)

    private fun capabilities(vararg transports: Int): NetworkCapabilities {
        val capabilities = ShadowNetworkCapabilities.newInstance()
        transports.forEach { shadowOf(capabilities).addTransportType(it) }
        return capabilities
    }

    /** LinkProperties and LinkAddress have no public way to add an address, so build them the way the platform does. */
    private fun linkProperties(vararg addresses: String): LinkProperties {
        val properties = LinkProperties()
        val linkAddress = Class.forName("android.net.LinkAddress")
        val constructor = linkAddress.getDeclaredConstructor(InetAddress::class.java, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
        val add = LinkProperties::class.java.getDeclaredMethod("addLinkAddress", linkAddress)
            .apply { isAccessible = true }
        addresses.forEach { add.invoke(properties, constructor.newInstance(InetAddress.getByName(it), 24)) }
        return properties
    }

    /** Collects [WifiWatcher.updates] into [values] and returns the collecting job. */
    private fun TestScope.collectInto(values: MutableList<WifiState?>): Job =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { watcher.updates().collect { values += it } }

    private fun callback(): ConnectivityManager.NetworkCallback = registeredCallbacks().single()

    @Test
    fun collectingRegistersOneCallbackAndCancellingUnregistersIt() = runTest {
        val before = registeredCallbacks().size
        val job = collectInto(mutableListOf())
        assertEquals(before + 1, registeredCallbacks().size)

        job.cancelAndJoin()
        assertEquals(before, registeredCallbacks().size)
    }

    @Test
    fun firstValueIsTheCurrentWifi() = runTest {
        val values = mutableListOf<WifiState?>()
        collectInto(values)

        assertEquals(listOf(watcher.current()), values)
    }

    @Test
    fun aWifiNetworkAppearsWithItsAddressAndDisappearsWhenLost() = runTest {
        val values = mutableListOf<WifiState?>()
        collectInto(values)
        val wifi = network(101)

        callback().onCapabilitiesChanged(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI))
        callback().onLinkPropertiesChanged(wifi, linkProperties("192.168.1.5"))
        assertEquals(mapOf(wifi.toString() to setOf("192.168.1.5")), values.last()?.networks)

        callback().onLost(wifi)
        val afterLost = values.last()
        assertNull(afterLost?.networks?.get(wifi.toString()))
        assertEquals(watcher.current(), afterLost)
    }

    @Test
    fun vpnAndCellularNetworksNeverAppear() = runTest {
        val values = mutableListOf<WifiState?>()
        collectInto(values)
        val vpn = network(102)
        val cellular = network(103)

        callback().onCapabilitiesChanged(
            vpn,
            capabilities(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_VPN),
        )
        callback().onLinkPropertiesChanged(vpn, linkProperties("10.0.0.2"))
        callback().onCapabilitiesChanged(cellular, capabilities(NetworkCapabilities.TRANSPORT_CELLULAR))
        callback().onLinkPropertiesChanged(cellular, linkProperties("100.64.0.7"))

        val seen = values.flatMap { it?.networks?.keys.orEmpty() }
        assertEquals(emptyList<String>(), seen.filter { it == vpn.toString() || it == cellular.toString() })
    }

    @Test
    fun loopbackAndLinkLocalAddressesAreNotCounted() = runTest {
        val values = mutableListOf<WifiState?>()
        collectInto(values)
        val wifi = network(104)

        callback().onCapabilitiesChanged(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI))
        callback().onLinkPropertiesChanged(wifi, linkProperties("127.0.0.1", "169.254.1.2", "192.168.1.9"))

        assertEquals(mapOf(wifi.toString() to setOf("192.168.1.9")), values.last()?.networks)
    }
}
