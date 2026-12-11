package com.elvisgastelum.einklauncher.ui.lan

import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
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
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.lan.LanSharingController
import com.elvisgastelum.einklauncher.lan.LanStopReason
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.LocalLauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures

/**
 * What LAN sharing uses from the app and from Android. The app's own comes from [AppContainer]
 * (com.elvisgastelum.einklauncher.AppContainer); tests provide fakes through [LocalLanSharing].
 * [now] is a monotonic clock in milliseconds.
 */
class LanSharingDeps(
    val controller: LanSharingController,
    val hasAllFilesAccess: () -> Boolean,
    val openAllFilesAccess: () -> Boolean,
    val openWifiSettings: () -> Boolean,
    val now: () -> Long = SystemClock::uptimeMillis,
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
    )
}

/** Taps on the main button this soon after it changed are ignored, so a double tap never starts and stops at once. */
const val LAN_BUTTON_SETTLE_MILLIS = 500L

/**
 * The LAN sharing screen with everything that keeps sharing safe:
 * - Nothing listens until Start sharing; leaving the screen in any way stops sharing. Back, Home and a
 *   swipe that opens another screen remove this screen, and its disposal stops the server. Stop sharing,
 *   any sideways swipe and the launcher going to the background (another app, Recents, the screen turning
 *   off) stop it too; it never starts again by itself.
 * - While sharing, the screen is kept awake, and the controller stops sharing when the Wi-Fi goes or changes.
 * - All files access is read again on every resume; without it the server is stopped and screen 21 shows.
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
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> hasAccess = latestDeps.hasAllFilesAccess()
                // Another app, Recents or the screen turning off: the owner is no longer looking at the PIN.
                Lifecycle.Event.ON_STOP -> controller.stopBecause(LanStopReason.LeftScreen)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val wifiUpdates = remember(controller) { controller.wifi.updates() }
    val wifi by wifiUpdates.collectAsState(initial = remember(controller) { controller.wifi.current() })
    val server by controller.serverState.collectAsState()
    val reason by controller.stopReason.collectAsState()
    val busy by controller.busy.collectAsState()
    val state = lanScreenState(hasAccess, wifi, server, reason, busy)
    val sharing = server is LanServerState.Running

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

    // The main button changes in place (Start sharing, then Stop sharing): ignore taps right after a change.
    val settle = remember { ButtonSettle() }
    settle.show(state::class, deps.now)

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
                if (settle.isSettled(deps.now)) {
                    // Read again: access may have been turned off since the last resume.
                    hasAccess = deps.hasAllFilesAccess()
                    if (hasAccess) controller.start()
                }
            },
            onStop = { if (settle.isSettled(deps.now)) controller.stop() },
            onOpenWifiSettings = { wifiUnavailable = !deps.openWifiSettings() },
            accessUnavailable = accessUnavailable,
            wifiUnavailable = wifiUnavailable,
            modifier = modifier.fillMaxSize().launcherGestures(),
        )
    }
}

/** Remembers when the screen last changed, so taps meant for the previous button are dropped. Not state: draws nothing. */
private class ButtonSettle {
    private var shown: Any? = null
    private var changedAt: Long? = null

    fun show(kind: Any, now: () -> Long) {
        if (shown != null && kind != shown) changedAt = now()
        shown = kind
    }

    fun isSettled(now: () -> Long): Boolean = changedAt?.let { now() - it >= LAN_BUTTON_SETTLE_MILLIS } ?: true
}
