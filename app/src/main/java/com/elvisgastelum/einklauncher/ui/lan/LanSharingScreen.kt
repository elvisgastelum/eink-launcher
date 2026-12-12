package com.elvisgastelum.einklauncher.ui.lan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.settings.SettingsTopBar
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the LAN sharing screen root. */
const val LAN_SHARING_TAG = "lan_sharing"

/** Test tag of the address shown while sharing. */
const val LAN_ADDRESS_TAG = "lan_address"

/** Test tag of the PIN shown while sharing. */
const val LAN_PIN_TAG = "lan_pin"

/**
 * The LAN sharing screen as drawn for [state] (screens 21 to 24): the title with Back at its right, the state's text,
 * and its one main action at the bottom centre. The main action is off while [LanScreenState.Ready.busy] or
 * [LanScreenState.Sharing.busy]. [accessUnavailable], [wifiUnavailable] and [appSettingsUnavailable] add a line when
 * Android had no page to open. Nothing moves or scrolls; everything fits one page.
 */
@Composable
fun LanSharingScreen(
    state: LanScreenState,
    onBack: () -> Unit,
    onAllowAccess: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
    accessUnavailable: Boolean = false,
    wifiUnavailable: Boolean = false,
    appSettingsUnavailable: Boolean = false,
) {
    Column(
        modifier
            .fillMaxSize()
            .testTag(LAN_SHARING_TAG)
            .padding(EInkTheme.sizes.Margin),
    ) {
        SettingsTopBar(title = "LAN sharing", exitLabel = "Back", onExit = onBack)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = EInkTheme.spacing.S),
            verticalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S),
        ) {
            when (state) {
                LanScreenState.NeedsAccess -> NeedsAccess(accessUnavailable)
                LanScreenState.LocalNetworkRefused -> LocalNetworkRefused(appSettingsUnavailable)
                is LanScreenState.Ready -> Ready(state)
                is LanScreenState.Sharing -> Sharing(state)
                is LanScreenState.NoWifi -> NoWifi(state, wifiUnavailable)
            }
        }
        val (label, action, enabled) = when (state) {
            LanScreenState.NeedsAccess -> Triple("Allow access", onAllowAccess, true)
            LanScreenState.LocalNetworkRefused -> Triple("Open settings", onOpenAppSettings, true)
            is LanScreenState.Ready -> Triple("Start sharing", onStart, !state.busy)
            is LanScreenState.Sharing -> Triple("Stop sharing", onStop, !state.busy)
            is LanScreenState.NoWifi -> Triple("Open Wi-Fi settings", onOpenWifiSettings, true)
        }
        TextAction(
            text = label,
            onClick = action,
            style = TextActionStyle.Main,
            enabled = enabled,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun NeedsAccess(unavailable: Boolean) {
    Body(
        buildAnnotatedString {
            append("To show your files to a computer, the launcher needs ")
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append("All files access") }
            append(".")
        },
    )
    Note("Android opens a page with one switch. Turn it on, then come back.")
    if (unavailable) Note("This phone has no All files access page to open.")
}

@Composable
private fun LocalNetworkRefused(unavailable: Boolean) {
    Body(
        buildAnnotatedString {
            append("Sharing needs the ")
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append("Nearby devices") }
            append(" permission so computers on your Wi-Fi can reach this phone.")
        },
    )
    Note("Android opens the launcher's settings. Under Permissions, allow Nearby devices, then come back.")
    if (unavailable) Note("This phone has no settings page to open.")
}

@Composable
private fun Ready(state: LanScreenState.Ready) {
    Body("Share this phone's storage with a computer on the same Wi-Fi.")
    Field(header = "Wi-Fi", value = state.wifiName ?: "Connected")
    state.localHost?.let { Field(header = "Name", value = it) }
    state.reason?.let { Note(it.message()) }
    if (state.needsLocalNetwork) Note(LOCAL_NETWORK_REASON)
    Note("Nothing listens on the network until you tap Start sharing.")
}

/** Why Start sharing asks for local network access, shown before Android's dialog. */
const val LOCAL_NETWORK_REASON = "To share over Wi-Fi, allow nearby devices on your network to reach this phone."

