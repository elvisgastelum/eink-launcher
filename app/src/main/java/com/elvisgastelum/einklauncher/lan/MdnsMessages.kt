package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.data.settings.LanName
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress

/**
 * The one name the phone answers for in Multicast DNS (RFC 6762): `<name>.local` with the phone's Wi-Fi IPv4
 * [address]. [name] must already be a valid, lowercase [LanName].
 */
internal class MdnsHost(val name: String, val address: Inet4Address) {
    init {
        require(LanName.validOrNull(name) == name) { "Not a valid LAN name: $name" }
    }

    /** `<name>.local`, as a browser's Host header names it. */
    val hostName: String = name + LanName.SUFFIX

    /** The name's labels, lowercase, as [MdnsMessages.parse] reads them. */
    val labels: List<String> = listOf(name, LOCAL_LABEL)

    fun owns(labels: List<String>): Boolean = labels == this.labels

    private companion object {
        const val LOCAL_LABEL = "local"
    }
}

/**
 * A question of a query. [labels] are its name's first [MdnsMessages.MAX_KEPT_LABELS] labels, lowercase; [type] and
 * [questionClass] are as sent, without the unicast-response bit.
 */
internal data class MdnsQuestion(
    val labels: List<String>,
    val type: Int,
    val questionClass: Int,
    val unicastResponse: Boolean,
)

/** A resource record. [labels] are as in [MdnsQuestion]; [recordClass] is without the cache-flush bit; [data] is the raw RDATA. */
internal class MdnsRecord(
    val labels: List<String>,
    val type: Int,
    val recordClass: Int,
    val ttl: Long,
    val data: ByteArray,
)

/** A message read by [MdnsMessages.parse]: its [id], whether it [isResponse], and every section. */
internal class MdnsMessage(
    val id: Int,
    val isResponse: Boolean,
    val questions: List<MdnsQuestion>,
    val answers: List<MdnsRecord>,
    val authority: List<MdnsRecord>,
    val additional: List<MdnsRecord>,
) {
    val records: List<MdnsRecord> get() = answers + authority + additional
}

/**
 * Reads and writes the few Multicast DNS messages that answering for one [MdnsHost] needs. The parser takes
 * datagrams from anyone on the Wi-Fi, so it never trusts a count or a length: every read is checked against the
 * datagram's end, a name is at most 255 bytes, following at most [MAX_POINTER_JUMPS] compression pointers stops any
 * loop, and only a name's first [MAX_KEPT_LABELS] labels are kept, so a packet of pointers to long chains of short
 * labels costs reading, not memory. A message it cannot read is null, never an exception.
 */
internal object MdnsMessages {
    const val PORT = 5353

    /** 224.0.0.251, the IPv4 Multicast DNS group. Built from its bytes, so nothing is looked up. */
    val GROUP: Inet4Address =
        InetAddress.getByAddress(byteArrayOf(224.toByte(), 0, 0, 251.toByte())) as Inet4Address

    /** RFC 6762 section 10: two minutes for a host name's address record. */
    const val TTL_SECONDS = 120L

    /** RFC 6762 section 6.7: answers to a legacy (one-shot) resolver keep at most 10 seconds. */
    const val LEGACY_TTL_SECONDS = 10L

    /** RFC 6762 section 17: a Multicast DNS message is at most 9000 bytes. */
    const val MAX_MESSAGE_BYTES = 9000

    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val TYPE_NSEC = 47
    const val TYPE_ANY = 255
    const val CLASS_IN = 1
    const val CLASS_ANY = 255

    /**
     * How many labels of a name are kept. The phone's name has two (`<name>`, `local`), so a name cut at three can
     * never be mistaken for it.
     */
    const val MAX_KEPT_LABELS = 3

    private const val HEADER_BYTES = 12
    private const val FLAG_RESPONSE = 0x8000
    private const val FLAG_AUTHORITATIVE = 0x0400
    private const val TOP_BIT = 0x8000
    private const val MAX_NAME_BYTES = 255
    private const val MAX_LABEL_BYTES = 63
    private const val MAX_POINTER_JUMPS = 32

