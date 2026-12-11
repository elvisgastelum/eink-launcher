package com.elvisgastelum.einklauncher.lan

import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What LAN sharing needs from the server; [LanFileServer] is the real one (see [asControl]). */
interface LanServerControl {
    val state: StateFlow<LanServerState>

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

        override fun start(): LanServerState = server.start()

        override fun stop() = server.stop()
    }
}

/** Why sharing stopped, or could not start, without the owner tapping Stop sharing. */
enum class LanStopReason {
    /** The phone left Wi-Fi (or had none when sharing started). */
    WifiLost,

    /** The phone moved to another Wi-Fi network, so the address the server listened on is gone. */
    WifiChanged,

    /** The launcher went to the background or the screen turned off. */
    LeftScreen,

    /** No port could be opened. */
    PortUnavailable,

    /** The server failed. */
    ServerError,
}

/**
 * Starts and stops LAN sharing for the sharing screen, and stops it when the Wi-Fi it listens on goes away.
 *
 * Every start and stop runs in the order asked, one at a time, on [worker] (starting binds a socket and stopping waits
 * for the port to close, so neither may run on the main thread). Each request takes a new ticket; a start whose ticket
 * is no longer the newest when its turn comes does nothing, and one that is replaced while its socket is binding stops
 * the server as soon as the bind returns. So once [stop] is called, the server ends up stopped even when a start was
 * still on its way, and nothing listens after the screen is gone.
 *
 * While sharing, a watch on [wifi] stops it when the phone has no Wi-Fi ([LanStopReason.WifiLost]) or no longer has the
 * address the server bound to ([LanStopReason.WifiChanged]), and records a failure the server reports by itself.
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

    /** Starts sharing. Ignored while another request is still running, so a double tap starts once. */
    fun start() {
        val mine = synchronized(lock) {
            if (mutableBusy.value) return
            cancelWatchLocked()
            mutableBusy.value = true
            ++ticket
        }
        mutableStopReason.value = null
        worker.execute { runStart(mine) }
    }

    /** Stops sharing because the owner asked (Stop sharing, Back, Home or leaving the screen); forgets the last reason. */
    fun stop() = requestStop(reason = null)

    /** Stops sharing for [reason]; the reason is kept only when sharing was on. */
    fun stopBecause(reason: LanStopReason) = requestStop(reason)

    private fun requestStop(reason: LanStopReason?) {
        val mine = synchronized(lock) {
            cancelWatchLocked()
            mutableBusy.value = true
            ++ticket
        }
        if (reason == null) mutableStopReason.value = null
        worker.execute {
            try {
                val wasSharing = server.state.value is LanServerState.Running
                server.stop()
                if (reason != null && wasSharing && isNewest(mine)) mutableStopReason.value = reason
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
                LanServerState.Stopped(LanFailure.ServerError)
            }
            if (!isNewest(mine)) {
                // Stopped or left while the socket was binding: close what just opened.
                server.stop()
                return
            }
            when (result) {
                is LanServerState.Running -> watch(mine, result.host)
                is LanServerState.Stopped -> mutableStopReason.value = reasonFor(result.failure)
            }
        } finally {
            finish(mine)
        }
    }

    /** Watches the Wi-Fi and the server for the sharing started under [mine], listening on [host]. */
    private fun watch(mine: Long, host: String) {
        val job = scope.launch {
            val sharing = this
            launch {
                server.state.collect { state ->
                    // The server stopped by itself: keep its reason and end this watch.
                    if (state is LanServerState.Stopped && state.failure != null) {
                        if (isNewest(mine)) mutableStopReason.value = reasonFor(state.failure)
                        sharing.cancel()
                    }
                }
            }
            wifi.updates().collect { state ->
                val reason = when {
                    state == null -> LanStopReason.WifiLost
                    host !in state.addresses -> LanStopReason.WifiChanged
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

    private fun reasonFor(failure: LanFailure?): LanStopReason? = when (failure) {
        null -> null
        LanFailure.NoWifi -> LanStopReason.WifiLost
        // Binding fails when the address vanished on the way, so no Wi-Fi now means the Wi-Fi went.
        LanFailure.PortUnavailable -> if (wifi.current() == null) LanStopReason.WifiLost else LanStopReason.PortUnavailable
        LanFailure.ServerError -> LanStopReason.ServerError
    }

    private fun isNewest(mine: Long): Boolean = synchronized(lock) { ticket == mine }

    private fun finish(mine: Long) {
        synchronized(lock) { if (ticket == mine) mutableBusy.value = false }
    }

    private fun cancelWatchLocked() {
        watch?.cancel()
        watch = null
    }
}
