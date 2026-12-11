package com.elvisgastelum.einklauncher.lan

import java.net.InetAddress
import java.net.Inet4Address
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The server says which Wi-Fi network its socket is bound on, so the sharing controller watches only that one. */
class LanServerBindingTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val servers = mutableListOf<LanFileServer>()

    @After
    fun tearDown() = servers.forEach { it.stop() }

    private fun server(provider: LanAddressProvider) =
        LanFileServer(temp.root, provider, ports = listOf(0)).also { servers += it }

    @Test
    fun runningNamesTheNetworkTheAddressCameFrom() {
        val provider = object : LanAddressProvider {
            override fun wifiAddress(): Inet4Address = loopback

            override fun wifiBinding() = WifiBinding(loopback, network = "100")
        }

        val running = server(provider).start() as LanServerState.Running

        assertEquals("100", running.network)
        assertEquals("127.0.0.1", running.host)
    }

    @Test
    fun aProviderThatKnowsOnlyTheAddressLeavesTheNetworkUnknown() {
        val running = server { loopback }.start() as LanServerState.Running

        assertNull(running.network)
        assertEquals("127.0.0.1", running.host)
    }
}
