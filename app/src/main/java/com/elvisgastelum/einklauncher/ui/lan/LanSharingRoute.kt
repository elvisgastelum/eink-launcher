package com.elvisgastelum.einklauncher.ui.lan

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.elvisgastelum.einklauncher.EinkLauncherApplication
import com.elvisgastelum.einklauncher.data.settings.LanName
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.lan.LanSharingController
import com.elvisgastelum.einklauncher.lan.LanStopReason
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.LocalLauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * What LAN sharing uses from the app and from Android. The app's own comes from [AppContainer]
 * (com.elvisgastelum.einklauncher.AppContainer); tests provide fakes through [LocalLanSharing].
 * [wifiNameAccess] is the location access the screen asks for only to show the Wi-Fi name.
 * [now] is a monotonic clock in milliseconds; [lanName] is the stored name sharing announces as `<name>.local`.
 */
class LanSharingDeps(
    val controller: LanSharingController,
    val hasAllFilesAccess: () -> Boolean,
    val openAllFilesAccess: () -> Boolean,
    val openWifiSettings: () -> Boolean,
    val wifiNameAccess: WifiNameAccess,
    val now: () -> Long = SystemClock::uptimeMillis,
    val lanName: Flow<String> = flowOf(LanName.DEFAULT),
)

/** Overrides [LanSharingDeps] for everything below; null (the default) uses the app's. */
val LocalLanSharing = staticCompositionLocalOf<LanSharingDeps?> { null }

/** The [LanSharingDeps] in effect: the provided ones, or the app's. */
@Composable
fun rememberLanSharingDeps(): LanSharingDeps {
    val provided = LocalLanSharing.current
    val context = LocalContext.current
    return provided ?: remember(context) { appLanSharingDeps(context) }
}

private fun appLanSharingDeps(context: Context): LanSharingDeps {
    val container = (context.applicationContext as EinkLauncherApplication).container
    return LanSharingDeps(
        controller = container.lanSharing,
        hasAllFilesAccess = ::hasAllFilesAccess,
        openAllFilesAccess = { openAllFilesAccess(context) },
        openWifiSettings = { openWifiSettings(context) },
        wifiNameAccess = container.wifiNameAccess,
        lanName = container.settingsRepository.settings.map { it.lanName }.distinctUntilChanged(),
    )
}

/**
 * A tap on the main button this soon after the last one that counted is the second tap of a double tap and is
 * ignored, so a double tap never starts and stops sharing at once.
 */
const val LAN_BUTTON_SETTLE_MILLIS = 500L

/**
 * The LAN sharing screen with everything that keeps sharing safe:
 * - Nothing listens until Start sharing; leaving the screen in any way stops sharing. Back, Home and a
 *   swipe that opens another screen remove this screen, and its disposal stops the server. Stop sharing,
 *   any sideways swipe and the launcher being paused (another app, even a see-through one or an assistant
 *   over it, Recents, the screen turning off) stop it too; it never starts again by itself.
 * - While sharing, the screen is kept awake, and the controller stops sharing when the Wi-Fi goes or changes.
 * - All files access is read again on every resume; without it the server is stopped and screen 21 shows.
 * - Once past screen 21, a visit asks once with Android's own dialog for the location access Android needs before it
 *   tells the launcher the Wi-Fi name, unless it is allowed or Android no longer asks. Start is ignored only while
 *   that dialog is open; without the name, Ready shows "Connected". Only this screen's watch asks Android for the
 *   name, and only while not sharing.
 * [onBack] leaves the screen.
 */
