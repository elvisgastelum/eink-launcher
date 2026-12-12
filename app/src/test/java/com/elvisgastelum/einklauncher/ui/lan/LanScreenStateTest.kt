package com.elvisgastelum.einklauncher.ui.lan

import com.elvisgastelum.einklauncher.lan.LanNameStatus
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.lan.LanStopReason
import com.elvisgastelum.einklauncher.lan.WifiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanScreenStateTest {
    private val wifi = WifiState("Home-5G", setOf(FakeLanServer.HOST))
    private val stopped = LanServerState.Stopped()
    private val running = FakeLanServer.running()

    @Test
    fun withoutAccessTheScreenNeedsAccessEvenWhileRunning() {
        assertEquals(LanScreenState.NeedsAccess, lanScreenState(false, wifi, running, null, false))
        assertEquals(LanScreenState.NeedsAccess, lanScreenState(false, null, stopped, null, false))
    }

    @Test
    fun aRunningServerIsSharingWithItsAddressPinAndBusy() {
        assertEquals(
            LanScreenState.Sharing(running.address, running.pin, busy = true),
            lanScreenState(true, wifi, running, null, true),
        )
        assertEquals(
            LanScreenState.Sharing(running.address, running.pin, busy = false),
            lanScreenState(true, null, running, LanStopReason.WifiLost, false),
        )
    }

    @Test
    fun withoutWifiTheScreenIsNoWifiCarryingTheReason() {
        assertEquals(
            LanScreenState.NoWifi(LanStopReason.WifiLost),
            lanScreenState(true, null, stopped, LanStopReason.WifiLost, false),
        )
        assertEquals(LanScreenState.NoWifi(null), lanScreenState(true, null, stopped, null, true))
    }

    @Test
    fun otherwiseTheScreenIsReadyCarryingNameReasonAndBusy() {
        assertEquals(
            LanScreenState.Ready("Home-5G", LanStopReason.Idle, busy = true),
            lanScreenState(true, wifi, stopped, LanStopReason.Idle, true),
        )
        assertEquals(
            LanScreenState.Ready(null, null, busy = false),
            lanScreenState(true, WifiState(null, setOf("10.0.0.2")), stopped, null, false),
        )
    }

    @Test
    fun readyCarriesTheNameSharingWillAnnounce() {
        assertEquals(
            LanScreenState.Ready("Home-5G", null, busy = false, localHost = "my-phone.local"),
            lanScreenState(true, wifi, stopped, null, false, localHost = "my-phone.local"),
        )
    }

    @Test
    fun anAnnouncedNameIsTheAddressWithTheIpAddressUnderIt() {
        val named = running.copy(localHost = "hibreak.local", nameStatus = LanNameStatus.Announced)
        assertEquals(
            LanScreenState.Sharing("http://hibreak.local:8080", running.pin, busy = false, otherAddress = "http://192.168.1.5:8080"),
            lanScreenState(true, wifi, named, null, false),
        )
        val onPort80 = FakeLanServer.running(port = 80).copy(localHost = "hibreak.local", nameStatus = LanNameStatus.Announced)
        assertEquals(
            LanScreenState.Sharing("http://hibreak.local", running.pin, busy = false, otherAddress = "http://192.168.1.5"),
            lanScreenState(true, wifi, onPort80, null, false),
        )
    }

    @Test
    fun aNameThatIsNotAnnouncedLeavesTheIpAddressAndSaysWhy() {
        val inUse = lanScreenState(true, wifi, running.copy(localHost = "hibreak.local", nameStatus = LanNameStatus.InUse), null, false)
        val unavailable = lanScreenState(true, wifi, running.copy(localHost = "hibreak.local"), null, false)
        val noName = lanScreenState(true, wifi, running, null, false)

        assertEquals(
            LanScreenState.Sharing(
                running.address,
                running.pin,
                busy = false,
                nameNote = "Another device on this Wi-Fi already uses hibreak.local. You can change the name in Settings.",
            ),
            inUse,
        )
        assertEquals("The phone could not announce hibreak.local on this Wi-Fi.", (unavailable as LanScreenState.Sharing).nameNote)
        assertNull((noName as LanScreenState.Sharing).nameNote)
        assertNull(noName.otherAddress)
    }

    @Test
    fun pinIsGroupedInThreesWithANoBreakSpace() {
        assertEquals("482 913", groupedPin("482913"))
    }

    @Test
    fun aPinOfAnotherLengthIsLeftAlone() {
        assertEquals("1234", groupedPin("1234"))
    }

    @Test
    fun pinIsSpokenOneDigitAtATime() {
        assertEquals("PIN 4 8 2 9 1 3", spokenPin("482913"))
    }

    @Test
    fun everyStopReasonHasAMessage() {
        LanStopReason.entries.forEach { assertTrue("$it", it.message().isNotBlank()) }
    }

    @Test
    fun anIdleStopSaysItWasThirtyMinutesWithNoComputer() {
        assertEquals("Sharing stopped after 30 minutes with no computer connected.", LanStopReason.Idle.message())
    }

    @Test
    fun refusedLocalNetworkAccessShowsItsOwnState() {
        assertEquals(
            LanScreenState.LocalNetworkRefused,
            lanScreenState(true, wifi, stopped, null, false, localNetworkRefused = true),
        )
    }

    @Test
    fun allFilesAccessComesBeforeLocalNetworkAccess() {
        assertEquals(
            LanScreenState.NeedsAccess,
            lanScreenState(false, wifi, stopped, null, false, localNetworkRefused = true),
        )
    }

    @Test
    fun refusedLocalNetworkAccessComesBeforeNoWifi() {
        assertEquals(
            LanScreenState.LocalNetworkRefused,
            lanScreenState(true, null, stopped, LanStopReason.WifiLost, false, localNetworkRefused = true),
        )
    }

    @Test
    fun aRunningServerStillShowsItsAddressAndPin() {
        assertEquals(
            LanScreenState.Sharing(running.address, running.pin, busy = false),
            lanScreenState(true, wifi, running, null, false, localNetworkRefused = true),
        )
    }

    @Test
    fun readySaysWhenLocalNetworkAccessIsStillNeeded() {
        assertEquals(
            LanScreenState.Ready("Home-5G", null, busy = false, needsLocalNetwork = true),
            lanScreenState(true, wifi, stopped, null, false, needsLocalNetwork = true),
        )
        assertEquals(
            LanScreenState.Ready("Home-5G", null, busy = false, needsLocalNetwork = false),
            lanScreenState(true, wifi, stopped, null, false),
        )
    }
}
