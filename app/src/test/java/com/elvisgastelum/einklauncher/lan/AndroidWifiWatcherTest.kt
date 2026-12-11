package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.capabilities
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.connect
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.linkProperties
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.network
import com.elvisgastelum.einklauncher.lan.RobolectricNetworks.restrictedWifiCapabilities
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidWifiWatcherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val watcher = AndroidWifiWatcher(context)

    private fun registeredCallbacks() = shadowOf(connectivity).networkCallbacks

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

    /**
     * The callback hears only about networks its request matches (not restricted, trusted, not a VPN): a network outside
     * it would never be reported lost, so the first read leaves it out too.
     */
    @Test
    fun theFirstReadCountsOnlyNetworksTheCallbackHearsAbout() = runTest {
        shadowOf(connectivity).clearAllNetworks()
        val wifi = network(105)
        connect(connectivity, wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI), "192.168.1.5")
        connect(connectivity, network(106), restrictedWifiCapabilities(), "10.0.0.9")

        val expected = mapOf(wifi.toString() to setOf("192.168.1.5"))
        assertEquals(expected, watcher.current()?.networks)
        assertEquals(expected, watcher.updates().first()?.networks)
    }

    @Test
    fun onlyARestrictedWifiNetworkIsNoWifi() = runTest {
        shadowOf(connectivity).clearAllNetworks()
        connect(connectivity, network(107), restrictedWifiCapabilities(), "10.0.0.9")

        assertNull(watcher.current())
        assertNull(watcher.updates().first())
    }

    /** Past its limit of callbacks per app Android refuses another; without a watch, sharing must not go on. */
    @Test
    @Config(shadows = [RefusingConnectivityManager::class])
    fun aRefusedRegistrationReportsNoWifiAndEnds() = runTest {
        assertEquals(listOf<WifiState?>(null), watcher.updates().toList())
    }
}
