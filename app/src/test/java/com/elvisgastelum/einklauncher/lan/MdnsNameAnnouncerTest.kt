package com.elvisgastelum.einklauncher.lan

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The announcer holds the Wi-Fi multicast lock and the socket only while the name is announced, and releases both on
 * every other path; it answers only senders on the Wi-Fi subnet.
 */
class MdnsNameAnnouncerTest {
    private val phone = ipv4("192.168.1.5")
    private val binding = WifiBinding(phone, network = "100", prefixLength = 24)
    private val clock = AtomicLong(1_000)

    private class FakeLock : MulticastHold {
        var acquired = 0
        var released = 0
        var held = false

        override fun acquire() {
            acquired++
            held = true
        }

        override fun release() {
            if (held) released++
            held = false
        }
    }

    /** A socket that the responder's own thread may use: waits a few milliseconds for each datagram. */
    private inner class ThreadedTransport : WifiMdnsTransport {
        val sent = CopyOnWriteArrayList<ByteArray>()
        val incoming = LinkedBlockingQueue<MdnsDatagram>()

        @Volatile
        var closed = false

        /** Which sends fail, as when the Wi-Fi goes or Android refuses them. */
        @Volatile
        var failSend: (ByteArray) -> Boolean = { false }

        /** True once the socket fails, as when the Wi-Fi goes. */
        @Volatile
        var failReceives = false

        override fun isOnLink(address: InetAddress): Boolean = isOnWifiSubnet(address, phone, 24)

        override fun receive(timeoutMillis: Int): MdnsDatagram? {
            if (closed) throw SocketException("Socket closed")
            if (failReceives) throw SocketException("Network is down")
            val datagram = incoming.poll(5, TimeUnit.MILLISECONDS)
            if (datagram == null) clock.addAndGet(timeoutMillis.toLong())
            if (closed) throw SocketException("Socket closed")
            return datagram
        }

        override fun sendMulticast(message: ByteArray) {
            if (closed) throw SocketException("Socket closed")
            if (failSend(message)) throw SocketException("Network is unreachable")
            sent += message
        }

        override fun sendUnicast(message: ByteArray, target: InetSocketAddress) = sendMulticast(message)

        override fun close() {
            closed = true
        }
    }

    private fun announcer(lock: FakeLock?, open: (WifiBinding) -> WifiMdnsTransport) =
        MdnsNameAnnouncer({ lock }, open, clock::get)

    private fun mdnsThreadAlive() = Thread.getAllStackTraces().keys.any { it.name == "lan-mdns" && it.isAlive }

    private val host = MdnsHost("hibreak", phone)

    private fun announcedTwice(transport: ThreadedTransport) =
        waitUntil { transport.sent.count { it.contentEquals(MdnsMessages.response(host)) } == 2 }

    /** Checks that the name was lost with [status] after the socket was closed and the lock released. */
    private fun assertLostAndReleased(
        status: LanNameStatus,
        lost: LinkedBlockingQueue<LanNameStatus>,
        transport: ThreadedTransport,
        lock: FakeLock,
    ) {
        assertEquals(status, lost.poll(5, TimeUnit.SECONDS))
        assertTrue(transport.closed)
        assertFalse(lock.held)
        assertEquals(1, lock.released)
        waitUntil { !mdnsThreadAlive() }
    }

    @Test
    fun anAnnouncedNameHoldsTheLockUntilClosedThenSaysGoodbyeAndReleasesEverything() {
        val lock = FakeLock()
        val transport = ThreadedTransport()

        val lost = LinkedBlockingQueue<LanNameStatus>()

        val announcement = announcer(lock) { transport }.announce("hibreak", binding)
        announcement.whenLost { lost += it }

        assertEquals(LanNameStatus.Announced, announcement.status)
        assertTrue(lock.held)
        announcedTwice(transport)
        assertTrue(mdnsThreadAlive())

        announcement.close()
        announcement.close()

        assertTrue(lost.isEmpty())

        assertTrue(transport.closed)
        assertArrayEquals(MdnsMessages.goodbye(MdnsHost("hibreak", phone)), transport.sent.last())
        assertEquals(1, lock.acquired)
        assertEquals(1, lock.released)
        assertFalse(lock.held)
        assertFalse(mdnsThreadAlive())
    }

