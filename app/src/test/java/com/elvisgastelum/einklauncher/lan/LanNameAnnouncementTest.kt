package com.elvisgastelum.einklauncher.lan

import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The page's `<name>.local` is announced only while sharing runs, stops on every path that stops sharing, and is
 * the only name besides the IP address that the Host check lets in.
 */
class LanNameAnnouncementTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val servers = mutableListOf<LanFileServer>()
    private val blockers = mutableListOf<ServerSocket>()
    private var now = 0L

    @After
    fun tearDown() {
        servers.forEach { it.stop() }
        blockers.forEach { it.close() }
    }

    private class FakeAnnouncer(var status: LanNameStatus = LanNameStatus.Announced) : LanNameAnnouncer {
        val names = mutableListOf<String>()
        val bindings = mutableListOf<WifiBinding>()
        val announcements = mutableListOf<LanAnnouncement>()
        val closes = AtomicInteger()

        override fun announce(name: String, binding: WifiBinding): LanAnnouncement {
            names += name
            bindings += binding
            return LanAnnouncement(status) { closes.incrementAndGet() }.also { announcements += it }
        }
    }

    private fun freePort(): Int = ServerSocket(0, 1, loopback).use { it.localPort }

    private fun server(
        announcer: LanNameAnnouncer,
        name: () -> String = { "hibreak" },
        ports: List<Int> = listOf(freePort()),
        address: Inet4Address? = loopback,
    ) = LanFileServer(
        storageRoot = temp.root,
        addressProvider = { address },
        ports = ports,
        random = SequenceRandom(482913, 105726, 333333, 271828),
        nanoTime = { now },
        sleep = { now += it },
        name = name,
        announcer = announcer,
    ).also { servers += it }

    private fun LanFileServer.running(): LanServerState.Running = start() as LanServerState.Running

    private fun statusFor(port: Int, host: String): String =
        Socket(loopback, port).use { socket ->
            socket.soTimeout = 5_000
            socket.getOutputStream().apply {
                write("GET / HTTP/1.1\r\nHost: $host\r\n\r\n".toByteArray(Charsets.UTF_8))
                flush()
            }
            socket.getInputStream().readBytes().toString(Charsets.UTF_8).substringBefore("\r\n")
        }

    private fun assertAccepted(port: Int, host: String) =
        assertFalse(host, statusFor(port, host).startsWith("HTTP/1.1 400"))

    private fun assertRefused(port: Int, host: String) =
        assertEquals(host, "HTTP/1.1 400 Bad Request", statusFor(port, host))

    @Test
    fun startingAnnouncesTheNameOnTheBoundWifiAndShowsItsAddress() {
        val announcer = FakeAnnouncer()

        val running = server(announcer).running()

        assertEquals(listOf("hibreak"), announcer.names)
        assertEquals(listOf(WifiBinding(loopback, network = null)), announcer.bindings)
        assertEquals("hibreak.local", running.localHost)
        assertEquals(LanNameStatus.Announced, running.nameStatus)
        assertEquals("http://hibreak.local:${running.port}", running.localAddress)
        assertEquals("http://127.0.0.1:${running.port}", running.address)
        assertEquals(0, announcer.closes.get())
    }

    @Test
    fun stoppingSharingStopsTheAnnouncementOnce() {
        val announcer = FakeAnnouncer()
        val server = server(announcer)
        server.start()

        server.stop()
        server.stop()

        assertEquals(1, announcer.closes.get())
    }

    @Test
    fun tooManyWrongPinsStopTheAnnouncementWithSharing() {
        val announcer = FakeAnnouncer()
        val server = server(announcer)
        val port = server.running().port
        val body = "pin=000000&next=%2F"
        repeat(LanAuth.MAX_WRONG_PINS_PER_SESSION) {
            Socket(loopback, port).use { socket ->
                socket.soTimeout = 5_000
                socket.getOutputStream().write(
                    (
                        "POST /signin HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nOrigin: http://127.0.0.1:$port\r\n" +
                            "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: ${body.length}\r\n\r\n$body"
                        ).toByteArray(Charsets.UTF_8),
                )
                socket.getInputStream().readBytes()
            }
        }

        waitUntil { server.state.value == LanServerState.Stopped(LanFailure.TooManyWrongPins) }
        assertEquals(1, announcer.closes.get())
    }

    @Test
    fun aStartThatFailsAnnouncesNothing() {
        val announcer = FakeAnnouncer()
        val busy = ServerSocket(0, 1, loopback).also { blockers += it }

        assertEquals(LanServerState.Stopped(LanFailure.NoWifi), server(announcer, address = null).start())
        assertEquals(LanServerState.Stopped(LanFailure.PortUnavailable), server(announcer, ports = listOf(busy.localPort)).start())

        assertTrue(announcer.names.isEmpty())
    }

    @Test
    fun theHostCheckLetsInOnlyTheAnnouncedNameAndTheAddressWithTheBoundPort() {
        val port = server(FakeAnnouncer()).running().port

        assertAccepted(port, "hibreak.local:$port")
        assertAccepted(port, "HiBreak.Local:$port")
        assertAccepted(port, "127.0.0.1:$port")
        assertRefused(port, "other.local:$port")
        assertRefused(port, "hibreak.local")
        assertRefused(port, "hibreak.local:${port + 1}")
    }

    @Test
    fun aNameAnotherDeviceUsesIsNotLetInAndOnlyTheAddressIsShown() {
        val running = server(FakeAnnouncer(LanNameStatus.InUse)).running()

        assertEquals(LanNameStatus.InUse, running.nameStatus)
        assertEquals("hibreak.local", running.localHost)
        assertNull(running.localAddress)
        assertRefused(running.port, "hibreak.local:${running.port}")
        assertAccepted(running.port, "127.0.0.1:${running.port}")
    }

    @Test
    fun anInvalidNameIsNeverAnnouncedOrLetIn() {
        val announcer = FakeAnnouncer()

        val running = server(announcer, name = { "bad name" }).running()

        assertTrue(announcer.names.isEmpty())
        assertNull(running.localHost)
        assertNull(running.localAddress)
        assertEquals(LanNameStatus.Unavailable, running.nameStatus)
        assertRefused(running.port, "bad name.local:${running.port}")
        assertAccepted(running.port, "127.0.0.1:${running.port}")
    }

    @Test
    fun aNameIsAnnouncedInLowercase() {
        val announcer = FakeAnnouncer()

        val running = server(announcer, name = { "My-Phone" }).running()

        assertEquals(listOf("my-phone"), announcer.names)
        assertEquals("my-phone.local", running.localHost)
    }

    @Test
    fun aNameThatCannotBeReadOrAnAnnouncerThatFailsLeavesOnlyTheAddress() {
        val unreadable = server(FakeAnnouncer(), name = { throw IllegalStateException("No settings") }).running()
        val failing = server({ _, _ -> throw IllegalStateException("No multicast") }).running()

        listOf(unreadable, failing).forEach { running ->
            assertEquals(LanNameStatus.Unavailable, running.nameStatus)
            assertNull(running.localAddress)
            assertRefused(running.port, "hibreak.local:${running.port}")
            assertAccepted(running.port, "127.0.0.1:${running.port}")
        }
    }

    @Test
    fun aRenameTakesEffectOnTheNextStartAndTheOldNameIsRefusedThen() {
        val announcer = FakeAnnouncer()
        var stored = "old-name"
        val port = freePort()
        val server = server(announcer, name = { stored }, ports = listOf(port))
        server.start()
        assertAccepted(port, "old-name.local:$port")

        stored = "new-name"
        server.stop()
        val running = server.running()

        assertEquals(listOf("old-name", "new-name"), announcer.names)
        assertEquals("http://new-name.local:$port", running.localAddress)
        assertAccepted(port, "new-name.local:$port")
        assertRefused(port, "old-name.local:$port")
        assertEquals(1, announcer.closes.get())
    }

    @Test
    fun aNameLostWhileSharingLeavesOnlyTheAddressAndIsRefusedFromThen() {
        listOf(LanNameStatus.Unavailable, LanNameStatus.InUse).forEach { status ->
            val announcer = FakeAnnouncer()
            val server = server(announcer)
            val started = server.running()
            val port = started.port
            assertAccepted(port, "hibreak.local:$port")

            announcer.announcements.single().lost(status)

            val running = server.state.value as LanServerState.Running
            assertEquals(started.copy(nameStatus = status), running)
            assertNull(running.localAddress)
            assertEquals("http://127.0.0.1:$port", running.address)
            assertRefused(port, "hibreak.local:$port")
            assertAccepted(port, "127.0.0.1:$port")
            server.stop()
            assertEquals(1, announcer.closes.get())
        }
    }

    @Test
    fun aNameLostBeforeStartFinishedIsShownAndRefusedToo() {
        val announcer = LanNameAnnouncer { _, _ ->
            LanAnnouncement(LanNameStatus.Announced).also { it.lost(LanNameStatus.Unavailable) }
        }
        val server = server(announcer)

        val running = server.running()

        assertEquals(LanNameStatus.Unavailable, running.nameStatus)
        assertEquals(running, server.state.value)
        assertNull(running.localAddress)
        assertRefused(running.port, "hibreak.local:${running.port}")
        assertAccepted(running.port, "127.0.0.1:${running.port}")
    }

    @Test
    fun aLossFromAnEarlierStartChangesNothing() {
        val announcer = FakeAnnouncer()
        val port = freePort()
        val server = server(announcer, ports = listOf(port))
        server.start()
        server.stop()
        announcer.announcements.first().lost(LanNameStatus.InUse)
        assertEquals(LanServerState.Stopped(), server.state.value)

        val running = server.running()
        announcer.announcements.first().lost(LanNameStatus.InUse)

        assertEquals(running, server.state.value)
        assertEquals(LanNameStatus.Announced, running.nameStatus)
        assertAccepted(port, "hibreak.local:$port")
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000
        while (!condition()) {
            if (System.nanoTime() > deadline) fail("Timed out")
            Thread.sleep(10)
        }
    }
}
