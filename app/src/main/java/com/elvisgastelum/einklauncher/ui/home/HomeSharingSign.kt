package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.ui.clock.fitScale
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.lan.rememberLanSharingDeps
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** At most this many measurements refine a shrunken address; each one only ever lowers it. */
private const val FIT_PASSES = 4

/** Test tag of the sign home shows while LAN sharing runs (screen 29). */
const val HOME_SHARING_SIGN_TAG = "home_sharing_sign"

/**
 * What home's sharing sign shows while LAN sharing runs (screen 29): the [address] a computer opens, as the LAN
 * sharing screen shows it, and Stop, which calls [onStop] and is off while [busy] (a start or stop still under way).
 */
data class HomeSharing(val address: String, val busy: Boolean, val onStop: () -> Unit)

/**
 * Home's sharing sign from the LAN sharing controller in effect: null unless sharing runs, so the sign goes however
 * sharing stops. Stop is the controller's own stop, the call Stop sharing makes on the LAN sharing screen.
 */
@Composable
fun rememberHomeSharing(): HomeSharing? {
    val controller = rememberLanSharingDeps().controller
    val server by controller.serverState.collectAsState()
    val busy by controller.busy.collectAsState()
    val running = server as? LanServerState.Running ?: return null
    return HomeSharing(running.localAddress ?: running.address, busy, controller::stop)
}

/**
 * Home's sharing sign (screen 29): a black bar with "LAN sharing is on" and Stop on its first line, and the address
 * below, on one line shrunk to fit when too long. Stop calls [HomeSharing.onStop]; a tap anywhere else on the bar calls
 * [onOpen], which opens LAN sharing, and with a null [onOpen] (a favorite being moved) the bar's own tap does nothing.
 * Its colours follow the theme, so the dark theme swaps them.
 */
@Composable
internal fun HomeSharingSign(sharing: HomeSharing, onOpen: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(EInkTheme.colors.content)
            .then(
                if (onOpen != null) {
                    Modifier.noMotionClickable(role = Role.Button, onClickLabel = "Open LAN sharing", onClick = onOpen)
                } else {
                    Modifier.semantics(mergeDescendants = true) {}
                },
            )
            .testTag(HOME_SHARING_SIGN_TAG),
    ) {
        Column(
            Modifier
                .weight(1f)
                .alignByBaseline()
                .padding(start = EInkTheme.spacing.M, top = EInkTheme.spacing.S, bottom = EInkTheme.spacing.S),
        ) {
            Text("LAN sharing is on", style = EInkTheme.typography.action, color = EInkTheme.colors.background)
            SharingAddress(sharing.address)
        }
        TextAction(
            "Stop",
            onClick = sharing.onStop,
            modifier = Modifier.alignByBaseline(),
            style = TextActionStyle.Main,
            enabled = !sharing.busy,
        )
    }
}

/**
 * [address] on one line in the body role and the background colour, shrunk to fit the width it is given. Only the
 * font size scales: the line height stays the role's, so the sign is as tall for every address.
 */
@Composable
private fun SharingAddress(address: String) {
    val body = EInkTheme.typography.body
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = remember(measurer, address, body, constraints.maxWidth) {
            fun width(scale: Float) = measurer.measure(
                address,
                body.copy(fontSize = body.fontSize * scale),
                softWrap = false,
                maxLines = 1,
            ).size.width
            // A shrunk size is not exactly proportional, so each pass measures it again and lowers it until it fits.
            var fit = fitScale(width(1f), constraints.maxWidth)
            repeat(FIT_PASSES) {
                if (fit < 1f) fit *= fitScale(width(fit), constraints.maxWidth)
            }
            fit
        }
        Text(
            text = address,
            style = body.copy(fontSize = body.fontSize * scale),
            color = EInkTheme.colors.background,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