@Composable
fun LanSharingRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val deps = rememberLanSharingDeps()
    val controller = deps.controller
    val latestDeps by rememberUpdatedState(deps)

    // Leaving the screen, however it happens, stops sharing.
    DisposableEffect(controller) {
        onDispose { controller.stop() }
    }

    var hasAccess by remember { mutableStateOf(deps.hasAllFilesAccess()) }
    // Whether Android gives the Wi-Fi name: read again on every resume (it may be allowed in Android's settings) and
    // after the dialog answers.
    var wifiNameAllowed by remember { mutableStateOf(deps.wifiNameAccess.granted()) }
    // From the launch of Android's location dialog until its answer, Start is ignored: the dialog pauses the launcher,
    // and that pause would stop sharing started under it. The next resume after a pause clears it too, so a lost answer
    // never keeps Start off.
    var wifiNameDialogOpen by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, controller) {
        var paused = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    // A resume after a pause ends Android's dialog, answered or not. The resume the observer gets when
                    // it is added can come after the dialog was launched, so it must not count.
                    if (paused) wifiNameDialogOpen = false
                    paused = false
                    hasAccess = latestDeps.hasAllFilesAccess()
                    wifiNameAllowed = latestDeps.wifiNameAccess.granted()
                }
                // Another app (a see-through one or an assistant only pauses the launcher), Recents or the screen
                // turning off: the owner no longer has this screen. The pages this screen opens are only offered
                // while not sharing, so pausing for them stops nothing.
                Lifecycle.Event.ON_PAUSE -> {
                    paused = true
                    controller.stopBecause(LanStopReason.LeftScreen)
                }
                // Only for a screen that was never resumed: a second stop right behind the pause's would replace it on
                // the worker before it kept its reason.
                Lifecycle.Event.ON_STOP -> if (!paused) controller.stopBecause(LanStopReason.LeftScreen)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val server by controller.serverState.collectAsState()
    val sharing = server is LanServerState.Running
    // Android counts every Wi-Fi report that carries the name as a location access, so only this screen's watch asks
    // for it, and only while not sharing: screen 23 shows no name. Android also checks location access each time it
    // reports but reports nothing new when access is allowed, so a watch started before that never gets the name.
    // Either change starts a new watch; the value shown stays until the new watch reports.
    val readsName = !sharing
    val wifiUpdates = remember(controller, wifiNameAllowed, readsName) {
        controller.wifi.updates(includeName = readsName)
    }
    val wifi by wifiUpdates.collectAsState(initial = remember(controller) { controller.wifi.current() })
    val reason by controller.stopReason.collectAsState()
    val busy by controller.busy.collectAsState()
    // Null until read, so a renamed phone never shows the default name for a moment.
    val lanName by remember(deps) { deps.lanName }.collectAsState(initial = null)
    val state = lanScreenState(hasAccess, wifi, server, reason, busy, lanName?.let { it + LanName.SUFFIX })

    val activity = LocalActivity.current
    val askForWifiName = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        wifiNameDialogOpen = false
        val access = latestDeps.wifiNameAccess
        wifiNameAllowed = access.granted()
        // False once Android stops showing its dialog (refused twice, or "Don't ask again"). A dialog dismissed
        // without an answer reads false too, so the launcher may stop asking until it restarts.
        access.answered(askAgain = activity?.shouldShowRequestPermissionRationale(ACCESS_FINE_LOCATION) == true)
    }
    // Once per visit, and only past screen 21: the name shows only on Ready. The dialog pauses the launcher, which
    // stops sharing, so never while sharing; only Start waits, and only while the dialog is open.
    var askedForWifiName by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasAccess) {
        if (!hasAccess || askedForWifiName) return@LaunchedEffect
        if (controller.serverState.value is LanServerState.Running) return@LaunchedEffect
        if (!latestDeps.wifiNameAccess.shouldAsk()) return@LaunchedEffect
        askedForWifiName = true
        wifiNameDialogOpen = true
        askForWifiName.launch(WIFI_NAME_PERMISSIONS)
    }

    // Access turned off while sharing (possible only if Android keeps the launcher running): stop at once.
    LaunchedEffect(hasAccess, sharing) {
        if (!hasAccess && sharing) controller.stop()
    }

    // Keep the screen awake only while sharing; never leave the flag behind on another screen.
    val view = LocalView.current
    DisposableEffect(view, sharing) {
        view.keepScreenOn = sharing
        onDispose { view.keepScreenOn = false }
    }

    // The main button changes in place (Start sharing, then Stop sharing): drop the second tap of a double tap.
    val doubleTap = remember { DoubleTapGuard() }

    var accessUnavailable by rememberSaveable { mutableStateOf(false) }
    var wifiUnavailable by rememberSaveable { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    // Sideways swipes keep their saved actions here too, but stop sharing first.
    val outer = LocalLauncherGestureActions.current
    val gestures = remember(outer, controller) {
        LauncherGestureActions(
            onSwipeLeftToRight = {
                controller.stop()
                outer.onSwipeLeftToRight()
            },
            onSwipeRightToLeft = {
                controller.stop()
                outer.onSwipeRightToLeft()
            },
            onDoubleTap = outer.onDoubleTap,
        )
    }
    ProvideLauncherGestures(gestures) {
        LanSharingScreen(
            state = state,
            onBack = onBack,
            onAllowAccess = { accessUnavailable = !deps.openAllFilesAccess() },
            onStart = {
                if (!wifiNameDialogOpen && doubleTap.counts(deps.now())) {
                    // Read again: access may have been turned off since the last resume.
                    hasAccess = deps.hasAllFilesAccess()
                    if (hasAccess) controller.start()
                }
            },
            onStop = { if (doubleTap.counts(deps.now())) controller.stop() },
            onOpenWifiSettings = { wifiUnavailable = !deps.openWifiSettings() },
            accessUnavailable = accessUnavailable,
            wifiUnavailable = wifiUnavailable,
            modifier = modifier.fillMaxSize().launcherGestures(),
        )
    }
}

/**
 * Remembers when the main button last took a tap, so the second tap of a double tap is dropped. Timing from the tap,
 * not from the screen changing, keeps a deliberate Stop sharing after a slow start, or a Start sharing right after the
 * Wi-Fi comes back, from being lost. Not state: draws nothing.
 */
private class DoubleTapGuard {
    private var countedAt: Long? = null

    /** Whether a tap at [now] counts; a tap that counts starts a new double-tap window. */
    fun counts(now: Long): Boolean {
        val last = countedAt
        if (last != null && now - last < LAN_BUTTON_SETTLE_MILLIS) return false
        countedAt = now
        return true
    }
}
