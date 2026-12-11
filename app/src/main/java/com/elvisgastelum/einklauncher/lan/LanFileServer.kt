package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.os.Environment
import com.elvisgastelum.einklauncher.lan.http.HttpParser
import com.elvisgastelum.einklauncher.lan.http.HttpWriter
import com.elvisgastelum.einklauncher.lan.http.ParseResult
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the phone's sharing screen shows. */
sealed interface LanServerState {
    /** Not listening. [failure] says why the last start did not work, or is null after a normal stop. */
    data class Stopped(val failure: LanFailure? = null) : LanServerState

    /**
     * Listening on [host]:[port]. [address] is what to type in the browser, with the port unless it is
     * 80 (for example `http://192.168.1.5:8080`). [pin] is the current PIN; it changes after 5 wrong tries.
     */
    data class Running(val address: String, val host: String, val port: Int, val pin: String) : LanServerState
}

enum class LanFailure {
    /** The phone is not on Wi-Fi, so there is no local network to share on. */
    NoWifi,

    /** None of the ports could be opened (Android keeps apps off port 80; 8080 may be taken). */
    PortUnavailable,

    /** The listening socket failed while sharing. */
    ServerError,
}

/**
 * How long a browser may take. [requestMillis] bounds reading a whole request, head and body;
 * [writeIdleMillis] bounds a response write that makes no progress, such as a download nobody reads.
 * A watchdog checks every [checkEveryMillis] and closes connections past their limit. Tests shorten them.
 */
data class LanTimeouts(
    val requestMillis: Long = 30_000,
    val writeIdleMillis: Long = 30_000,
    val checkEveryMillis: Long = 1_000,
) {
    init {
        require(requestMillis > 0 && writeIdleMillis > 0 && checkEveryMillis > 0) { "Timeouts must be positive: $this" }
    }
}

/**
 * The LAN file server: while it runs, a browser on the same Wi-Fi signs in with a PIN and browses and
 * downloads the phone's shared storage.
 *
 * It listens only on the phone's Wi-Fi address and refuses to start without one. It tries [ports] in
 * order (port 80, then 8080 by default) and reports the one it got. Each start makes a new PIN and
 * forgets every session; [stop] closes the listening socket and every open connection. Each connection
 * carries one request, at most [MAX_CONNECTIONS] are served at once, and a connection that stalls past
 * [timeouts] is closed.
 *
 * [start] binds a socket, so call it off the main thread. [state] can be collected from anywhere.
 */
