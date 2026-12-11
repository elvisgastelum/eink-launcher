package com.elvisgastelum.einklauncher.lan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WifiNetworksTest {
    private val networks = WifiNetworks()

    @Test
    fun noNetworkIsNoWifi() {
        assertNull(networks.state())
    }

    @Test
    fun aWifiNetworkWithAnAddressIsWifi() {
        networks.capabilities("wlan", wifi = true, name = "Home-5G")
        networks.addresses("wlan", setOf("192.168.1.5"))

        assertEquals(WifiState(name = "Home-5G", networks = mapOf("wlan" to setOf("192.168.1.5"))), networks.state())
    }

    @Test
    fun aWifiNetworkCountsOnlyOnceItsAddressIsKnown() {
        networks.capabilities("wlan", wifi = true, name = null)
        assertNull(networks.state())

        networks.addresses("wlan", emptySet())
        assertNull(networks.state())

        networks.addresses("wlan", setOf("10.0.0.7"))
        assertEquals(WifiState(name = null, networks = mapOf("wlan" to setOf("10.0.0.7"))), networks.state())
    }

    @Test
    fun anAddressReportedBeforeTheCapabilitiesWaitsForThem() {
        networks.addresses("wlan", setOf("10.0.0.7"))
        assertNull(networks.state())

        networks.capabilities("wlan", wifi = true, name = null)
        assertEquals(setOf("10.0.0.7"), networks.state()?.addresses)
    }

    @Test
    fun mobileDataAndVpnNetworksAreNotWifi() {
        networks.capabilities("mobile", wifi = false, name = null)
        networks.addresses("mobile", setOf("100.64.0.9"))

        assertNull(networks.state())
    }

    @Test
    fun losingTheOnlyWifiNetworkIsNoWifi() {
        networks.capabilities("wlan", wifi = true, name = "Home-5G")
        networks.addresses("wlan", setOf("192.168.1.5"))

        networks.lost("wlan")

        assertNull(networks.state())
    }

    @Test
    fun whileTwoWifiNetworksOverlapBothAddressesCount() {
        networks.capabilities("old", wifi = true, name = null)
        networks.addresses("old", setOf("192.168.1.5"))
        networks.capabilities("new", wifi = true, name = "Office")
        networks.addresses("new", setOf("10.1.2.3"))

        val both = networks.state()
        assertEquals("Office", both?.name)
        assertEquals(mapOf("old" to setOf("192.168.1.5"), "new" to setOf("10.1.2.3")), both?.networks)
        assertEquals(setOf("192.168.1.5", "10.1.2.3"), both?.addresses)

        networks.lost("old")
        assertEquals(WifiState(name = "Office", networks = mapOf("new" to setOf("10.1.2.3"))), networks.state())
    }

    @Test
    fun aNetworkThatStopsBeingWifiNoLongerCounts() {
        networks.capabilities("wlan", wifi = true, name = null)
        networks.addresses("wlan", setOf("192.168.1.5"))

        networks.capabilities("wlan", wifi = false, name = null)

        assertNull(networks.state())
    }

    @Test
    fun newAddressesReplaceTheOldOnes() {
        networks.capabilities("wlan", wifi = true, name = null)
        networks.addresses("wlan", setOf("192.168.1.5"))

        networks.addresses("wlan", setOf("192.168.1.77"))

        assertEquals(setOf("192.168.1.77"), networks.state()?.addresses)
    }

    @Test
    fun twoNetworksWithTheSameAddressStayApart() {
        networks.capabilities("old", wifi = true, name = null)
        networks.addresses("old", setOf("192.168.1.5"))
        networks.capabilities("new", wifi = true, name = null)
        networks.addresses("new", setOf("192.168.1.5"))

        assertEquals(mapOf("old" to setOf("192.168.1.5"), "new" to setOf("192.168.1.5")), networks.state()?.networks)
        assertEquals(setOf("192.168.1.5"), networks.state()?.addresses)
    }

    @Test
    fun aSeedAddsANetworkNoCallbackReportedYet() {
        networks.seed("wlan", wifi = true, name = "Home-5G", addresses = setOf("192.168.1.5"))

        assertEquals(WifiState(name = "Home-5G", networks = mapOf("wlan" to setOf("192.168.1.5"))), networks.state())
    }

    @Test
    fun aSeedNeverOverwritesWhatACallbackReported() {
        networks.capabilities("wlan", wifi = true, name = null)
        networks.addresses("wlan", setOf("192.168.1.77"))

        networks.seed("wlan", wifi = true, name = "Old", addresses = setOf("192.168.1.5"))

        assertEquals(WifiState(name = null, networks = mapOf("wlan" to setOf("192.168.1.77"))), networks.state())
    }

    /** Registering delivers a network's capabilities and its addresses in two calls; the seed may land in between. */
    @Test
    fun aSeedFillsTheAddressesOfANetworkReportedOnlyAsWifi() {
        networks.capabilities("wlan", wifi = true, name = null)

        networks.seed("wlan", wifi = true, name = "Home-5G", addresses = setOf("192.168.1.5"))

        assertEquals(WifiState(name = null, networks = mapOf("wlan" to setOf("192.168.1.5"))), networks.state())
    }

    @Test
    fun aSeedFillsTheKindOfANetworkReportedOnlyByItsAddresses() {
        networks.addresses("wlan", setOf("192.168.1.77"))

        networks.seed("wlan", wifi = true, name = "Home-5G", addresses = setOf("192.168.1.5"))

        assertEquals(WifiState(name = "Home-5G", networks = mapOf("wlan" to setOf("192.168.1.77"))), networks.state())
    }

    @Test
    fun anEmptyAddressReportFromACallbackIsKept() {
        networks.capabilities("wlan", wifi = true, name = null)
        networks.addresses("wlan", emptySet())

        networks.seed("wlan", wifi = true, name = null, addresses = setOf("192.168.1.5"))

        assertNull(networks.state())
    }

    @Test
    fun aSeedWithoutAddressesLeavesThemUnknown() {
        networks.seed("wlan", wifi = true, name = null, addresses = null)
        assertNull(networks.state())

        networks.addresses("wlan", setOf("10.0.0.7"))
        assertEquals(setOf("10.0.0.7"), networks.state()?.addresses)
    }

    @Test
    fun aSeedNeverBringsBackALostNetwork() {
        networks.lost("wlan")

        networks.seed("wlan", wifi = true, name = null, addresses = setOf("192.168.1.5"))

        assertNull(networks.state())
    }

    @Test
    fun oneNetworkStateListsItsAddresses() {
        assertEquals(setOf("10.0.0.7"), WifiState(name = null, addresses = setOf("10.0.0.7")).addresses)
    }

    @Test
    fun wifiNameDropsQuotesAndTheHiddenName() {
        assertEquals("Home-5G", wifiName("\"Home-5G\""))
        assertEquals("Café 2.4", wifiName("Café 2.4"))
        assertNull(wifiName("<unknown ssid>"))
        assertNull(wifiName("\"\""))
        assertNull(wifiName("  "))
        assertNull(wifiName(null))
    }
}
