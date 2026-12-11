package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.MdnsMessages.CLASS_IN
import com.elvisgastelum.einklauncher.lan.MdnsMessages.TYPE_A
import com.elvisgastelum.einklauncher.lan.MdnsMessages.TYPE_AAAA
import com.elvisgastelum.einklauncher.lan.MdnsMessages.TYPE_NSEC
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Multicast DNS messages the phone reads and writes for `<name>.local` (RFC 6762). */
class MdnsMessagesTest {
    private val host = MdnsHost("hibreak", ipv4("192.168.1.5"))

    @Test
    fun theHostIsOneValidLowercaseName() {
        assertEquals("hibreak.local", host.hostName)
        assertEquals(listOf("hibreak", "local"), host.labels)
        listOf("HiBreak", "hi.break", "", "-x", "a".repeat(64), " hibreak").forEach { name ->
            assertThrows(name, IllegalArgumentException::class.java) { MdnsHost(name, ipv4("192.168.1.5")) }
        }
    }

    @Test
    fun aResponseCarriesTheAddressAndAnNsecRecordWithTheCacheFlushBit() {
        val bytes = MdnsMessages.response(host)

        // Header: id 0, response + authoritative, no questions, one answer, one additional record.
        assertArrayEquals(bytes { u16(0); u16(0x8400); u16(0); u16(1); u16(0); u16(1) }, bytes.copyOf(12))
        val message = MdnsMessages.parse(bytes)!!
        assertTrue(message.isResponse)
        val a = message.answers.single()
        assertEquals(listOf("hibreak", "local"), a.labels)
        assertEquals(TYPE_A, a.type)
        assertEquals(CLASS_IN, a.recordClass)
        assertEquals(120L, a.ttl)
        assertArrayEquals(byteArrayOf(192.toByte(), 168.toByte(), 1, 5), a.data)
        val nsec = message.additional.single()
        assertEquals(TYPE_NSEC, nsec.type)
        // Next name: the name itself; then window 0, one byte, only type A (bit 1) set.
        assertArrayEquals(bytes { name("hibreak.local"); u8(0); u8(1); u8(0x40) }, nsec.data)
        // Both records set the cache-flush bit (top bit of the class): the phone alone owns the name.
        val answerClass = bytes.copyOfRange(12 + 15 + 2, 12 + 15 + 4)
        assertArrayEquals(byteArrayOf(0x80.toByte(), 0x01), answerClass)
    }

    @Test
    fun anIpv6QuestionIsAnsweredWithTheNsecRecordAndTheAddressAsExtra() {
        val message = MdnsMessages.parse(MdnsMessages.response(host, answerA = false, answerNsec = true))!!

        assertEquals(listOf(TYPE_NSEC), message.answers.map { it.type })
        assertEquals(listOf(TYPE_A), message.additional.map { it.type })
    }

    @Test
    fun theGoodbyeHasATtlOfZeroAndNoCacheFlushBit() {
        val bytes = MdnsMessages.goodbye(host)
        val message = MdnsMessages.parse(bytes)!!

        assertEquals(listOf(0L, 0L), message.records.map { it.ttl })
        val answerClass = bytes.copyOfRange(12 + 15 + 2, 12 + 15 + 4)
        assertArrayEquals(byteArrayOf(0x00, 0x01), answerClass)
    }

    @Test
    fun aLegacyAnswerRepeatsTheQuestionAndIdWithATenSecondTtlAndNoCacheFlush() {
        val question = MdnsMessages.parse(MdnsPacket(id = 0x1234).question("hibreak.local", TYPE_A).build())!!.questions

        val bytes = MdnsMessages.legacyResponse(host, 0x1234, question, answerA = true, answerNsec = false)
        val message = MdnsMessages.parse(bytes)!!

        assertEquals(0x1234, message.id)
        assertEquals(question, message.questions)
        assertEquals(10L, message.answers.single().ttl)
        assertArrayEquals(byteArrayOf(0x00, 0x01), bytes.copyOfRange(12 + 19 + 15 + 2, 12 + 19 + 15 + 4))
    }

    @Test
    fun aProbeAsksForAnyRecordWithAUnicastAnswerAndOffersTheAddress() {
        val message = MdnsMessages.parse(MdnsMessages.probe(host))!!

        assertFalse(message.isResponse)
        val question = message.questions.single()
        assertEquals(listOf("hibreak", "local"), question.labels)
        assertEquals(MdnsMessages.TYPE_ANY, question.type)
        assertTrue(question.unicastResponse)
        val offered = message.authority.single()
        assertEquals(TYPE_A, offered.type)
        assertArrayEquals(host.address.address, offered.data)
    }