class LanFileServer(
    private val storageRoot: File,
    private val addressProvider: LanAddressProvider,
    private val ports: List<Int> = DEFAULT_PORTS,
    private val pageTitle: String = DEFAULT_PAGE_TITLE,
    private val random: SecureRandom = SecureRandom(),
    private val clock: Clock = Clock.systemDefaultZone(),
    private val nanoTime: () -> Long = System::nanoTime,
    private val sleep: (nanos: Long) -> Unit = { Thread.sleep(it / 1_000_000, (it % 1_000_000).toInt()) },
    private val timeouts: LanTimeouts = LanTimeouts(),
) {
    private val mutableState = MutableStateFlow<LanServerState>(LanServerState.Stopped())
    val state: StateFlow<LanServerState> = mutableState.asStateFlow()

    /** The running session, or null. Guarded by `this`. */
    private var session: Session? = null

    /** Where the server listens while running; for tests. */
    internal val boundAddress: InetSocketAddress?
        get() = synchronized(this) { session?.serverSocket?.localSocketAddress as? InetSocketAddress }

    /** How many connections are open right now; for tests. */
    internal val openConnections: Int
        get() = synchronized(this) { session?.connections?.size ?: 0 }

    /** Starts sharing and returns the new state. Starting while running changes nothing. */
    @Synchronized
    fun start(): LanServerState {
        if (session != null) return mutableState.value
        val address = addressProvider.wifiAddress() ?: return stopped(LanFailure.NoWifi)
        val serverSocket = bindFirstOpenPort(address) ?: return stopped(LanFailure.PortUnavailable)
        val started = Session(serverSocket)
        session = started
        val host = address.hostAddress.orEmpty()
        mutableState.value = LanServerState.Running(lanAddress(host, serverSocket.localPort), host, serverSocket.localPort, started.auth.pin)
        started.acceptInBackground()
        return mutableState.value
    }

    /** Stops sharing: closes the socket and every connection and signs every browser out. */
    @Synchronized
    fun stop() {
        session?.close()
        session = null
        mutableState.value = LanServerState.Stopped()
    }

    private fun stopped(failure: LanFailure): LanServerState =
        LanServerState.Stopped(failure).also { mutableState.value = it }

    private fun bindFirstOpenPort(address: InetAddress): ServerSocket? {
        for (port in ports) {
            val socket = ServerSocket()
            try {
                // Lets a quick restart reuse the port while old connections linger in TIME_WAIT.
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(address, port), BACKLOG)
                return socket
            } catch (e: IOException) {
                closeQuietly(socket)
            } catch (e: SecurityException) {
                closeQuietly(socket)
            }
        }
        return null
    }

    /** One open browser connection and the time the watchdog closes it, unless it moves on. */
    private class Connection(val socket: Socket, @Volatile var deadlineNanos: Long) {
        fun isPastDeadline(now: Long = System.nanoTime()): Boolean = now - deadlineNanos > 0
    }

    /** One run of the server, from start to stop. */
    private inner class Session(val serverSocket: ServerSocket) {
        @Volatile
        private var active = true
        val connections: MutableSet<Connection> = ConcurrentHashMap.newKeySet()
        val auth = LanAuth(random, nanoTime, sleep, onPinRenewed = ::pinRenewed)
        private val router = LanRouter(
            SharedStorage(storageRoot),
            auth,
            LanPages(pageTitle, clock),
        ) { host -> isLanHost(host, serverSocket.inetAddress.hostAddress.orEmpty()) }
        private val workers = ThreadPoolExecutor(
            0,
            MAX_CONNECTIONS,
            IDLE_WORKER_SECONDS,
            TimeUnit.SECONDS,
            SynchronousQueue(),
        ) { task -> Thread(task, "lan-connection").apply { isDaemon = true } }
        private val watchdog = Executors.newSingleThreadScheduledExecutor { task ->
            Thread(task, "lan-watchdog").apply { isDaemon = true }
        }

        fun acceptInBackground() {
            watchdog.scheduleWithFixedDelay(
                ::dropStalled,
                timeouts.checkEveryMillis,
                timeouts.checkEveryMillis,
                TimeUnit.MILLISECONDS,
            )
            acceptThread = Thread(::acceptLoop, "lan-accept").apply { isDaemon = true }.also { it.start() }
        }

        @Volatile
        private var acceptThread: Thread? = null

        private fun acceptLoop() {
            while (active) {
                val socket = try {
                    serverSocket.accept()
                } catch (e: Exception) {
                    break
                }
                val connection = Connection(socket, System.nanoTime() + millisToNanos(timeouts.requestMillis))
                connections += connection
                // Checked after adding, so close() either sees this connection or this loop sees it closing.
                if (!active) {
                    drop(connection)
                    break
                }
                try {
                    workers.execute { serve(connection) }
                } catch (e: RejectedExecutionException) {
                    drop(connection)
                }
            }
            if (active) failed(this)
        }

        private fun serve(connection: Connection) {
            try {
                val socket = connection.socket
                socket.soTimeout = READ_TIMEOUT_MILLIS
                socket.tcpNoDelay = true
                val input = BufferedInputStream(socket.getInputStream())
                val progress = ProgressOutputStream(socket.getOutputStream()) { extendForWriting(connection) }
                val output = BufferedOutputStream(progress, OUTPUT_BUFFER_BYTES)
                val response = when (val parsed = HttpParser.parse(input) { connection.isPastDeadline() }) {
                    ParseResult.Closed -> return
                    is ParseResult.Rejected -> router.rejected(parsed.status)
                    is ParseResult.Parsed -> try {
                        router.handle(parsed.request)
                    } catch (e: RuntimeException) {
                        router.rejected(500)
                    }
                }
                extendForWriting(connection)
                HttpWriter.write(response, output)
            } catch (e: IOException) {
                // The browser went away, or stop() or the watchdog closed the socket.
            } catch (e: InterruptedException) {
                // stop() interrupted a PIN check waiting for its turn.
                Thread.currentThread().interrupt()
            } catch (e: Exception) {
                // A bug must cost one connection, never the launcher's process.
            } finally {
                drop(connection)
            }
        }

        private fun extendForWriting(connection: Connection) {
            connection.deadlineNanos = System.nanoTime() + millisToNanos(timeouts.writeIdleMillis)
        }

        private fun dropStalled() {
            val now = System.nanoTime()
            connections.filter { it.isPastDeadline(now) }.forEach(::drop)
        }

        private fun drop(connection: Connection) {
            connections -= connection
            closeQuietly(connection.socket)
        }

        private fun pinRenewed(pin: String) {
            mutableState.update { current ->
                if (active && current is LanServerState.Running) current.copy(pin = pin) else current
            }
        }

        fun close() {
            active = false
            auth.endAllSessions()
            closeQuietly(serverSocket)
            connections.toList().forEach(::drop)
            workers.shutdownNow()
            watchdog.shutdownNow()
            // On Linux a listening socket stays open until the thread blocked in accept() wakes up, so wait
            // for it: otherwise the port still answers after stop(), and an immediate start() finds it busy.
            acceptThread?.takeIf { it !== Thread.currentThread() }?.join(ACCEPT_EXIT_TIMEOUT_MILLIS)
        }
    }

    /** The accept loop ended without stop(): report it and clean up. */
    private fun failed(failedSession: Session) {
        synchronized(this) {
            if (session !== failedSession) return
            failedSession.close()
            session = null
            mutableState.value = LanServerState.Stopped(LanFailure.ServerError)
        }
    }

    companion object {
        /** Port 80 first so the address needs no port; Android normally refuses it, so 8080 next. */
        val DEFAULT_PORTS = listOf(80, 8080)
        const val DEFAULT_PAGE_TITLE = "HiBreak storage"
        const val MAX_CONNECTIONS = 16
        private const val BACKLOG = 32
        private const val ACCEPT_EXIT_TIMEOUT_MILLIS = 2_000L
        private const val READ_TIMEOUT_MILLIS = 15_000
        private const val IDLE_WORKER_SECONDS = 30L
        private const val OUTPUT_BUFFER_BYTES = 64 * 1024

        /** The server for this phone: all of shared storage, on the Wi-Fi address. */
        fun forDevice(context: Context): LanFileServer {
            // The root of shared storage; reading it needs All files access, which MVP-79 asks for.
            @Suppress("DEPRECATION")
            val root = Environment.getExternalStorageDirectory()
            return LanFileServer(root, AndroidWifiAddressProvider(context.applicationContext))
        }
    }
}

