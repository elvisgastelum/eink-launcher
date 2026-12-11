package com.elvisgastelum.einklauncher.ui.lan

import com.elvisgastelum.einklauncher.data.settings.LanName
import com.elvisgastelum.einklauncher.lan.LanServerControl
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.lan.LanSharingController
import com.elvisgastelum.einklauncher.lan.WifiState
import com.elvisgastelum.einklauncher.lan.WifiWatcher
import com.elvisgastelum.einklauncher.lan.lanAddress
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** A server that opens no socket: [start] answers with [nextStart] and both calls are counted. */
internal class FakeLanServer : LanServerControl {
    override val state = MutableStateFlow<LanServerState>(LanServerState.Stopped())
    var nextStart: () -> LanServerState = { running() }
    var starts = 0
        private set
    var stops = 0
        private set

    val isRunning: Boolean get() = state.value is LanServerState.Running

    override fun start(): LanServerState {
        starts++
        if (state.value is LanServerState.Running) return state.value
        return nextStart().also { state.value = it }
    }

    override fun stop() {
        stops++
        state.value = LanServerState.Stopped()
    }

    companion object {
        const val HOST = "192.168.1.5"

        /** Running on [HOST]:[port] with [pin]; port 80 gives an address without the port. */
        fun running(pin: String = "482913", port: Int = 8080) =
            LanServerState.Running(lanAddress(HOST, port), HOST, port, pin)
    }
}

/** Wi-Fi that the test sets through [flow]; null is no Wi-Fi. */
internal class FakeWifiWatcher(initial: WifiState?) : WifiWatcher {
    val flow = MutableStateFlow(initial)

    override fun current(): WifiState? = flow.value

    override fun updates(): Flow<WifiState?> = flow
}

/**
 * Everything the LAN sharing screen uses, faked: a real [LanSharingController] whose work runs at once on the calling
 * thread, over [server] and [wifi]. Provide [deps] through [LocalLanSharing]. [clock] is the screen's clock in
 * milliseconds; advance it by [LAN_BUTTON_SETTLE_MILLIS] after a main-button tap, or the next tap is a double tap.
 * Call [close] after the test.
 */
internal class FakeLanSharing(
    var access: Boolean = true,
    wifi: WifiState? = HOME_WIFI,
) {
    val server = FakeLanServer()
    val wifi = FakeWifiWatcher(wifi)
    var clock = 0L
    var accessPageAvailable = true
    var accessPagesOpened = 0
        private set
    var wifiPageAvailable = true
    var wifiPagesOpened = 0
        private set

    /** The stored LAN name the Ready screen shows. */
    val lanName = MutableStateFlow(LanName.DEFAULT)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val controller = LanSharingController(server, this.wifi, Executor(Runnable::run), scope)

    val deps = LanSharingDeps(
        controller = controller,
        hasAllFilesAccess = { access },
        openAllFilesAccess = {
            accessPagesOpened++
            accessPageAvailable
        },
        openWifiSettings = {
            wifiPagesOpened++
            wifiPageAvailable
        },
        now = { clock },
        lanName = lanName,
    )

    /** Moves [clock] past the main button's double-tap window. */
    fun settle() {
        clock += LAN_BUTTON_SETTLE_MILLIS
    }

    fun close() = scope.cancel()

    companion object {
        val HOME_WIFI = WifiState(name = "Home-5G", addresses = setOf(FakeLanServer.HOST))
    }
}
