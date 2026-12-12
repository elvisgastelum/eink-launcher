package com.elvisgastelum.einklauncher.ui.lan

import android.os.Looper
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import com.elvisgastelum.einklauncher.data.settings.LanName
import com.elvisgastelum.einklauncher.lan.LanActivity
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** A server that opens no socket: [start] answers with [nextStart] and both calls are counted. */
internal class FakeLanServer : LanServerControl {
    override val state = MutableStateFlow<LanServerState>(LanServerState.Stopped())
    override val activity = LanActivity { 0L }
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

/**
 * Wi-Fi that the test sets through [flow]; null is no Wi-Fi. A watch that did not ask for the name never gets it, as on
 * Android; [watches] lists, in order, whether each watch asked. When [nameVisible] is set it follows Android's rule for
 * the name: a watch started while it returns false never sees the name, and [current] never has it. Null (the default)
 * shows the name to every watch that asked.
 */
internal class FakeWifiWatcher(initial: WifiState?) : WifiWatcher {
    val flow = MutableStateFlow(initial)
    var nameVisible: (() -> Boolean)? = null
    val watches = mutableListOf<Boolean>()

    override fun current(): WifiState? = if (nameVisible != null) flow.value?.copy(name = null) else flow.value

    override fun updates(includeName: Boolean): Flow<WifiState?> = flow {
        watches += includeName
        val hide = !includeName || nameVisible?.invoke() == false
        emitAll(if (hide) this@FakeWifiWatcher.flow.map { it?.copy(name = null) } else this@FakeWifiWatcher.flow)
    }
}

/** The Wi-Fi name access the test sets: [allowed] is the permission, [asks] is whether Android still lets the screen ask. */
internal class FakeWifiNameAccess : WifiNameAccess {
    var allowed = false
    var asks = false
    val answers = mutableListOf<Boolean>()

    override fun granted() = allowed

    override fun shouldAsk() = asks && !allowed

    override fun answered(askAgain: Boolean) {
        answers += askAgain
    }
}

/** The notification access the test sets: [allowed] is the permission, [asks] is whether Android still lets the screen ask. */
internal class FakeNotificationAccess : NotificationAccess {
    var allowed = false
    var asks = false
    val answers = mutableListOf<Boolean>()

    override fun granted() = allowed

    override fun shouldAsk() = asks && !allowed

    override fun answered(askAgain: Boolean) {
        answers += askAgain
    }
}

/**
 * The local network access the test sets: [allowed] is the permission (true, the default, is also Android 16 and lower,
 * where there is none), [asks] is whether Android still lets Start sharing ask.
 */
internal class FakeLocalNetworkAccess : LocalNetworkAccess {
    var allowed = true
    var asks = false
    val answers = mutableListOf<Boolean>()

    override fun granted() = allowed

    override fun shouldAsk() = asks && !allowed

    override fun answered(askAgain: Boolean) {
        answers += askAgain
    }
}

/**
 * Stands in for Android's permission dialog: a launch is recorded in [requests] and stays unanswered until the test
 * calls [answer]. Provide it through LocalActivityResultRegistryOwner. Main thread only. It does not pause the
 * activity, so a test that needs Android's real order moves the activity to STARTED after the launch and back to
 * RESUMED after [answer].
 */
internal class FakePermissionDialog : ActivityResultRegistry(), ActivityResultRegistryOwner {
    val requests = mutableListOf<List<String>>()
    private var pending: Int? = null

    override val activityResultRegistry: ActivityResultRegistry get() = this

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        @Suppress("UNCHECKED_CAST")
        requests += (input as Array<String>).toList()
        pending = requestCode
    }

    /** Answers the open request: every permission in [granted] is allowed, the rest refused. */
    fun answer(vararg granted: String) {
        check(Looper.myLooper() == Looper.getMainLooper()) { "answer on the main thread" }
        val code = checkNotNull(pending) { "no permission request is open" }
        pending = null
        dispatchResult(code, requests.last().associateWith { it in granted })
    }

    /** Closes the open request with no answer, as Android does when it is dismissed or the activity is recreated. */
    fun dismiss() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "dismiss on the main thread" }
        val code = checkNotNull(pending) { "no permission request is open" }
        pending = null
        dispatchResult(code, emptyMap<String, Boolean>())
    }
}

/**
 * Everything the LAN sharing screen uses, faked: a real [LanSharingController] whose work runs at once on the calling
 * thread, over [server] and [wifi]. Provide [deps] through [LocalLanSharing]. [clock] is the screen's clock in
 * milliseconds; advance it by [LAN_BUTTON_SETTLE_MILLIS] after a main-button tap, or the next tap is a double tap.
 * [keeps] counts the times the screen asked for the keep-sharing service; [keepSucceeds] false is Android refusing it.
 * Call [close] after the test.
 */
internal class FakeLanSharing(
    var access: Boolean = true,
    wifi: WifiState? = HOME_WIFI,
) {
    val server = FakeLanServer()
    val wifi = FakeWifiWatcher(wifi)
    val wifiNameAccess = FakeWifiNameAccess()
    val notificationAccess = FakeNotificationAccess()
    val localNetworkAccess = FakeLocalNetworkAccess()
    var appSettingsAvailable = true
    var appSettingsOpened = 0
        private set
    var keepSucceeds = true
    var keeps = 0
        private set
    var clock = 0L
    var accessPageAvailable = true
    var accessPagesOpened = 0
        private set
    var wifiPageAvailable = true
    var wifiPagesOpened = 0
        private set

    /** The stored LAN name the Ready screen shows. */
    val lanName = MutableStateFlow(LanName.FALLBACK)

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
        wifiNameAccess = wifiNameAccess,
        notificationAccess = notificationAccess,
        keepSharing = {
            keeps++
            keepSucceeds
        },
        localNetworkAccess = localNetworkAccess,
        openAppSettings = {
            appSettingsOpened++
            appSettingsAvailable
        },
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