@Composable
private fun Sharing(state: LanScreenState.Sharing) {
    SectionHeader("On your computer, open")
    FitLine(
        text = state.address,
        style = EInkTheme.typography.title,
        minFontSize = EInkTheme.typography.value.fontSize,
        modifier = Modifier.testTag(LAN_ADDRESS_TAG),
    )
    state.otherAddress?.let {
        Text(text = "or $it", style = EInkTheme.typography.value, color = EInkTheme.colors.content)
    }
    state.nameNote?.let { Note(it) }
    Spacer(Modifier.height(EInkTheme.spacing.S))
    SectionHeader("PIN")
    val clock = EInkTheme.typography.clock
    FitLine(
        text = groupedPin(state.pin),
        // Two thirds of the clock: 64 sp at text size M, in the clock's Black weight.
        style = clock.copy(fontSize = clock.fontSize * PIN_SCALE, lineHeight = clock.lineHeight * PIN_SCALE, letterSpacing = 0.em),
        minFontSize = EInkTheme.typography.title.fontSize,
        modifier = Modifier
            .testTag(LAN_PIN_TAG)
            .semantics {
                contentDescription = spokenPin(state.pin)
                // A new PIN after wrong tries is read out without moving the focus.
                liveRegion = LiveRegionMode.Polite
            },
    )
    Note("Sharing keeps running when the phone locks or you leave this screen.")
    Note("It stops when you tap Stop sharing, or after 30 minutes with no computer connected.")
}

@Composable
private fun NoWifi(state: LanScreenState.NoWifi, unavailable: Boolean) {
    Body("Connect to Wi-Fi to share. Mobile data is never used.")
    state.reason?.let { Note(it.message()) }
    if (unavailable) Note("This phone has no Wi-Fi settings page to open.")
}

@Composable
private fun Body(text: String) {
    Text(text = text, style = EInkTheme.typography.body, color = EInkTheme.colors.content)
}

@Composable
private fun Body(text: AnnotatedString) {
    Text(text = text, style = EInkTheme.typography.body, color = EInkTheme.colors.content)
}

/** A grey line, as on screens 21 and 28. */
@Composable
private fun Note(text: String) {
    Text(text = text, style = EInkTheme.typography.body, color = EInkTheme.colors.divider)
}

/** An uppercase header; TalkBack reads it as written in [text]. */
@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        style = EInkTheme.typography.sectionHeader,
        color = EInkTheme.colors.content,
        modifier = Modifier
            .padding(top = EInkTheme.spacing.S)
            .semantics { contentDescription = text },
    )
}

@Composable
private fun Field(header: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(header)
        Text(text = value, style = EInkTheme.typography.value, color = EInkTheme.colors.content)
    }
}

/**
 * [text] on one line in [style], shrunk in 4 sp steps (no smaller than [minFontSize]) until it fits the width. Text
 * that is still too wide at [minFontSize] wraps rather than being cut off.
 */
@Composable
private fun FitLine(text: String, style: TextStyle, minFontSize: TextUnit, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val fitted = remember(text, style, minFontSize, width, measurer) { fitOneLine(measurer, text, style, minFontSize, width) }
        Text(text = text, style = fitted, color = EInkTheme.colors.content)
    }
}

private fun fitOneLine(measurer: TextMeasurer, text: String, style: TextStyle, minFontSize: TextUnit, width: Int): TextStyle {
    val lineRatio = if (style.lineHeight.isSp && style.fontSize.isSp) style.lineHeight.value / style.fontSize.value else null
    fun sized(size: Float) = style.copy(
        fontSize = size.sp,
        lineHeight = lineRatio?.let { (size * it).sp } ?: style.lineHeight,
    )
    var size = style.fontSize.value
    while (size > minFontSize.value) {
        val candidate = sized(size)
        if (measurer.measure(text, candidate, softWrap = false, maxLines = 1).size.width <= width) return candidate
        size -= FIT_STEP_SP
    }
    return sized(minFontSize.value)
}

private const val PIN_SCALE = 2f / 3f
private const val FIT_STEP_SP = 4f
