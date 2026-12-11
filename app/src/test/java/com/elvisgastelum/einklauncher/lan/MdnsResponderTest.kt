package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.MdnsMessages.TYPE_A
import com.elvisgastelum.einklauncher.lan.MdnsMessages.TYPE_AAAA
import com.elvisgastelum.einklauncher.lan.MdnsMessages.TYPE_ANY
import com.elvisgastelum.einklauncher.lan.MdnsMessages.TYPE_NSEC
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone answers for `<name>.local` only on its Wi-Fi, only for its own name, and stops when sharing stops. */
class MdnsResponderTest {
    private val phone = ipv4("192.168.1.5")
    private val host = MdnsHost("hibreak", phone)
    private val clock = FakeMillis()
    private val transport = FakeMdnsTransport(clock)
    private val mac = InetSocketAddress(ipv4("192.168.1.20"), 5353)
    private val responder = MdnsResponder(host, ::onWifiSubnet, transport) { clock.now }

    /** The phone's /24 Wi-Fi subnet, never the phone itself. */
    private fun onWifiSubnet(address: InetAddress): Boolean =
        address != phone && address.address.copyOf(3).contentEquals(phone.address.copyOf(3))

    private fun query(type: Int, name: String = "hibreak.local", unicast: Boolean = false) =
        MdnsPacket().question(name, type, unicast = unicast).build()

    /** Runs [MdnsResponder.serve] until the clock reaches [until], then closes it; returns why serving ended. */
    private fun serveUntil(until: Long): ServeEnd {
        transport.onReceive = { now -> if (now >= until) responder.close() }
        return responder.serve()
    }

    private fun answersIn(message: ByteArray) = MdnsMessages.parse(message)!!.answers.map { it.type }

    @Test
    fun probingSendsThreeProbesAQuarterSecondApartAndPassesWhenNobodyAnswers() {
        val start = clock.now

        assertEquals(ProbeResult.Free, responder.probe())

        assertEquals(3, transport.multicast.size)
        transport.multicast.forEach { assertArrayEquals(MdnsMessages.probe(host), it) }
        assertEquals(start + 750, clock.now)
    }

    @Test
    fun probingFailsWhenAnotherDeviceAnswersForTheName() {
        val other = MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS).answer("HIBREAK.local", TYPE_A, byteArrayOf(192.toByte(), 168.toByte(), 1, 9)).build()
        transport.arrive(clock.now + 100, other, mac)