    /** The datagram's first [length] bytes as a message, or null when it is not a well-formed query or response. */
    fun parse(datagram: ByteArray, length: Int = datagram.size): MdnsMessage? {
        val end = length.coerceAtMost(datagram.size)
        if (end < HEADER_BYTES) return null
        val reader = Reader(datagram, end)
        val id = reader.u16(0)
        val flags = reader.u16(2)
        val opcode = (flags shr 11) and 0xF
        val rcode = flags and 0xF
        // RFC 6762 sections 18.3 and 18.11: other opcodes and any error code are ignored.
        if (opcode != 0 || rcode != 0) return null
        val counts = IntArray(4) { reader.u16(4 + 2 * it) }
        var offset = HEADER_BYTES
        val questions = ArrayList<MdnsQuestion>()
        repeat(counts[0]) {
            val name = reader.name(offset) ?: return null
            if (name.end + 4 > end) return null
            val type = reader.u16(name.end)
            val rawClass = reader.u16(name.end + 2)
            questions += MdnsQuestion(name.labels, type, rawClass and TOP_BIT.inv(), rawClass and TOP_BIT != 0)
            offset = name.end + 4
        }
        val sections = Array(3) { ArrayList<MdnsRecord>() }
        for (section in 0 until 3) {
            repeat(counts[section + 1]) {
                val name = reader.name(offset) ?: return null
                if (name.end + 10 > end) return null
                val type = reader.u16(name.end)
                val rawClass = reader.u16(name.end + 2)
                val ttl = reader.u32(name.end + 4)
                val dataLength = reader.u16(name.end + 8)
                val dataStart = name.end + 10
                if (dataStart + dataLength > end) return null
                sections[section] += MdnsRecord(
                    name.labels,
                    type,
                    rawClass and TOP_BIT.inv(),
                    ttl,
                    datagram.copyOfRange(dataStart, dataStart + dataLength),
                )
                offset = dataStart + dataLength
            }
        }
        return MdnsMessage(id, flags and FLAG_RESPONSE != 0, questions, sections[0], sections[1], sections[2])
    }

    /**
     * A multicast response for [host]: [answerA] puts its address record in the answers, [answerNsec] its NSEC
     * record, which says the name has no other address type (RFC 6762 section 6.1), so a computer asking for an
     * IPv6 address stops waiting for one. The record not answered goes in the additional section. Both carry the
     * cache-flush bit: the phone is the only device with this name.
     */
    fun response(host: MdnsHost, answerA: Boolean = true, answerNsec: Boolean = false): ByteArray =
        responseMessage(host, answerA, answerNsec, TTL_SECONDS, id = 0, echoed = emptyList(), cacheFlush = true)

    /**
     * The goodbye (RFC 6762 section 10.1): [host]'s records with a TTL of 0, so every computer forgets them at once.
     * Without the cache-flush bit, it removes only these records, never another device's.
     */
    fun goodbye(host: MdnsHost): ByteArray =
        responseMessage(host, answerA = true, answerNsec = false, 0, id = 0, echoed = emptyList(), cacheFlush = false)

    /**
     * The answer to a legacy resolver that asked from a port other than 5353 (RFC 6762 section 6.7): sent to it
     * alone, with its [id] and its [questions] repeated, a TTL of at most 10 seconds and no cache-flush bit. Each
     * distinct question is repeated once, so a query of many copies of one question gets a small answer.
     */
    fun legacyResponse(
        host: MdnsHost,
        id: Int,
        questions: List<MdnsQuestion>,
        answerA: Boolean,
        answerNsec: Boolean,
    ): ByteArray =
        responseMessage(host, answerA, answerNsec, LEGACY_TTL_SECONDS, id, questions.distinct(), cacheFlush = false)

    /**
     * A probe (RFC 6762 section 8.1): a query for any record of [host]'s name that asks for unicast answers, with
     * the address record the phone means to claim in the authority section.
     */
    fun probe(host: MdnsHost): ByteArray {
        val out = Writer()
        out.header(id = 0, flags = 0, questions = 1, answers = 0, authority = 1, additional = 0)
        out.name(host.labels)
        out.u16(TYPE_ANY)
        out.u16(CLASS_IN or TOP_BIT)
        out.addressRecord(host, CLASS_IN, TTL_SECONDS)
        return out.toByteArray()
    }

