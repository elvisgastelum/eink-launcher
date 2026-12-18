package com.elvisgastelum.einklauncher.lan

import android.content.Context
import android.os.Environment
import android.os.SystemClock
import com.elvisgastelum.einklauncher.data.settings.LanName
import com.elvisgastelum.einklauncher.EinkLauncherApplication
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.lan.http.HttpParser
import com.elvisgastelum.einklauncher.lan.http.HttpWriter
import com.elvisgastelum.einklauncher.lan.http.ParseResult
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the phone's sharing screen shows. */
sealed interface LanServerState {
    /** Not listening. [failure] says why the last start did not work, or is null after a normal stop. */
    data class Stopped(val failure: LanFailure? = null) : LanServerState

    /**
     * Listening on [host]:[port]. [address] is the IP address to type in the browser, with the port unless it is
     * 80 (for example `http://192.168.1.5:8080`). [pin] is the current PIN; it changes after 5 wrong tries.
     * [network] is the Wi-Fi network [host] belongs to ([WifiBinding.network]), or null when it is not known.
     * [localHost] is the `<name>.local` the phone tried to announce when sharing started (null when the name
     * could not be used) and [nameStatus] how that went, or that the name was lost since.
     */
    data class Running(
        val address: String,
        val host: String,
        val port: Int,
        val pin: String,
        val network: String? = null,
        val localHost: String? = null,
        val nameStatus: LanNameStatus = LanNameStatus.Unavailable,
    ) : LanServerState {
        /** `http://<name>.local`, with the port unless it is 80, while the name is announced; otherwise null. */
        val localAddress: String?
            get() = localHost?.takeIf { nameStatus == LanNameStatus.Announced }?.let { lanAddress(it, port) }
    }
}

enum class LanFailure {
    /** The phone is not on Wi-Fi, so there is no local network to share on. */
    NoWifi,

    /** None of the ports could be opened (Android keeps apps off port 80; 8080 may be taken). */
    PortUnavailable,

    /** The listening socket failed while sharing. */
    ServerError,

    /**
     * Sharing stopped at the 15th wrong PIN since it started ([LanAuth.MAX_WRONG_PINS_PER_SESSION]), counted
     * whatever right PINs came in between, so one browser cannot keep the owner out by renewing the PIN every
     * few seconds. Starting again makes a new PIN.
     */
    TooManyWrongPins,
}

/**
 * How long a browser may take. [headMillis] bounds sending the request line and headers, which a browser
 * does at once, so a connection that only trickles bytes is closed quickly. [requestMillis] bounds the
 * body, and the work done for it, while nothing moves: every further 64 KB of body, and every step of a
 * long job such as deleting a big folder, gives it [requestMillis] again, so an upload that keeps moving is
 * never cut off. [writeIdleMillis] bounds a response write that makes no progress, such as a download
 * nobody reads. [lingerMillis] bounds reading and dropping the rest of a body nobody wanted, such as a
 * refused upload, however much it keeps moving. A watchdog checks every [checkEveryMillis] and closes connections past their limit. Tests
 * shorten them.
 */
data class LanTimeouts(
    val requestMillis: Long = 30_000,
    val writeIdleMillis: Long = 30_000,
    val checkEveryMillis: Long = 1_000,
    val headMillis: Long = 10_000,
    val lingerMillis: Long = 120_000,
) {
    init {
        require(requestMillis > 0 && writeIdleMillis > 0 && checkEveryMillis > 0 && headMillis > 0 && lingerMillis > 0) {
            "Timeouts must be positive: $this"
        }
    }
}