        assertEquals(ProbeResult.Taken, responder.probe())
    }

    @Test
    fun probingFailsWhenAnotherDeviceProbesForTheNameWithAnotherAddress() {
        val otherProbe = MdnsPacket().question("hibreak.local", TYPE_ANY, unicast = true)
            .authority("hibreak.local", TYPE_A, byteArrayOf(192.toByte(), 168.toByte(), 1, 9)).build()
        transport.arrive(clock.now + 300, otherProbe, mac)

        assertEquals(ProbeResult.Taken, responder.probe())
    }

    @Test
    fun probingIgnoresOtherNamesOurOwnAddressAndDevicesOffTheWifi() {
        val elsewhere = InetSocketAddress(ipv4("10.0.0.7"), 5353)
        val claim = MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS).answer("hibreak.local", TYPE_A, byteArrayOf(10, 0, 0, 7)).build()
        transport.arrive(clock.now + 10, claim, elsewhere)
        transport.arrive(clock.now + 20, claim, InetSocketAddress(phone, 5353))
        transport.arrive(clock.now + 30, MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS).answer("other.local", TYPE_A, byteArrayOf(1, 2, 3, 4)).build(), mac)
        // Someone repeating the phone's own address is no conflict.
        transport.arrive(clock.now + 40, MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS).answer("hibreak.local", TYPE_A, phone.address).build(), mac)
        transport.arrive(clock.now + 50, byteArrayOf(1, 2, 3), mac)

        assertEquals(ProbeResult.Free, responder.probe())
    }

    @Test
    fun servingAnnouncesTwiceOneSecondApart() {
        val start = clock.now

        serveUntil(start + 5_000)

        assertEquals(3, transport.multicast.size) // two announcements and the goodbye
        transport.multicast.take(2).forEach { assertArrayEquals(MdnsMessages.response(host), it) }
        assertArrayEquals(MdnsMessages.goodbye(host), transport.multicast.last())
    }

    @Test
    fun aQuestionForTheNameFromTheWifiIsAnsweredToEveryone() {
        transport.arrive(clock.now + 3_000, query(TYPE_A, name = "HiBreak.Local"), mac)

        serveUntil(clock.now + 5_000)

        assertEquals(4, transport.multicast.size)
        assertArrayEquals(MdnsMessages.response(host), transport.multicast[2])
    }

    @Test
    fun anIpv6QuestionGetsTheNsecRecordAndAnAnyQuestionTheAddress() {
        transport.arrive(clock.now + 3_000, query(TYPE_AAAA), mac)
        transport.arrive(clock.now + 4_500, query(TYPE_ANY), mac)

        serveUntil(clock.now + 6_000)

        assertEquals(listOf(TYPE_NSEC), answersIn(transport.multicast[2]))
        assertEquals(listOf(TYPE_A), answersIn(transport.multicast[3]))
    }

    @Test
    fun questionsForOtherNamesTypesOrFromOffTheWifiGetNoAnswer() {
        val at = clock.now + 3_000
        transport.arrive(at, query(TYPE_A, name = "other.local"), mac)
        transport.arrive(at + 1, query(TYPE_A, name = "hibreak.local.evil"), mac)
        transport.arrive(at + 2, query(TYPE_A, name = "hibreak"), mac)
        transport.arrive(at + 3, query(16 /* TXT */), mac)
        transport.arrive(at + 4, query(TYPE_A), InetSocketAddress(ipv4("10.0.0.7"), 5353))
        transport.arrive(at + 5, query(TYPE_A), InetSocketAddress(phone, 5353))
        transport.arrive(at + 6, MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS).question("hibreak.local", TYPE_A).build(), mac)
        transport.arrive(at + 7, ByteArray(40) { 0xC0.toByte() }, mac)

        assertEquals(ServeEnd.Closed, serveUntil(clock.now + 5_000))

        assertEquals(3, transport.multicast.size) // two announcements and the goodbye
        assertTrue(transport.unicast.isEmpty())
    }

    @Test
    fun aComputerThatAlreadyKnowsTheAddressGetsNoAnswer() {
        val knowing = MdnsPacket().question("hibreak.local", TYPE_A).answer("hibreak.local", TYPE_A, phone.address, ttl = 100).build()
        val stale = MdnsPacket().question("hibreak.local", TYPE_A).answer("hibreak.local", TYPE_A, phone.address, ttl = 30).build()
        transport.arrive(clock.now + 3_000, knowing, mac)
        transport.arrive(clock.now + 4_500, stale, mac)

        serveUntil(clock.now + 6_000)

        assertEquals(4, transport.multicast.size) // only the stale one is answered
    }

    @Test
    fun answersToEveryoneAreAtLeastASecondApartAndAUnicastQuestionInBetweenIsAnsweredAlone() {
        val at = clock.now + 3_000
        transport.arrive(at, query(TYPE_A), mac)
        transport.arrive(at + 100, query(TYPE_A), mac)
        transport.arrive(at + 200, query(TYPE_A, unicast = true), mac)
        transport.arrive(at + 1_100, query(TYPE_A), mac)

        serveUntil(clock.now + 5_000)

        assertEquals(5, transport.multicast.size) // announcements, answers at +0 and +1100, goodbye
        val (message, target) = transport.unicast.single()
        assertEquals(mac, target)
        assertArrayEquals(MdnsMessages.response(host), message)
    }

    @Test
    fun aLegacyResolverGetsItsOwnAnswerWithItsId() {
        val resolver = InetSocketAddress(ipv4("192.168.1.20"), 53_412)
        transport.arrive(clock.now + 3_000, MdnsPacket(id = 0x4242).question("hibreak.local", TYPE_A).build(), resolver)

        serveUntil(clock.now + 5_000)

        val (message, target) = transport.unicast.single()
        assertEquals(resolver, target)
        val parsed = MdnsMessages.parse(message)!!
        assertEquals(0x4242, parsed.id)
        assertEquals(10L, parsed.answers.single().ttl)
    }

    @Test
    fun aLegacyQueryOfManyCopiesOfOneQuestionGetsOneQuestionBack() {
        val resolver = InetSocketAddress(ipv4("192.168.1.20"), 53_412)
        val packet = MdnsPacket(id = 7).apply { repeat(300) { question("hibreak.local", TYPE_A) } }.build()
        transport.arrive(clock.now + 3_000, packet, resolver)

        serveUntil(clock.now + 5_000)

        val (message, _) = transport.unicast.single()
        assertEquals(1, MdnsMessages.parse(message)!!.questions.size)
        assertTrue(message.size < packet.size)
    }

    @Test
    fun aSendThatThrowsAnythingStillLetsCloseReleaseTheSocket() {
        val throwing = object : MdnsTransport by transport {
            override fun sendMulticast(message: ByteArray) = throw IllegalStateException("Refused")
        }
        val responder = MdnsResponder(host, ::onWifiSubnet, throwing) { clock.now }

        responder.serve()
        responder.close()

        assertTrue(transport.closed)
    }

    @Test
    fun aGoodbyeThatThrowsAnythingStillClosesTheSocketOnce() {
        val goodbye = MdnsMessages.goodbye(host)
        val refusingGoodbye = object : MdnsTransport by transport {
            override fun sendMulticast(message: ByteArray) {
                if (message.contentEquals(goodbye)) throw IllegalStateException("Refused")
                transport.sendMulticast(message)
            }
        }
        val responder = MdnsResponder(host, ::onWifiSubnet, refusingGoodbye) { clock.now }
        val until = clock.now + 2_000
        transport.onReceive = { now -> if (now >= until) responder.close() }

        responder.serve()
        responder.close()

        assertTrue(transport.closed)
        assertEquals(2, transport.multicast.size)
        assertTrue(transport.multicast.all { it.contentEquals(MdnsMessages.response(host)) })
    }

    @Test
    fun answersToOneComputerAloneAreCappedPerSecond() {
        val resolver = InetSocketAddress(ipv4("192.168.1.20"), 53_412)
        repeat(50) { transport.arrive(clock.now + 3_000 + it, MdnsPacket(id = it).question("hibreak.local", TYPE_A).build(), resolver) }

        serveUntil(clock.now + 5_000)

        assertEquals(MdnsResponder.MAX_UNICAST_PER_SECOND, transport.unicast.size)
    }

    @Test
    fun closingSaysGoodbyeOnceClosesTheSocketAndSendsNothingAfter() {
        transport.arrive(clock.now + 3_000, query(TYPE_A), mac)
        val until = clock.now + 2_000
        transport.onReceive = { now -> if (now >= until) responder.close() }

        assertEquals(ServeEnd.Closed, responder.serve())
        responder.close()

        assertTrue(transport.closed)
        assertEquals(1, transport.multicast.count { it.contentEquals(MdnsMessages.goodbye(host)) })
        assertArrayEquals(MdnsMessages.goodbye(host), transport.multicast.last())
        assertEquals(ProbeResult.Failed, responder.probe())
    }

    @Test
    fun closingAfterAFailedProbeSaysNoGoodbyeForANameThePhoneNeverClaimed() {
        transport.arrive(clock.now + 100, MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS).answer("hibreak.local", TYPE_A, byteArrayOf(1, 2, 3, 4)).build(), mac)
        assertEquals(ProbeResult.Taken, responder.probe())

        responder.close()

        assertTrue(transport.closed)
        assertTrue(transport.multicast.none { it.contentEquals(MdnsMessages.goodbye(host)) })
    }

    @Test
    fun aFailingSendEndsServingWithoutThrowing() {
        transport.failSends = true

        assertEquals(ServeEnd.Failed, responder.serve())
        responder.close()

        assertTrue(transport.closed)
    }

    @Test
    fun aProbeThatCannotBeSentIsAFailureNotAClaimOnTheName() {
        transport.failSends = true

        assertEquals(ProbeResult.Failed, responder.probe())
    }

    @Test
    fun aSocketThatFailsWhileProbingIsAFailure() {
        transport.onReceive = { throw SocketException("Network is down") }

        assertEquals(ProbeResult.Failed, responder.probe())
    }

    @Test
    fun aSocketThatFailsWhileServingEndsItAsAFailure() {
        val until = clock.now + 3_000
        transport.onReceive = { now -> if (now >= until) throw SocketException("Network is down") }

        assertEquals(ServeEnd.Failed, responder.serve())
        assertEquals(2, transport.multicast.size)
    }

    @Test
    fun anotherDeviceAnsweringForTheNameWhileServingEndsItAsTaken() {
        val claim = MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS)
            .answer("HIBREAK.local", TYPE_A, byteArrayOf(192.toByte(), 168.toByte(), 1, 9)).build()
        transport.arrive(clock.now + 3_000, claim, mac)

        assertEquals(ServeEnd.Taken, serveUntil(clock.now + 10_000))
        assertTrue(transport.multicast.all { it.contentEquals(MdnsMessages.response(host)) })
    }

    @Test
    fun anotherDeviceOfferingAnIpv6AddressForTheNameWhileServingEndsItAsTaken() {
        val ipv6 = InetAddress.getByName("fe80::9").address
        transport.arrive(clock.now + 3_000, MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS).answer("hibreak.local", TYPE_AAAA, ipv6).build(), mac)

        assertEquals(ServeEnd.Taken, serveUntil(clock.now + 10_000))
    }

    @Test
    fun ourOwnAnswersAGoodbyeOtherNamesAndDevicesOffTheWifiAreNoClaimWhileServing() {
        val ours = MdnsMessages.response(host, answerA = true, answerNsec = true)
        val elsewhere = byteArrayOf(192.toByte(), 168.toByte(), 1, 9)
        fun claim(name: String, ttl: Long = 120) =
            MdnsPacket(flags = MdnsPacket.RESPONSE_FLAGS).answer(name, TYPE_A, elsewhere, ttl).build()
        // Our own answer looped back from the phone, and the same answer repeated by another device on the Wi-Fi.
        transport.arrive(clock.now + 2_500, ours, InetSocketAddress(phone, 5353))
        transport.arrive(clock.now + 2_600, ours, mac)
        // Another device saying goodbye to the name, claiming another name, or claiming it from off the Wi-Fi.
        transport.arrive(clock.now + 2_700, claim("hibreak.local", ttl = 0), mac)
        transport.arrive(clock.now + 2_800, claim("other.local"), mac)
        transport.arrive(clock.now + 2_900, claim("hibreak.local"), InetSocketAddress(ipv4("10.0.0.7"), 5353))

        assertEquals(ServeEnd.Closed, serveUntil(clock.now + 5_000))
        assertArrayEquals(MdnsMessages.goodbye(host), transport.multicast.last())
    }
}
