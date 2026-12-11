package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.net.wifi.WifiManager
import android.os.SystemClock
import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** How announcing the page's `<name>.local` went when sharing started, or later while it runs. */
enum class LanNameStatus {
    /** The phone answers for the name on the Wi-Fi it shares on. */
    Announced,

    /** Another device on the Wi-Fi answers for the name, so only the IP address works. */
    InUse,

    /** The name could not be announced, or no longer can be, on this Wi-Fi, so only the IP address works. */
    Unavailable,
}

/**
 * One start's announcement: its [status], and [close], which stops it. Closing twice stops it once.
 *
 * An [LanNameStatus.Announced] name can be lost while sharing runs: another device takes it
 * ([LanNameStatus.InUse]) or the Wi-Fi socket fails ([LanNameStatus.Unavailable]). The announcer has then already
 * stopped answering and released what it held, and tells [whenLost]'s listener once, unless [close] came first.
 */
class LanAnnouncement(val status: LanNameStatus, private val stop: () -> Unit = {}) : Closeable {
    private val closed = AtomicBoolean(false)

    /** The status the name was lost with, or null; guarded by `this`, as is [listener]. */
    private var lostWith: LanNameStatus? = null
    private var listener: ((LanNameStatus) -> Unit)? = null

    /**
     * Calls [onLost] once, on the announcer's thread, if the name is lost before [close]; at once, on this thread,
     * if it was lost already. Only the last listener set is called.
     */
    internal fun whenLost(onLost: (LanNameStatus) -> Unit) {
        val already = synchronized(this) {
            listener = onLost
            lostWith
        }
        already?.let(onLost)
    }

    /** Reports that the name was lost with [status]; only the first report before [close] counts. */
    internal fun lost(status: LanNameStatus) {
        if (closed.get()) return
        val onLost = synchronized(this) {
            if (lostWith != null) return
            lostWith = status
            listener
        }
        onLost?.invoke(status)
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) stop()
    }
}

/** Makes `<name>.local` lead to the phone while sharing runs. */
fun interface LanNameAnnouncer {
    /**
     * Starts answering for [name]`.local` (a valid, lowercase LanName) with [binding]'s address, on that Wi-Fi only.
     * It may take about a second, because it first checks that no other device uses the name, so call it off the
     * main thread. An [LanNameStatus.Announced] result keeps answering until [LanAnnouncement.close], or until the
     * name is lost ([LanAnnouncement.whenLost]); any other result holds nothing. Never throws.
     */
    fun announce(name: String, binding: WifiBinding): LanAnnouncement

    companion object {
        /** Announces nothing, so only the IP address works. */
        val None = LanNameAnnouncer { _, _ -> LanAnnouncement(LanNameStatus.Unavailable) }
    }
}

/** The Wi-Fi multicast lock, as [MdnsNameAnnouncer] uses it. */
internal interface MulticastHold {
    fun acquire()

    /** Releases the lock if it is held; never throws. */
    fun release()
}

/** The Multicast DNS socket of one Wi-Fi network, and which senders are on that network. */
internal interface WifiMdnsTransport : MdnsTransport {
    fun isOnLink(address: InetAddress): Boolean
}

/**
 * Announces the name with the phone's own Multicast DNS responder ([MdnsResponder]) on the Wi-Fi interface.
 * Android's NsdManager cannot do this: it publishes services under the phone's own host name, and choosing another
 * host name is not public API.
 *
 * While announcing it holds a [WifiManager.MulticastLock] (the CHANGE_WIFI_MULTICAST_STATE permission, granted at
 * install): without it the Wi-Fi drops the questions computers send to the Multicast DNS group. The lock costs some
 * battery, and only while sharing runs, when the screen is kept on anyway. Every failure (no lock, port 5353 taken,
 * no such interface, a probe that cannot be sent) releases the lock and the socket and leaves only the IP address.
 * So does losing the name while serving (another device takes it, or the socket fails), which is then reported to
 * [LanAnnouncement.whenLost].
 *
 * [newLock] makes the lock (null when the phone has no Wi-Fi service) and [openTransport] the socket; tests replace
 * both.
 */