    @Test
    fun aNameAnotherDeviceAnswersForClosesTheSocketAndReleasesTheLock() {
        val lock = FakeLock()
        val transport = ThreadedTransport()
        transport.incoming += MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS)
            .answer("hibreak.local", MdnsMessages.TYPE_A, byteArrayOf(192.toByte(), 168.toByte(), 1, 9))
            .build()
            .let { MdnsDatagram(it, it.size, InetSocketAddress(ipv4("192.168.1.9"), 5353)) }

        val announcement = announcer(lock) { transport }.announce("hibreak", binding)

        assertEquals(LanNameStatus.InUse, announcement.status)
        assertTrue(transport.closed)
        assertFalse(lock.held)
        assertEquals(1, lock.released)
        // Never claimed, so no goodbye that could make computers forget the other device's record.
        assertTrue(transport.sent.none { it.contentEquals(MdnsMessages.goodbye(MdnsHost("hibreak", phone))) })
        assertFalse(mdnsThreadAlive())
    }

    @Test
    fun aSocketThatCannotOpenReleasesTheLock() {
        val lock = FakeLock()

        val announcement = announcer(lock) { throw IOException("Address already in use") }.announce("hibreak", binding)

        assertEquals(LanNameStatus.Unavailable, announcement.status)
        assertEquals(1, lock.acquired)
        assertFalse(lock.held)
    }

    @Test
    fun aLockThatCannotBeTakenOpensNoSocket() {
        val lock = object : MulticastHold {
            override fun acquire() = throw SecurityException("No CHANGE_WIFI_MULTICAST_STATE")

            override fun release() = Unit
        }
        var opened = 0

        val announcement = MdnsNameAnnouncer({ lock }, { opened++; ThreadedTransport() }, clock::get)
            .announce("hibreak", binding)

        assertEquals(LanNameStatus.Unavailable, announcement.status)
        assertEquals(0, opened)
    }

    @Test
    fun aSocketThatFailsWhileProbingIsClosedAndTheLockReleased() {
        val lock = FakeLock()
        val transport = object : WifiMdnsTransport {
            var closed = false

            override fun isOnLink(address: InetAddress) = true

            override fun receive(timeoutMillis: Int): MdnsDatagram? = throw SocketException("Network is down")

            override fun sendMulticast(message: ByteArray) = Unit

            override fun sendUnicast(message: ByteArray, target: InetSocketAddress) = Unit

            override fun close() {
                closed = true
            }
        }

        val announcement = announcer(lock) { transport }.announce("hibreak", binding)

        assertEquals(LanNameStatus.Unavailable, announcement.status)
        assertTrue(transport.closed)
        assertFalse(lock.held)
    }

    @Test
    fun withoutWifiOrWithAnInvalidNameNothingIsTaken() {
        val lock = FakeLock()
        var opened = 0

        assertEquals(LanNameStatus.Unavailable, announcer(null) { opened++; ThreadedTransport() }.announce("hibreak", binding).status)
        assertEquals(LanNameStatus.Unavailable, announcer(lock) { opened++; ThreadedTransport() }.announce("bad name", binding).status)

        assertEquals(0, opened)
        assertEquals(0, lock.acquired)
    }

    @Test
    fun aProbeThatCannotBeSentLeavesTheNameUnavailableNotInUse() {
        val lock = FakeLock()
        val transport = ThreadedTransport().apply { failSend = { true } }

        val announcement = announcer(lock) { transport }.announce("hibreak", binding)

        assertEquals(LanNameStatus.Unavailable, announcement.status)
        assertTrue(transport.closed)
        assertFalse(lock.held)
        assertFalse(mdnsThreadAlive())
    }

    @Test
    fun anAnnouncementThatCannotBeSentReleasesEverythingAndReportsTheNameLost() {
        val lock = FakeLock()
        val probe = MdnsMessages.probe(host)
        val transport = ThreadedTransport().apply { failSend = { !it.contentEquals(probe) } }
        val lost = LinkedBlockingQueue<LanNameStatus>()

        val announcement = announcer(lock) { transport }.announce("hibreak", binding)
        announcement.whenLost { lost += it }

        assertEquals(LanNameStatus.Announced, announcement.status)
        assertLostAndReleased(LanNameStatus.Unavailable, lost, transport, lock)
        announcement.close()
        assertEquals(1, lock.released)
        assertTrue(lost.isEmpty())
    }

    @Test
    fun aSocketThatFailsWhileServingReleasesEverythingAndReportsTheNameLost() {
        val lock = FakeLock()
        val transport = ThreadedTransport()
        val lost = LinkedBlockingQueue<LanNameStatus>()
        val announcement = announcer(lock) { transport }.announce("hibreak", binding)
        announcement.whenLost { lost += it }
        announcedTwice(transport)

        transport.failReceives = true

        assertLostAndReleased(LanNameStatus.Unavailable, lost, transport, lock)
        announcement.close()
        assertTrue(lost.isEmpty())
    }

    @Test
    fun anotherDeviceTakingTheNameWhileServingSaysGoodbyeReleasesEverythingAndReportsItInUse() {
        val lock = FakeLock()
        val transport = ThreadedTransport()
        val lost = LinkedBlockingQueue<LanNameStatus>()
        val announcement = announcer(lock) { transport }.announce("hibreak", binding)
        announcement.whenLost { lost += it }
        announcedTwice(transport)

        val claim = MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS)
            .answer("hibreak.local", MdnsMessages.TYPE_A, byteArrayOf(192.toByte(), 168.toByte(), 1, 9))
            .build()
        transport.incoming += MdnsDatagram(claim, claim.size, InetSocketAddress(ipv4("192.168.1.9"), 5353))

        assertLostAndReleased(LanNameStatus.InUse, lost, transport, lock)
        assertArrayEquals(MdnsMessages.goodbye(host), transport.sent.last())
        announcement.close()
        assertTrue(lost.isEmpty())
    }

    @Test
    fun aLossReportedBeforeAnyoneListensIsToldToTheFirstListener() {
        val announcement = LanAnnouncement(LanNameStatus.Announced)
        val lost = mutableListOf<LanNameStatus>()

        announcement.lost(LanNameStatus.InUse)
        announcement.lost(LanNameStatus.Unavailable)
        announcement.whenLost { lost += it }

        assertEquals(listOf(LanNameStatus.InUse), lost)
    }

    @Test
    fun aLossAfterCloseIsNeverReported() {
        val announcement = LanAnnouncement(LanNameStatus.Announced)
        val lost = mutableListOf<LanNameStatus>()
        announcement.whenLost { lost += it }

        announcement.close()
        announcement.lost(LanNameStatus.Unavailable)

        assertTrue(lost.isEmpty())
    }

    @Test
    fun onlyOtherAddressesOnTheWifiSubnetCount() {
        assertTrue(isOnWifiSubnet(ipv4("192.168.1.20"), phone, 24))
        assertTrue(isOnWifiSubnet(ipv4("192.168.1.255"), phone, 24))
        assertFalse(isOnWifiSubnet(ipv4("192.168.2.20"), phone, 24))
        assertFalse(isOnWifiSubnet(phone, phone, 24))
        assertFalse(isOnWifiSubnet(InetAddress.getByName("fe80::1"), phone, 24))
        assertTrue(isOnWifiSubnet(ipv4("10.200.3.4"), ipv4("10.0.0.5"), 8))
        assertFalse(isOnWifiSubnet(ipv4("11.0.0.1"), ipv4("10.0.0.5"), 8))
        assertFalse(isOnWifiSubnet(ipv4("192.168.1.6"), phone, 32))
        assertFalse(isOnWifiSubnet(ipv4("10.0.0.1"), ipv4("10.0.0.5"), 7))
        assertFalse(isOnWifiSubnet(ipv4("10.0.0.1"), ipv4("10.0.0.5"), 33))
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000
        while (!condition()) {
            if (System.nanoTime() > deadline) fail("Timed out")
            Thread.sleep(5)
        }
    }
}
