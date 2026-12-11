package com.elvisgastelum.einklauncher.lan

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress

/** One datagram received on the Multicast DNS port. */
internal class MdnsDatagram(val data: ByteArray, val length: Int, val source: InetSocketAddress)

/** The socket a [MdnsResponder] talks through: the Wi-Fi's Multicast DNS group, port 5353. */
internal interface MdnsTransport : Closeable {
    /** Waits up to [timeoutMillis] (at least 1) for one datagram; null when none came in time. Throws once closed. */
    fun receive(timeoutMillis: Int): MdnsDatagram?

    /** Sends [message] to the Multicast DNS group on the Wi-Fi. */
    fun sendMulticast(message: ByteArray)

    /** Sends [message] to [target] alone. */
    fun sendUnicast(message: ByteArray, target: InetSocketAddress)
}

/**
 * Answers Multicast DNS (RFC 6762) for one [host] while LAN sharing runs, so a computer on the same Wi-Fi opens
 * `http://<name>.local`. It owns nothing but [transport], which [close] closes.
 *
 * [isOnLink] says whether a datagram's source is a computer on the phone's own Wi-Fi subnet (never the phone's own
 * address): anything else is ignored, so the phone answers only on the network it shares on. [nowMillis] is a
 * monotonic clock.
 *
 * - [probe] first checks that nobody else on the Wi-Fi answers for the name (RFC 6762 section 8.1).
 * - [serve] then announces the name twice, one second apart (section 8.3), and answers questions for its address
 *   (A), for any record (ANY) and for an IPv6 address (AAAA, with the NSEC record that says there is none).
 * - [close] says goodbye (TTL 0) so computers forget the name at once, if it was announced, and nothing is sent
 *   after it.
 *
 * Every multicast answer is at least a second after the last (section 6), so a flood of questions costs one
 * answer a second; answers sent to one computer alone (a legacy resolver, or a question that asked for a unicast
 * answer within that second) are capped at [MAX_UNICAST_PER_SECOND]. A name claimed by another device after
 * [probe] passed is not watched for: the phone keeps answering until sharing stops.
 */