    private fun responseMessage(
        host: MdnsHost,
        answerA: Boolean,
        answerNsec: Boolean,
        ttlSeconds: Long,
        id: Int,
        echoed: List<MdnsQuestion>,
        cacheFlush: Boolean,
    ): ByteArray {
        val recordClass = if (cacheFlush) CLASS_IN or TOP_BIT else CLASS_IN
        val out = Writer()
        val answerCount = (if (answerA) 1 else 0) + (if (answerNsec) 1 else 0)
        out.header(id, FLAG_RESPONSE or FLAG_AUTHORITATIVE, echoed.size, answerCount, authority = 0, additional = 2 - answerCount)
        echoed.forEach { question ->
            out.name(question.labels)
            out.u16(question.type)
            out.u16(question.questionClass)
        }
        if (answerA) out.addressRecord(host, recordClass, ttlSeconds)
        if (answerNsec) out.nsecRecord(host, recordClass, ttlSeconds)
        if (!answerA) out.addressRecord(host, recordClass, ttlSeconds)
        if (!answerNsec) out.nsecRecord(host, recordClass, ttlSeconds)
        return out.toByteArray()
    }

    /** A name read at some offset: its lowercase [labels] and where the bytes after it start. */
    private class Name(val labels: List<String>, val end: Int)

    private class Reader(private val bytes: ByteArray, private val end: Int) {
        fun u8(at: Int): Int = bytes[at].toInt() and 0xFF

        fun u16(at: Int): Int = (u8(at) shl 8) or u8(at + 1)

        fun u32(at: Int): Long = (u16(at).toLong() shl 16) or u16(at + 2).toLong()

        /**
         * The name at [start], following compression pointers, or null when it runs past the end, holds a label
         * of a reserved kind, is longer than 255 bytes or follows too many pointers. Letters are lowercased, so
         * comparing names ignores ASCII case as DNS does; other bytes are kept, so they never match an ASCII name.
         */
        fun name(start: Int): Name? {
            val labels = ArrayList<String>(2)
            var at = start
            var after = -1
            var jumps = 0
            var nameBytes = 1
            while (true) {
                if (at >= end) return null
                val length = u8(at)
                when (length and 0xC0) {
                    0x00 -> {
                        if (length == 0) return Name(labels, if (after >= 0) after else at + 1)
                        if (at + 1 + length > end) return null
                        nameBytes += length + 1
                        if (nameBytes > MAX_NAME_BYTES) return null
                        if (labels.size < MAX_KEPT_LABELS) {
                            labels += String(CharArray(length) { asciiLowercase(u8(at + 1 + it)) })
                        }
                        at += 1 + length
                    }
                    0xC0 -> {
                        if (at + 1 >= end || ++jumps > MAX_POINTER_JUMPS) return null
                        if (after < 0) after = at + 2
                        at = ((length and 0x3F) shl 8) or u8(at + 1)
                    }
                    else -> return null
                }
            }
        }
    }

    private class Writer {
        private val out = ByteArrayOutputStream(128)

        fun u8(value: Int) = out.write(value and 0xFF)

        fun u16(value: Int) {
            u8(value shr 8)
            u8(value)
        }

        fun u32(value: Long) {
            u16((value shr 16).toInt())
            u16(value.toInt())
        }

        fun header(id: Int, flags: Int, questions: Int, answers: Int, authority: Int, additional: Int) {
            u16(id)
            u16(flags)
            u16(questions)
            u16(answers)
            u16(authority)
            u16(additional)
        }

        /** Writes [labels] in full; the messages are small enough that compression saves nothing worth the risk. */
        fun name(labels: List<String>) {
            labels.forEach { label ->
                val bytes = label.toByteArray(Charsets.US_ASCII)
                require(bytes.size in 1..MAX_LABEL_BYTES) { "Bad label: $label" }
                u8(bytes.size)
                out.write(bytes)
            }
            u8(0)
        }

        fun addressRecord(host: MdnsHost, recordClass: Int, ttlSeconds: Long) {
            name(host.labels)
            u16(TYPE_A)
            u16(recordClass)
            u32(ttlSeconds)
            val address = host.address.address
            u16(address.size)
            out.write(address)
        }

        /** The NSEC record of RFC 6762 section 6.1: the next name is the name itself, and only type A is set. */
        fun nsecRecord(host: MdnsHost, recordClass: Int, ttlSeconds: Long) {
            name(host.labels)
            u16(TYPE_NSEC)
            u16(recordClass)
            u32(ttlSeconds)
            val nameBytes = host.labels.sumOf { it.length + 1 } + 1
            u16(nameBytes + NSEC_BITMAP.size)
            name(host.labels)
            out.write(NSEC_BITMAP)
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    /** Window 0, one byte of bitmap, the bit for type 1 (A) set. */
    private val NSEC_BITMAP = byteArrayOf(0, 1, 0x40)

    private fun asciiLowercase(byte: Int): Char = (if (byte in 'A'.code..'Z'.code) byte + 32 else byte).toChar()
}