class MdnsNameAnnouncer internal constructor(
    private val newLock: () -> MulticastHold?,
    private val openTransport: (WifiBinding) -> WifiMdnsTransport,
    private val nowMillis: () -> Long,
) : LanNameAnnouncer {
    constructor(context: Context) : this(
        wifiMulticastLock(context.applicationContext.getSystemService(WifiManager::class.java)),
        MulticastTransport::open,
        SystemClock::elapsedRealtime,
    )

    override fun announce(name: String, binding: WifiBinding): LanAnnouncement {
        val host = try {
            MdnsHost(name, binding.address)
        } catch (e: IllegalArgumentException) {
            return LanAnnouncement(LanNameStatus.Unavailable)
        }
        var lock: MulticastHold? = null
        var transport: WifiMdnsTransport? = null
        try {
            val heldLock = newLock() ?: return LanAnnouncement(LanNameStatus.Unavailable)
            lock = heldLock
            heldLock.acquire()
            val opened = openTransport(binding)
            transport = opened
            val responder = MdnsResponder(host, opened::isOnLink, opened, nowMillis)
            val probed = responder.probe()
            if (probed != ProbeResult.Free) {
                responder.close()
                heldLock.release()
                val status = if (probed == ProbeResult.Taken) LanNameStatus.InUse else LanNameStatus.Unavailable
                return LanAnnouncement(status)
            }
            lateinit var announcement: LanAnnouncement
            val thread = Thread({ serveQuietly(responder, heldLock) { announcement.lost(it) } }, THREAD_NAME)
            thread.isDaemon = true
            announcement = LanAnnouncement(LanNameStatus.Announced) {
                try {
                    responder.close()
                    if (thread !== Thread.currentThread()) thread.join(STOP_TIMEOUT_MILLIS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                } finally {
                    heldLock.release()
                }
            }
            thread.start()
            return announcement
        } catch (e: Exception) {
            // IOException (port 5353 taken, no interface), SecurityException (no permission) or anything else.
            closeQuietly(transport)
            lock?.release()
            return LanAnnouncement(LanNameStatus.Unavailable)
        }
    }

    /**
     * Serves until the responder is closed or the name is lost. However serving ends, the socket is closed and the
     * lock released here; a lost name is then reported to [onLost].
     */
    private fun serveQuietly(responder: MdnsResponder, lock: MulticastHold, onLost: (LanNameStatus) -> Unit) {
        val end = try {
            responder.serve()
        } catch (e: Exception) {
            // A bug must cost the name, never the launcher's process. Sharing by IP address goes on.
            ServeEnd.Failed
        } finally {
            responder.close()
            lock.release()
        }
        try {
            when (end) {
                ServeEnd.Closed -> Unit
                ServeEnd.Taken -> onLost(LanNameStatus.InUse)
                ServeEnd.Failed -> onLost(LanNameStatus.Unavailable)
            }
        } catch (e: Exception) {
            // The same: a listener that fails must not take the process down from this thread.
        }
    }

    private fun closeQuietly(transport: WifiMdnsTransport?) {
        try {
            transport?.close()
        } catch (e: Exception) {
            // Already closed; nothing is held.
        }
    }

    private companion object {
        const val LOCK_TAG = "einklauncher:lan-name"
        const val THREAD_NAME = "lan-mdns"
        const val STOP_TIMEOUT_MILLIS = 2_000L

        fun wifiMulticastLock(wifi: WifiManager?): () -> MulticastHold? = {
            wifi?.createMulticastLock(LOCK_TAG)?.let { lock ->
                lock.setReferenceCounted(false)
                object : MulticastHold {
                    override fun acquire() = lock.acquire()

                    override fun release() {
                        try {
                            if (lock.isHeld) lock.release()
                        } catch (e: RuntimeException) {
                            // Released already; nothing is held.
                        }
                    }
                }
            }
        }
    }
}

/**
 * The Multicast DNS socket on the Wi-Fi interface: port 5353 shared with Android's own responder (reuse address),
 * joined to 224.0.0.251 on that interface only, sending only through it with the hop limit of 255 that RFC 6762
 * asks for, and not hearing its own messages. Only computers on the Wi-Fi subnet count ([isOnLink]).
 */
internal class MulticastTransport private constructor(
    private val socket: MulticastSocket,
    private val phone: Inet4Address,
    private val prefixLength: Int,
) : WifiMdnsTransport {
    private val buffer = ByteArray(MdnsMessages.MAX_MESSAGE_BYTES)
    private val group = InetSocketAddress(MdnsMessages.GROUP, MdnsMessages.PORT)

    override fun isOnLink(address: InetAddress): Boolean = isOnWifiSubnet(address, phone, prefixLength)

    override fun receive(timeoutMillis: Int): MdnsDatagram? {
        socket.soTimeout = timeoutMillis.coerceAtLeast(1)
        val packet = DatagramPacket(buffer, buffer.size)
        return try {
            socket.receive(packet)
            val source = packet.socketAddress as? InetSocketAddress ?: return null
            MdnsDatagram(packet.data.copyOf(packet.length), packet.length, source)
        } catch (e: SocketTimeoutException) {
            null
        }
    }

    override fun sendMulticast(message: ByteArray) = socket.send(DatagramPacket(message, message.size, group))

    override fun sendUnicast(message: ByteArray, target: InetSocketAddress) =
        socket.send(DatagramPacket(message, message.size, target))

    override fun close() = socket.close()

    companion object {
        private const val HOP_LIMIT = 255

        /** Opens the socket for [binding]'s interface, or throws [IOException] and holds nothing. */
        fun open(binding: WifiBinding): MulticastTransport {
            val phone = binding.address
            val wifiInterface = NetworkInterface.getByInetAddress(phone)
                ?: throw IOException("No network interface has the Wi-Fi address")
            val prefixLength = binding.prefixLength
                ?: wifiInterface.interfaceAddresses.firstOrNull { it.address == phone }?.networkPrefixLength?.toInt()
            if (prefixLength == null || prefixLength !in MIN_WIFI_PREFIX_LENGTH..32) {
                throw IOException("Unknown Wi-Fi subnet")
            }
            val socket = MulticastSocket(null as SocketAddress?)
            try {
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(MdnsMessages.PORT))
                socket.timeToLive = HOP_LIMIT
                socket.networkInterface = wifiInterface
                @Suppress("DEPRECATION") // setOption(IP_MULTICAST_LOOP) needs API 33; true turns loopback off.
                socket.loopbackMode = true
                socket.joinGroup(InetSocketAddress(MdnsMessages.GROUP, MdnsMessages.PORT), wifiInterface)
                bindToWifi(socket, binding)
                return MulticastTransport(socket, phone, prefixLength)
            } catch (e: IOException) {
                socket.close()
                throw e
            } catch (e: RuntimeException) {
                socket.close()
                throw e
            }
        }

        /**
         * Sends answers meant for one computer through the Wi-Fi even when mobile data is the default network.
         * Multicast already leaves through the Wi-Fi interface, so a failure here only costs those few answers.
         */
        private fun bindToWifi(socket: MulticastSocket, binding: WifiBinding) {
            try {
                binding.androidNetwork?.bindSocket(socket)
            } catch (e: IOException) {
                // The network is going away; sharing stops with it.
            } catch (e: RuntimeException) {
                // Not supported on this phone; answers to one computer follow the default route.
            }
        }
    }
}

/** The smallest subnet prefix taken as a home or office Wi-Fi; anything shorter is not trusted. */
internal const val MIN_WIFI_PREFIX_LENGTH = 8

/**
 * True when [address] is another IPv4 address on the [prefixLength]-bit subnet of the [phone]'s Wi-Fi address: the
 * only senders the phone answers. Never the phone itself, never IPv6, never a prefix shorter than
 * [MIN_WIFI_PREFIX_LENGTH] or longer than 32.
 */
internal fun isOnWifiSubnet(address: InetAddress, phone: Inet4Address, prefixLength: Int): Boolean {
    if (address !is Inet4Address || address == phone || prefixLength !in MIN_WIFI_PREFIX_LENGTH..32) return false
    val mask = -1 shl (32 - prefixLength)
    return (address.toInt() and mask) == (phone.toInt() and mask)
}

private fun Inet4Address.toInt(): Int = address.fold(0) { value, byte -> (value shl 8) or (byte.toInt() and 0xFF) }