internal class MdnsResponder(
    private val host: MdnsHost,
    private val isOnLink: (InetAddress) -> Boolean,
    private val transport: MdnsTransport,
    private val nowMillis: () -> Long,
) : Closeable {
    private val sendLock = Any()

    /** False once [close] began; guarded by [sendLock] for sending. */
    @Volatile
    private var open = true

    /** True once the name was announced, so [close] says goodbye only for a name the phone claimed. */
    @Volatile
    private var announced = false

    private var lastMulticastMillis: Long? = null
    private var unicastWindowStart = 0L
    private var unicastInWindow = 0

    /**
     * Sends [PROBES] probes [PROBE_INTERVAL_MILLIS] apart and listens [PROBE_INTERVAL_MILLIS] after the last.
     * True when no other device on the Wi-Fi answered for the name or probed for it with another address.
     */
    fun probe(): Boolean {
        val probe = MdnsMessages.probe(host)
        repeat(PROBES) {
            if (!send { transport.sendMulticast(probe) }) return false
            val until = nowMillis() + PROBE_INTERVAL_MILLIS
            while (open) {
                val left = until - nowMillis()
                if (left <= 0) break
                val datagram = transport.receive(left.toInt().coerceAtLeast(1)) ?: continue
                if (claimsName(datagram)) return false
            }
        }
        return open
    }

    /** Announces the name, then answers questions until [close]. Returns when closed or the socket fails. */
    fun serve() {
        var announcementsLeft = ANNOUNCEMENTS
        var nextAnnouncement = nowMillis()
        while (open) {
            val now = nowMillis()
            if (announcementsLeft > 0 && now >= nextAnnouncement) {
                if (!send { transport.sendMulticast(MdnsMessages.response(host)).also { announced = true } }) return
                lastMulticastMillis = now
                announcementsLeft--
                nextAnnouncement = now + ANNOUNCE_INTERVAL_MILLIS
            }
            val wait = if (announcementsLeft > 0) nextAnnouncement - nowMillis() else RECEIVE_WAIT_MILLIS
            val datagram = try {
                transport.receive(wait.coerceIn(1, RECEIVE_WAIT_MILLIS).toInt())
            } catch (e: IOException) {
                // Closed by close(), or the Wi-Fi went: either way there is nothing left to answer on.
                return
            }
            datagram?.let(::answer)
        }
    }

    /**
     * Says goodbye once if the name was announced, then closes the transport, which ends [probe] and [serve]. Safe
     * from any thread, more than once.
     */
    override fun close() {
        synchronized(sendLock) {
            if (!open) return
            try {
                if (announced) transport.sendMulticast(MdnsMessages.goodbye(host))
            } catch (e: Exception) {
                // The Wi-Fi is already gone; computers forget the name when its TTL runs out.
            } finally {
                open = false
            }
        }
        try {
            transport.close()
        } catch (e: Exception) {
            // Already closed; nothing left to release.
        }
    }

    private fun answer(datagram: MdnsDatagram) {
        if (!isOnLink(datagram.source.address)) return
        val message = MdnsMessages.parse(datagram.data, datagram.length) ?: return
        if (message.isResponse) return
        val asked = message.questions.filter { question ->
            host.owns(question.labels) &&
                (question.questionClass == MdnsMessages.CLASS_IN || question.questionClass == MdnsMessages.CLASS_ANY) &&
                question.type in ANSWERED_TYPES
        }
        if (asked.isEmpty()) return
        var answerA = asked.any { it.type == MdnsMessages.TYPE_A || it.type == MdnsMessages.TYPE_ANY }
        var answerNsec = asked.any { it.type == MdnsMessages.TYPE_AAAA }
        // Known-answer suppression (RFC 6762 section 7.1): the asker already holds the record for long enough.
        if (message.answers.any { knows(it, MdnsMessages.TYPE_A) }) answerA = false
        if (message.answers.any { knows(it, MdnsMessages.TYPE_NSEC) }) answerNsec = false
        if (!answerA && !answerNsec) return

        val now = nowMillis()
        if (datagram.source.port != MdnsMessages.PORT) {
            unicast(datagram.source, now) { MdnsMessages.legacyResponse(host, message.id, asked, answerA, answerNsec) }
            return
        }
        val last = lastMulticastMillis
        if (last == null || now - last >= MIN_MULTICAST_INTERVAL_MILLIS) {
            if (send { transport.sendMulticast(MdnsMessages.response(host, answerA, answerNsec)) }) {
                lastMulticastMillis = now
            }
        } else if (asked.any { it.unicastResponse }) {
            unicast(datagram.source, now) { MdnsMessages.response(host, answerA, answerNsec) }
        }
        // Otherwise the answer went to everyone less than a second ago, the asker included.
    }

    private fun unicast(target: InetSocketAddress, now: Long, message: () -> ByteArray) {
        if (now - unicastWindowStart >= UNICAST_WINDOW_MILLIS) {
            unicastWindowStart = now
            unicastInWindow = 0
        }
        if (unicastInWindow >= MAX_UNICAST_PER_SECOND) return
        unicastInWindow++
        send { transport.sendUnicast(message(), target) }
    }

    /** True when [record] is this host's own [type] record, held for at least half its TTL. */
    private fun knows(record: MdnsRecord, type: Int): Boolean =
        record.type == type &&
            record.recordClass == MdnsMessages.CLASS_IN &&
            host.owns(record.labels) &&
            record.ttl >= MdnsMessages.TTL_SECONDS / 2 &&
            (type != MdnsMessages.TYPE_A || record.data.contentEquals(host.address.address))

    /** True when another device on the Wi-Fi answers for the name, or probes for it, with anything but our address. */
    private fun claimsName(datagram: MdnsDatagram): Boolean {
        if (!isOnLink(datagram.source.address)) return false
        val message = MdnsMessages.parse(datagram.data, datagram.length) ?: return false
        val claimed = if (message.isResponse) message.records else message.authority
        return claimed.any { record ->
            host.owns(record.labels) &&
                !(record.type == MdnsMessages.TYPE_A && record.data.contentEquals(host.address.address))
        }
    }

    /** Sends unless [close] began; false when closed or the send failed. Never sends after the goodbye. */
    private inline fun send(block: () -> Unit): Boolean = synchronized(sendLock) {
        if (!open) return false
        try {
            block()
            true
        } catch (e: Exception) {
            // IOException when the Wi-Fi goes; Android may also refuse a send with an unchecked exception.
            false
        }
    }

    companion object {
        const val PROBES = 3
        const val PROBE_INTERVAL_MILLIS = 250L
        const val ANNOUNCEMENTS = 2
        const val ANNOUNCE_INTERVAL_MILLIS = 1_000L
        const val MIN_MULTICAST_INTERVAL_MILLIS = 1_000L
        const val MAX_UNICAST_PER_SECOND = 10
        private const val UNICAST_WINDOW_MILLIS = 1_000L
        private const val RECEIVE_WAIT_MILLIS = 1_000L
        private val ANSWERED_TYPES = setOf(MdnsMessages.TYPE_A, MdnsMessages.TYPE_AAAA, MdnsMessages.TYPE_ANY)
    }
}
