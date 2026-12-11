package com.elvisgastelum.einklauncher.lan

import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress

/** Builds Multicast DNS messages the way a computer on the Wi-Fi would send them, byte by byte. */
internal class MdnsPacket(private val id: Int = 0, private val flags: Int = 0) {
    private class Entry(val bytes: ByteArray)

    private val questions = mutableListOf<Entry>()
    private val answers = mutableListOf<Entry>()
    private val authority = mutableListOf<Entry>()
    private val additional = mutableListOf<Entry>()

    fun question(name: String, type: Int, questionClass: Int = MdnsMessages.CLASS_IN, unicast: Boolean = false) =
        apply {
            questions += Entry(bytes { name(name); u16(type); u16(questionClass or if (unicast) 0x8000 else 0) })
        }

    fun answer(name: String, type: Int, data: ByteArray, ttl: Long = 120, recordClass: Int = MdnsMessages.CLASS_IN) =
        apply { answers += Entry(record(name, type, data, ttl, recordClass)) }

    fun authority(name: String, type: Int, data: ByteArray, ttl: Long = 120) =
        apply { authority += Entry(record(name, type, data, ttl, MdnsMessages.CLASS_IN)) }

    fun additional(name: String, type: Int, data: ByteArray, ttl: Long = 120) =
        apply { additional += Entry(record(name, type, data, ttl, MdnsMessages.CLASS_IN)) }

    fun build(): ByteArray = bytes {
        u16(id)
        u16(flags)
        u16(questions.size)
        u16(answers.size)
        u16(authority.size)
        u16(additional.size)
        (questions + answers + authority + additional).forEach { write(it.bytes) }
    }

    private fun record(name: String, type: Int, data: ByteArray, ttl: Long, recordClass: Int) = bytes {
        name(name)
        u16(type)
        u16(recordClass)
        u16((ttl shr 16).toInt())
        u16(ttl.toInt())
        u16(data.size)
        write(data)
    }

    companion object {
        const val RESPONSE_FLAGS = 0x8400
    }
}

internal class Bytes : ByteArrayOutputStream() {
    fun u8(value: Int) = write(value and 0xFF)

    fun u16(value: Int) {
        u8(value shr 8)
        u8(value)
    }

    fun name(dotted: String) {
        dotted.split('.').filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.ISO_8859_1)
            u8(bytes.size)
            write(bytes)
        }
        u8(0)
    }
}

internal fun bytes(block: Bytes.() -> Unit): ByteArray = Bytes().apply(block).toByteArray()

internal fun ipv4(text: String): Inet4Address = InetAddress.getByName(text) as Inet4Address

/** A transport that hands out queued datagrams and records what was sent; time moves only through [clock]. */
internal class FakeMdnsTransport(private val clock: FakeMillis) : MdnsTransport {
    /** Datagrams to hand out, each at the time it arrives. */
    private val incoming = ArrayDeque<Pair<Long, MdnsDatagram>>()
    val multicast = mutableListOf<ByteArray>()
    val unicast = mutableListOf<Pair<ByteArray, InetSocketAddress>>()
    var closed = false
        private set
    var failSends = false

    /** Called after each receive, with the time; lets a test stop the loop or queue more. */
    var onReceive: (Long) -> Unit = {}

    fun arrive(at: Long, data: ByteArray, from: InetSocketAddress) {
        incoming += at to MdnsDatagram(data, data.size, from)
    }

    override fun receive(timeoutMillis: Int): MdnsDatagram? {
        check(timeoutMillis >= 1) { "Timeout must be at least 1 ms, was $timeoutMillis" }
        if (closed) throw java.net.SocketException("Socket closed")
        val next = incoming.firstOrNull()
        val deadline = clock.now + timeoutMillis
        val result = if (next != null && next.first <= deadline) {
            incoming.removeFirst()
            clock.now = maxOf(clock.now, next.first)
            next.second
        } else {
            clock.now = deadline
            null
        }
        onReceive(clock.now)
        if (closed) throw java.net.SocketException("Socket closed")
        return result
    }

    override fun sendMulticast(message: ByteArray) {
        if (failSends) throw java.io.IOException("Network is unreachable")
        multicast += message
    }

    override fun sendUnicast(message: ByteArray, target: InetSocketAddress) {
        if (failSends) throw java.io.IOException("Network is unreachable")
        unicast += message to target
    }

    override fun close() {
        closed = true
    }
}

internal class FakeMillis(var now: Long = 1_000)