private fun millisToNanos(millis: Long): Long = TimeUnit.MILLISECONDS.toNanos(millis)

/**
 * Reports progress after every small slice written, so a slow download that keeps moving is never cut
 * off: even at 300 bytes a second, an 8 KB slice finishes well inside the idle limit.
 */
private class ProgressOutputStream(out: OutputStream, private val onProgress: () -> Unit) : FilterOutputStream(out) {
    override fun write(b: Int) {
        out.write(b)
        onProgress()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        var written = 0
        while (written < len) {
            val slice = minOf(PROGRESS_SLICE_BYTES, len - written)
            out.write(b, off + written, slice)
            written += slice
            onProgress()
        }
    }

    private companion object {
        const val PROGRESS_SLICE_BYTES = 8 * 1024
    }
}

/** `http://<host>`, with `:<port>` unless the port is 80. */
internal fun lanAddress(host: String, port: Int): String = if (port == 80) "http://$host" else "http://$host:$port"

/**
 * True when a Host header names this phone: its IP address, or a `.local` name (the page is announced as
 * `<name>.local` in MVP-80). Anything else is a page that pointed its own name at the phone.
 */
internal fun isLanHost(hostHeader: String, boundHost: String): Boolean {
    val colon = hostHeader.lastIndexOf(':')
    val name = if (colon >= 0) {
        val port = hostHeader.substring(colon + 1)
        if (port.isEmpty() || port.length > 5 || port.any { it !in '0'..'9' }) return false
        hostHeader.substring(0, colon)
    } else {
        hostHeader
    }
    if (name.isNotEmpty() && name.equals(boundHost, ignoreCase = true)) return true
    if (name.length > MAX_HOST_NAME_LENGTH || !name.endsWith(LOCAL_SUFFIX, ignoreCase = true)) return false
    // Checked label by label: a regex with a repeated group overflows the stack on a long Host header.
    val labels = name.dropLast(LOCAL_SUFFIX.length).split('.')
    return labels.all(::isDnsLabel)
}

private const val LOCAL_SUFFIX = ".local"

/** The longest DNS name; a longer Host header is never this phone. */
private const val MAX_HOST_NAME_LENGTH = 253

private fun isDnsLabel(label: String): Boolean =
    label.length in 1..63 &&
        label.first() != '-' &&
        label.last() != '-' &&
        label.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }

private fun closeQuietly(closeable: Closeable) {
    try {
        closeable.close()
    } catch (e: IOException) {
        // Already closed or broken; nothing left to do.
    }
}