/**
 * The LAN file server: while it runs, a browser on the same Wi-Fi signs in with a PIN and manages the
 * phone's shared storage: browse, download, upload, new folder, rename, move and delete.
 *
 * It listens only on the phone's Wi-Fi address and refuses to start without one. It tries [ports] in
 * order (port 80, then 8080 by default) and reports the one it got. Each start makes a new PIN and
 * forgets every session; [stop] closes the listening socket and every open connection. Each connection
 * carries one request, at most [MAX_CONNECTIONS] are served at once and at most
 * [MAX_CONNECTIONS_PER_CLIENT] of them from one address (a browser opens up to 6 per site), so one
 * computer cannot take every slot. A connection that stalls past [timeouts] is closed. After too many
 * wrong PINs sharing stops with [LanFailure.TooManyWrongPins].
 *
 * While it runs, [announcer] makes `<name>.local` lead to it, with the name [name] gives when it starts (the one
 * settings show: stored, or made from the phone's name), and the Host check lets in only that name and the IP
 * address, each with the bound port. A rename takes effect on the next start; stopping, however it happens, stops
 * the announcement. A name lost while sharing runs (another device takes it, or the Wi-Fi socket fails) is refused
 * from then on, and the state shows only the IP address.
 *
 * [start] binds a socket and announces the name, which takes about a second, so call it off the main thread.
 * [state] can be collected from anywhere. Every signed-in request, and every PIN the lockout counts, holds [activity]
 * until its answer has gone out, for the idle stop; by default it is timed by [nanoTime]. [taskCounts] gives the
 * hub its Tasks line, read on a connection thread each time the hub opens.
 *
 * An open page keeps one more connection, its live connection ([LanLive]), under limits of its own ([LiveLimits]) and on
 * no worker thread; it holds [activity] too, so sharing goes idle only once the last page is closed.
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
    private val name: () -> String = { LanName.FALLBACK },
    private val announcer: LanNameAnnouncer = LanNameAnnouncer.None,
    val activity: LanActivity = LanActivity { TimeUnit.NANOSECONDS.toMillis(nanoTime()) },
    private val taskCounts: () -> TaskCounts? = { null },
    /** The tasks the computer's Tasks pages read and change; null serves files only. Visible for tests. */
    internal val tasks: TasksRepository? = null,
    private val liveLimits: LiveLimits = LiveLimits(),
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

    /** How often live pages were compared with what the phone holds now; for tests. */
    internal val liveLooks: Int
        get() = synchronized(this) { session?.live?.looks ?: 0 }

    /**
     * The router every session answers with, over this server's storage, pages, task counts and [tasks]; [isAllowedHost]
     * is the session's Host check. Tests use it to send requests the way a session does, without a Wi-Fi network.
     */
    internal fun newRouter(auth: LanAuth, onFilesChanged: () -> Unit = {}, isAllowedHost: (String) -> Boolean): LanRouter {
        val storage = SharedStorage(storageRoot, random)
        return LanRouter(
            storage,
            auth,
            LanPages(pageTitle, clock),
            random,
            taskCounts,
            tasks,
            LanLivePages(storage, tasks, clock),
            onFilesChanged,
            isAllowedHost,
        )
    }

    /** Starts sharing and returns the new state. Starting while running changes nothing. */
    @Synchronized
    fun start(): LanServerState {
        if (session != null) return mutableState.value
        val binding = addressProvider.wifiBinding() ?: return stopped(LanFailure.NoWifi)
        val address = binding.address
        val serverSocket = bindFirstOpenPort(address) ?: return stopped(LanFailure.PortUnavailable)
        val localName = storedName()
        val announcement = localName?.let { announce(it, binding) } ?: LanAnnouncement(LanNameStatus.Unavailable)
        val localHost = localName?.let { it + LanName.SUFFIX }
        val started = try {
            Session(serverSocket, localHost.takeIf { announcement.status == LanNameStatus.Announced }, announcement)
        } catch (e: RuntimeException) {
            announcement.close()
            closeQuietly(serverSocket)
            throw e
        }
        session = started
        val host = address.hostAddress.orEmpty()
        val port = serverSocket.localPort
        mutableState.value = LanServerState.Running(
            lanAddress(host, port),
            host,
            port,
            started.auth.pin,
            binding.network,
            localHost,
            announcement.status,
        )
        // After Running is set, so a name lost while starting (reported at once) or later shows on it.
        announcement.whenLost(started::nameLost)
        started.acceptInBackground()
        return mutableState.value
    }

    /** The name settings show, lowercase, or null when it cannot be read or is not a valid name. */
    private fun storedName(): String? = try {
        LanName.validOrNull(name())
    } catch (e: RuntimeException) {
        null
    }

    /** Announces [localName] on [binding]'s Wi-Fi; an announcer that throws announces nothing. */
    private fun announce(localName: String, binding: WifiBinding): LanAnnouncement = try {
        announcer.announce(localName, binding)
    } catch (e: RuntimeException) {
        LanAnnouncement(LanNameStatus.Unavailable)
    }

    /** Stops sharing: closes the socket and every connection and signs every browser out. */
    @Synchronized
    fun stop() {
        try {
            session?.close()
        } finally {
            session = null
            mutableState.value = LanServerState.Stopped()
        }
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
        val client: InetAddress? = socket.inetAddress

        /** A page's live connection: kept by [LanLive] under its own limits, so it takes no ordinary connection's place. */
        @Volatile
        var isLive = false

        fun isPastDeadline(now: Long = System.nanoTime()): Boolean = now - deadlineNanos > 0
    }

    /**
     * One run of the server, from start to stop. [localHost] is the announced `<name>.local`, or null while no name
     * is announced; [announcement] is closed with the session.
     */
    private inner class Session(
        val serverSocket: ServerSocket,
        localHost: String?,
        private val announcement: LanAnnouncement,
    ) {
        @Volatile
        private var active = true

        /** The `<name>.local` the Host check lets in: null from the start, or once the name is lost. */
        @Volatile
        private var announcedHost: String? = localHost
        val connections: MutableSet<Connection> = ConcurrentHashMap.newKeySet()
        private val lockoutStop = AtomicBoolean(false)
        val auth = LanAuth(random, nanoTime, sleep, onPinRenewed = ::pinRenewed, onTooManyWrongPins = { live.recheck() })
        val live: LanLive = LanLive(liveLimits) { signal -> listenForChanges(signal) }
        private val router = newRouter(auth, onFilesChanged = live::signal) { host ->
            isLanHost(host, serverSocket.inetAddress.hostAddress.orEmpty(), serverSocket.localPort, announcedHost)
        }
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
                // Only this loop adds connections, so the count cannot grow between the check and the add.
                val fromSameClient = connections.count { it.client == socket.inetAddress && !it.isLive }
                if (fromSameClient >= MAX_CONNECTIONS_PER_CLIENT) {
                    closeQuietly(socket)
                    continue
                }
                val connection = Connection(socket, System.nanoTime() + millisToNanos(timeouts.headMillis))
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
            if (active) failed(this, LanFailure.ServerError)
        }

        private fun serve(connection: Connection) {
            var request: AutoCloseable? = null
            var place: LanLive.Place? = null
            var isHandedOver = false
            try {
                val socket = connection.socket
                socket.soTimeout = READ_TIMEOUT_MILLIS
                socket.tcpNoDelay = true
                val input = BufferedInputStream(socket.getInputStream())
                val progress = ProgressOutputStream(socket.getOutputStream()) { extendForWriting(connection) }
                val output = BufferedOutputStream(progress, OUTPUT_BUFFER_BYTES)
                var body: ProgressInputStream? = null
                var bodyLength = 0L
                val parsed = HttpParser.parse(input) { connection.isPastDeadline() }
                val response = when (parsed) {
                    ParseResult.Closed -> return
                    is ParseResult.Rejected -> router.rejected(parsed.status)
                    is ParseResult.Parsed -> try {
                        // The head is in: the body and the work for it get their own time, renewed as they move.
                        keepAlive(connection)
                        bodyLength = parsed.request.contentLength
                        val progress = ProgressInputStream(parsed.request.body) { keepAlive(connection) }
                        body = progress
                        // A signed-in request or a counted PIN, from when the router knows until its answer has
                        // gone out, keeps sharing from going idle; signed-out probes do not.
                        router.handle(
                            parsed.request.withBody(progress),
                            keepAlive = { keepAlive(connection) },
                            onActive = { if (request == null) request = activity.hold() },
                            onLive = { watch -> live.admit(connection.client, watch).also { place = it } != null },
                        )
                    } catch (e: RuntimeException) {
                        router.rejected(500)
                    }
                }
                extendForWriting(connection)
                HttpWriter.write(response, output)
                val unread = bodyLength - (body?.bytesRead ?: 0L)
                if (unread > 0) linger(connection, input, unread)
                // The page waits without a worker from here; its hold stays open until the connection ends.
                place?.let { isHandedOver = keepLive(connection, it, request) }
            } catch (e: IOException) {
                // The browser went away, or stop() or the watchdog closed the socket.
            } catch (e: InterruptedException) {
                // stop() interrupted a PIN check waiting for its turn.
                Thread.currentThread().interrupt()
            } catch (e: Exception) {
                // A bug must cost one connection, never the launcher's process.
            } finally {
                if (!isHandedOver) {
                    place?.close()
                    request?.close()
                    drop(connection)
                }
                // After the answer that says so went out: stop sharing for good. Not on this worker: close()
                // interrupts every worker, which would cut short its wait for the accept thread to free the port.
                if (auth.isTooManyWrongPins && lockoutStop.compareAndSet(false, true)) {
                    Thread({ failed(this, LanFailure.TooManyWrongPins) }, "lan-stop").apply { isDaemon = true }.start()
                }
            }
        }

        /**
         * The answer went out before the browser finished sending its body, such as an upload refused because
         * the browser was signed out. Closing with [unread] body bytes still coming would reset the connection
         * and the browser would show an error instead of the answer, so stop sending, read and drop the rest of
         * the body, then close. Every 64 KB gives it [LanTimeouts.requestMillis] again, but never past
         * [LanTimeouts.lingerMillis] in all: anyone on the Wi-Fi can send a body nobody reads, PIN or not, and
         * a trickle must not hold a connection for as long as sharing lasts.
         */
        private fun linger(connection: Connection, input: InputStream, unread: Long) {
            connection.socket.shutdownOutput()
            val giveUpAt = System.nanoTime() + millisToNanos(timeouts.lingerMillis)
            val renew = {
                val next = System.nanoTime() + millisToNanos(timeouts.requestMillis)
                connection.deadlineNanos = if (next - giveUpAt > 0) giveUpAt else next
            }
            renew()
            val rest = ProgressInputStream(input, renew)
            val sink = ByteArray(LINGER_BUFFER_BYTES)
            while (rest.bytesRead < unread && !connection.isPastDeadline()) {
                if (rest.read(sink, 0, minOf(sink.size.toLong(), unread - rest.bytesRead).toInt()) < 0) break
            }
        }

        /**
         * Gives [connection] to [live], with the [hold] that keeps sharing from going idle; false when sharing has just
         * stopped. The watchdog still closes it if it ever outlives its time.
         */
        private fun keepLive(connection: Connection, place: LanLive.Place, hold: AutoCloseable?): Boolean {
            val socket = connection.socket
            connection.deadlineNanos = System.nanoTime() + millisToNanos(liveLimits.lifeMillis + timeouts.writeIdleMillis)
            connection.isLive = true
            return live.start(
                place,
                object : LiveLine {
                    // A few bytes into an empty send buffer, so this does not wait for the browser.
                    override fun answer(revision: String) = socket.getOutputStream().write(HttpWriter.lastText(revision))

                    /** The page sends nothing more, so the end of its side is all there is to read. */
                    override fun isGone(): Boolean = try {
                        socket.soTimeout = GONE_CHECK_MILLIS
                        socket.getInputStream().read() < 0
                    } catch (e: SocketTimeoutException) {
                        false
                    } catch (e: IOException) {
                        true
                    }

                    override fun end() {
                        try {
                            drop(connection)
                        } finally {
                            hold?.close()
                        }
                    }
                },
            )
        }

        private fun keepAlive(connection: Connection) {
            connection.deadlineNanos = System.nanoTime() + millisToNanos(timeouts.requestMillis)
        }

        private fun extendForWriting(connection: Connection) {
            connection.deadlineNanos = System.nanoTime() + millisToNanos(timeouts.writeIdleMillis)
        }

        private fun dropStalled() {
            val now = System.nanoTime()
            connections.filter { it.isPastDeadline(now) }.forEach(::drop)
        }

        private fun drop(connection: Connection) {
            try {
                connections -= connection
            } finally {
                closeQuietly(connection.socket)
            }
        }

        /**
         * The announcer stopped answering for the name ([status] says why): the Host check refuses it from now on and
         * the state shows only the IP address. Sharing itself goes on.
         */
        fun nameLost(status: LanNameStatus) {
            announcedHost = null
            live.recheck()
            mutableState.update { current ->
                if (active && current is LanServerState.Running) current.copy(nameStatus = status) else current
            }
        }

        private fun pinRenewed(pin: String) {
            mutableState.update { current ->
                if (active && current is LanServerState.Running) current.copy(pin = pin) else current
            }
        }

        /** Every step runs even if an earlier one throws, so one failure never leaves the port, a connection or the name held. */
        fun close() {
            active = false
            try {
                quietly(auth::endAllSessions)
                closeQuietly(serverSocket)
                // Walked in place, not copied: connections close on their own threads meanwhile, and this set's iterator
                // skips one that is gone, where toList() counts first and then fails to read the one it counted.
                quietly { for (connection in connections) quietly { drop(connection) } }
                quietly(live::close)
            } finally {
                // Even after an Error above: once stop() clears the session nothing else can reach these.
                try {
                    quietly(workers::shutdownNow)
                    quietly(watchdog::shutdownNow)
                    // After the page is gone: saying goodbye and waiting for the responder takes a moment. Its socket and
                    // lock are released on every path, even when it throws.
                    quietly(announcement::close)
                } finally {
                    // On Linux a listening socket stays open until the thread blocked in accept() wakes up, so wait
                    // for it: otherwise the port still answers after stop(), and an immediate start() finds it busy.
                    try {
                        acceptThread?.takeIf { it !== Thread.currentThread() }?.join(ACCEPT_EXIT_TIMEOUT_MILLIS)
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                }
            }
        }

        /** Runs one step of [close]; a step that throws is skipped so the next ones still run. */
        private inline fun quietly(step: () -> Unit) {
            try {
                step()
            } catch (e: RuntimeException) {
                // Nothing more can be done for this step.
            }
        }
    }

    /** Calls [signal] when a task, project, epic or habit may have changed, from the phone or a computer, until closed. */
    private fun listenForChanges(signal: () -> Unit): AutoCloseable {
        val changes = tasks?.changes ?: return AutoCloseable {}
        // An unreadable file is retried by the repository; anything else it throws ends the listening, and each page
        // still finds a change when its connection is renewed.
        val job = CoroutineScope(Dispatchers.Default).launch { changes.catch { }.collect { signal() } }
        return AutoCloseable { job.cancel() }
    }

    /** Sharing ended without stop(): the accept loop failed or too many PINs were wrong. */
    private fun failed(failedSession: Session, failure: LanFailure) {
        synchronized(this) {
            if (session !== failedSession) return
            try {
                failedSession.close()
            } finally {
                session = null
                mutableState.value = LanServerState.Stopped(failure)
            }
        }
    }

    companion object {
        /** Port 80 first so the address needs no port; Android normally refuses it, so 8080 next. */
        val DEFAULT_PORTS = listOf(80, 8080)
        const val DEFAULT_PAGE_TITLE = "E-Ink Launcher"
        const val MAX_CONNECTIONS = 16

        /** As many as a browser opens to one site; a 7th connection from the same address is closed. */
        const val MAX_CONNECTIONS_PER_CLIENT = 6
        private const val BACKLOG = 32
        private const val ACCEPT_EXIT_TIMEOUT_MILLIS = 2_000L
        private const val READ_TIMEOUT_MILLIS = 15_000
        private const val IDLE_WORKER_SECONDS = 30L
        private const val OUTPUT_BUFFER_BYTES = 64 * 1024
        private const val GONE_CHECK_MILLIS = 1
        private const val LINGER_BUFFER_BYTES = 16 * 1024

        /**
         * The server for this phone: all of shared storage, on the Wi-Fi address, announced as the `<name>.local`
         * that [name] reads from settings at each start. [taskCounts] reads the phone's open-task counts for the hub
         * on a connection thread, each time the hub is opened.
         */
        fun forDevice(context: Context, taskCounts: () -> TaskCounts?, name: () -> String): LanFileServer {
            // The root of shared storage; reading it needs All files access, which MVP-79 asks for.
            @Suppress("DEPRECATION")
            val root = Environment.getExternalStorageDirectory()
            val appContext = context.applicationContext
            return LanFileServer(
                root,
                AndroidWifiAddressProvider(appContext),
                name = name,
                announcer = MdnsNameAnnouncer(appContext),
                // Real time, deep sleep included, so 30 idle minutes are 30 minutes on the clock.
                activity = LanActivity(SystemClock::elapsedRealtime),
                taskCounts = taskCounts,
                // The app's one tasks repository, so the computer's Tasks pages change the same store as the phone.
                tasks = (appContext as? EinkLauncherApplication)?.container?.tasksRepository,
            )
        }
    }
}