    @Test
    fun namesAreReadInLowercaseAndThroughCompressionPointers() {
        // The second question's name points back at the first ("hibreak.local" at offset 12).
        val packet = bytes {
            u16(7); u16(0); u16(2); u16(0); u16(0); u16(0)
            name("HiBreak.LOCAL"); u16(TYPE_A); u16(CLASS_IN or 0x8000)
            u8(0xC0); u8(12); u16(TYPE_AAAA); u16(CLASS_IN)
        }

        val message = MdnsMessages.parse(packet)!!

        assertEquals(7, message.id)
        assertEquals(
            listOf(
                MdnsQuestion(listOf("hibreak", "local"), TYPE_A, CLASS_IN, unicastResponse = true),
                MdnsQuestion(listOf("hibreak", "local"), TYPE_AAAA, CLASS_IN, unicastResponse = false),
            ),
            message.questions,
        )
    }

    @Test
    fun onlyTheFirstThreeLabelsOfANameAreKept() {
        val packet = MdnsPacket().question("hibreak.local.a.b.c", TYPE_A).question("x.y", TYPE_A).build()

        val questions = MdnsMessages.parse(packet)!!.questions

        assertEquals(listOf("hibreak", "local", "a"), questions[0].labels)
        assertFalse(host.owns(questions[0].labels))
        assertEquals(listOf("x", "y"), questions[1].labels)
    }

    @Test
    fun otherBytesInANameNeverMatchAnAsciiName() {
        // A Kelvin sign or a dotless i would match "k" or "i" under Unicode case rules; bytes are kept as they are.
        val packet = bytes {
            u16(0); u16(0); u16(1); u16(0); u16(0); u16(0)
            u8(7); write(byteArrayOf('h'.code.toByte(), 0xC4.toByte(), 'b'.code.toByte(), 'r'.code.toByte(), 'e'.code.toByte(), 'a'.code.toByte(), 'k'.code.toByte()))
            u8(5); write("local".toByteArray()); u8(0)
            u16(TYPE_A); u16(CLASS_IN)
        }

        assertFalse(host.owns(MdnsMessages.parse(packet)!!.questions.single().labels))
    }

    @Test
    fun malformedMessagesAreNull() {
        val header = bytes { u16(0); u16(0); u16(1); u16(0); u16(0); u16(0) }
        listOf(
            "shorter than a header" to ByteArray(11),
            "a question past the end" to header,
            "a label past the end" to header + bytes { u8(20); write("short".toByteArray()) },
            "no type after the name" to header + bytes { name("hibreak.local"); u8(0) },
            "a pointer to itself" to header + bytes { u8(0xC0); u8(12); u16(1); u16(1) },
            "a pointer loop" to header + bytes { u8(1); u8('a'.code); u8(0xC0); u8(12); u16(1); u16(1) },
            "a pointer past the end" to header + bytes { u8(0xC0); u8(200); u16(1); u16(1) },
            "a reserved label kind" to header + bytes { u8(0x40); u16(1); u16(1) },
            "a name over 255 bytes" to header + bytes { repeat(5) { u8(63); write(ByteArray(63) { 'a'.code.toByte() }) }; u8(0); u16(1); u16(1) },
            "a record whose data runs past the end" to bytes { u16(0); u16(0x8400); u16(0); u16(1); u16(0); u16(0); name("hibreak.local"); u16(1); u16(1); u16(0); u16(120); u16(4); u8(1) },
            "an opcode other than query" to bytes { u16(0); u16(0x2800); u16(0); u16(0); u16(0); u16(0) },
            "an error code" to bytes { u16(0); u16(0x8403); u16(0); u16(0); u16(0); u16(0) },
        ).forEach { (what, packet) -> assertNull(what, MdnsMessages.parse(packet)) }
    }

    @Test
    fun aLengthShorterThanTheBufferIsRespected() {
        val packet = MdnsPacket().question("hibreak.local", TYPE_A).build()
        val buffer = packet + ByteArray(100) { 0xC0.toByte() }

        assertNotNull(MdnsMessages.parse(buffer, packet.size))
        assertNull(MdnsMessages.parse(buffer, packet.size - 1))
    }

    @Test
    fun randomBytesNeverThrow() {
        val random = Random(80)
        repeat(20_000) {
            val packet = random.nextBytes(random.nextInt(0, 600))
            // Keep the counts small sometimes so the parser gets past the header.
            if (packet.size >= 12 && random.nextBoolean()) {
                for (i in 4 until 12 step 2) {
                    packet[i] = 0
                    packet[i + 1] = random.nextInt(0, 4).toByte()
                }
                packet[2] = (packet[2].toInt() and 0x87).toByte()
                packet[3] = (packet[3].toInt() and 0xF0).toByte()
            }
            MdnsMessages.parse(packet)
        }
    }
}
