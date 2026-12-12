package com.elvisgastelum.einklauncher.lan

import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Sharing stops after this long with no request from a computer and no page connected (owner: "By hand, or after
 * 30 min idle (no request and no computer with the page opened)").
 */
const val LAN_IDLE_STOP_MILLIS = 30 * 60_000L

/** What LAN sharing needs from the server; [LanFileServer] is the real one (see [asControl]). */
interface LanServerControl {
    val state: StateFlow<LanServerState>

    /** What computers are doing with the server, for the idle stop. */
    val activity: LanActivity

    /** Binds the socket and returns the new state; blocks, so it runs off the main thread. */
    fun start(): LanServerState

    /** Closes the socket and every connection; blocks until the port is free. */
    fun stop()
}

/** This server as a [LanServerControl]. */
fun LanFileServer.asControl(): LanServerControl {
    val server = this
    return object : LanServerControl {
        override val state: StateFlow<LanServerState> get() = server.state

        override val activity: LanActivity get() = server.activity

        override fun start(): LanServerState = server.start()

        override fun stop() = server.stop()
    }
}

/** Why sharing stopped, or could not start, without the owner tapping Stop sharing. */
enum class LanStopReason {
    /** The phone left Wi-Fi (or had none when sharing started). */
    WifiLost,

    /** The phone moved to another Wi-Fi network, so the network the server listened on is gone. */
    WifiChanged,

    /** No request from a computer and no page connected for [LAN_IDLE_STOP_MILLIS]. */
    Idle,

    /** No port could be opened. */
    PortUnavailable,

    /** The server failed. */
    ServerError,

    /** Too many wrong PINs since sharing started; starting again makes a new PIN. */
    TooManyWrongPins,
}

/**
 * Starts and stops LAN sharing, and stops it when the Wi-Fi it listens on goes away or nothing uses it for
 * [LAN_IDLE_STOP_MILLIS]. One per process: the sharing screen, the notification and the sharing service
 * ([LanSharingService]) all use it, so sharing outlives the screen.
 *
 * Every start and stop runs in the order asked, one at a time, on [worker] (starting binds a socket and stopping waits
 * for the port to close, so neither may run on the main thread). Each request takes a new ticket; a start whose ticket
 * is no longer the newest when its turn comes does nothing, and one that is replaced while its socket is binding stops
 * the server as soon as the bind returns. So once [stop] is called, the server ends up stopped even when a start was
 * still on its way.
 *
 * While sharing, a watch on [wifi] stops it when the phone has no Wi-Fi ([LanStopReason.WifiLost]) or when the network
 * the server bound on ([LanServerState.Running.network]) no longer holds its address ([LanStopReason.WifiChanged]):
 * moving to another network stops sharing even when the new one hands out the same address. When the server cannot
 * tell its network, the networks that held the address in the watch's first value stand in for it. It also records a
 * failure the server reports by itself. A second watch stops it ([LanStopReason.Idle]) once the server's
 * [LanServerControl.activity] has been idle for [LAN_IDLE_STOP_MILLIS], counted from the start.
 * [stopReason] says why the last sharing ended when the owner did not stop it; [busy] is true from a request until the
 * worker has finished it.
 */
class LanSharingController(
    private val server: LanServerControl,
    val wifi: WifiWatcher,
    private val worker: Executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "lan-sharing").apply { isDaemon = true }
    },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    /** The server's state: Running while sharing, with its address and the current PIN. */
    val serverState: StateFlow<LanServerState> get() = server.state

    private val mutableBusy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = mutableBusy.asStateFlow()

    private val mutableStopReason = MutableStateFlow<LanStopReason?>(null)
    val stopReason: StateFlow<LanStopReason?> = mutableStopReason.asStateFlow()

    private val lock = Any()

    /** The newest request; guarded by [lock]. */
    private var ticket = 0L

    /** The Wi-Fi and server watch of the current sharing; guarded by [lock]. */
    private var watch: Job? = null

    /** The ticket of the newest start; guarded by [lock]. */
    private var startTicket = 0L

    /** Starts sharing. Ignored while another request is still running, so a double tap starts once. */
    fun start() {
        val mine = synchronized(lock) {
            if (mutableBusy.value) return
            cancelWatchLocked()
            mutableBusy.value = true
            mutableStopReason.value = null
            startTicket = ++ticket
            startTicket
        }
        worker.execute { runStart(mine) }
    }

    /** Stops sharing because the owner asked (Stop sharing on the screen, in the notification or on home); forgets the last reason. */
    fun stop() = requestStop(reason = null)

    /** Stops sharing for [reason]; the reason is kept only when sharing was on or this stop cut a start short. */
    fun stopBecause(reason: LanStopReason) = requestStop(reason)

    private fun requestStop(reason: LanStopReason?) {
        var cutsStartShort = false
        val mine = synchronized(lock) {
            cancelWatchLocked()
            // The newest request is a start still on its way: it will not share, so the reason says why.
            cutsStartShort = mutableBusy.value && startTicket == ticket
            mutableBusy.value = true
            if (reason == null) mutableStopReason.value = null
            ++ticket
        }
        worker.execute {
            try {
                val wasSharing = server.state.value is LanServerState.Running
                server.stop()
                if (reason != null && (wasSharing || cutsStartShort)) setReasonIfNewest(mine, reason)
            } finally {
                finish(mine)
            }
        }
    }

    private fun runStart(mine: Long) {
        // A stop (or another start) came first: it is the newest request and its own task ends the busy state.
        if (!isNewest(mine)) return
        try {
            val result = try {
                server.start()
            } catch (e: RuntimeException) {
                // The server may already say Running (it sets its state before its accept thread starts): close it.
                stopQuietly()
                LanServerState.Stopped(LanFailure.ServerError)
            }
            if (!isNewest(mine)) {
                // Stopped or left while the socket was binding: close what just opened.
                server.stop()
                return
            }
            when (result) {
                is LanServerState.Running -> watch(mine, result.host, result.network)
                is LanServerState.Stopped -> setReasonIfNewest(mine, reasonFor(result.failure))
            }
        } finally {
            finish(mine)
        }
    }

    /**
     * Watches the Wi-Fi and the server for the sharing started under [mine], listening on [host] of the Wi-Fi network
     * [network] (null when the server could not tell it).
     */
    private fun watch(mine: Long, host: String, network: String?) {
        server.activity.restart()
        val job = scope.launch {
            val sharing = this
            launch { stopWhenIdle(mine) }
            launch {
                server.state.collect { state ->
                    // The server stopped by itself: keep its reason and end this watch.
                    if (state is LanServerState.Stopped && state.failure != null) {
                        setReasonIfNewest(mine, reasonFor(state.failure))
                        sharing.cancel()
                    }
                }
            }
            // The network the socket is bound on. Without it, the networks that held the address in the first value.
            var bound: Set<String>? = network?.let(::setOf)
            wifi.updates().collect { state ->
                val holding = state?.networks.orEmpty().filterValues { host in it }.keys
                val owners = bound ?: holding.also { bound = it }
                val reason = when {
                    state == null -> LanStopReason.WifiLost
                    owners.none { it in holding } -> LanStopReason.WifiChanged
                    else -> null
                }
                if (reason != null && isNewest(mine) && server.state.value is LanServerState.Running) {
                    requestStop(reason)
                }
            }
        }
        synchronized(lock) {
            if (ticket == mine && job.isActive) watch = job else job.cancel()
        }
    }

    /** Waits until the server has been idle for [LAN_IDLE_STOP_MILLIS], then stops the sharing started under [mine]. */
    private suspend fun stopWhenIdle(mine: Long) {
        val activity = server.activity
        while (true) {
            val left = LAN_IDLE_STOP_MILLIS - activity.idleMillis()
            if (left <= 0) break
            delay(left)
        }
        if (isNewest(mine) && server.state.value is LanServerState.Running) requestStop(LanStopReason.Idle)
    }

    private fun reasonFor(failure: LanFailure?): LanStopReason? = when (failure) {
        null -> null
        LanFailure.NoWifi -> LanStopReason.WifiLost
        // Binding fails when the address vanished on the way, so no Wi-Fi now means the Wi-Fi went.
        LanFailure.PortUnavailable -> if (wifi.current() == null) LanStopReason.WifiLost else LanStopReason.PortUnavailable
        LanFailure.ServerError -> LanStopReason.ServerError
        LanFailure.TooManyWrongPins -> LanStopReason.TooManyWrongPins
    }

    private fun isNewest(mine: Long): Boolean = synchronized(lock) { ticket == mine }

    /** Keeps [reason] only while [mine] is the newest request, so it never overwrites what a later request set. */
    private fun setReasonIfNewest(mine: Long, reason: LanStopReason?) {
        synchronized(lock) { if (ticket == mine) mutableStopReason.value = reason }
    }

    private fun stopQuietly() {
        try {
            server.stop()
        } catch (e: RuntimeException) {
            // Nothing more can be closed.
        }
    }

    private fun finish(mine: Long) {
        synchronized(lock) { if (ticket == mine) mutableBusy.value = false }
    }

    private fun cancelWatchLocked() {
        watch?.cancel()
        watch = null
    }
}