private fun millisToNanos(millis: Long): Long = TimeUnit.MILLISECONDS.toNanos(millis)

/**
 * Reports progress after every [PROGRESS_SLICE_BYTES] read, so a large upload that keeps moving is never
 * cut off, while a small body (a form of a few bytes) never earns more time than its first deadline.
 */
private class ProgressInputStream(input: InputStream, private val onProgress: () -> Unit) : FilterInputStream(input) {
    private var sinceProgress = 0L

    /** Bytes of the body read so far. */
    var bytesRead = 0L
        private set

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) counted(1)
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) counted(n.toLong())
        return n
    }

    override fun skip(n: Long): Long = super.skip(n).also { if (it > 0) counted(it) }

    private fun counted(bytes: Long) {
        bytesRead += bytes
        sinceProgress += bytes
        if (sinceProgress >= PROGRESS_SLICE_BYTES) {
            sinceProgress = 0
            onProgress()
        }
    }

    private companion object {
        const val PROGRESS_SLICE_BYTES = 64 * 1024L
    }
}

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
 * True when a Host header names this phone the way the browser reached it: the bound IP address [boundHost] or the
 * announced [localHost] (`<name>.local`, ignoring ASCII case; null while no name is announced), followed by exactly
 * [boundPort], which may be left out only when it is 80. Anything else, other `.local` names included, is a page that
 * pointed its own name at the phone.
 */
internal fun isLanHost(hostHeader: String, boundHost: String, boundPort: Int, localHost: String?): Boolean {
    val colon = hostHeader.lastIndexOf(':')
    val name = if (colon >= 0) {
        if (hostHeader.substring(colon + 1) != boundPort.toString()) return false
        hostHeader.substring(0, colon)
    } else {
        if (boundPort != 80) return false
        hostHeader
    }
    if (name.isEmpty()) return false
    return name == boundHost || (localHost != null && equalsIgnoringAsciiCase(name, localHost))
}

/** Compares [text] with the lowercase [lowercase], folding only A to Z: other characters never match a letter. */
private fun equalsIgnoringAsciiCase(text: String, lowercase: String): Boolean =
    text.length == lowercase.length &&
        text.indices.all { i ->
            val c = text[i]
            (if (c in 'A'..'Z') c + ('a' - 'A') else c) == lowercase[i]
        }

private fun closeQuietly(closeable: Closeable) {
    try {
        closeable.close()
    } catch (e: IOException) {
        // Already closed or broken; nothing left to do.
    }
}
