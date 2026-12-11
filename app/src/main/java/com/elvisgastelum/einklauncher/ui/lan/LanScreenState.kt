package com.elvisgastelum.einklauncher.ui.lan

import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.lan.LanStopReason
import com.elvisgastelum.einklauncher.lan.WifiState

/** What the LAN sharing screen shows (screens 21 to 24). */
sealed interface LanScreenState {
    /** 21: All files access is off. */
    data object NeedsAccess : LanScreenState

    /** 22: on Wi-Fi and not sharing. [wifiName] is null when Android hides it; [reason] says why sharing last stopped. */
    data class Ready(val wifiName: String?, val reason: LanStopReason?, val busy: Boolean) : LanScreenState

    /** 23: sharing on [address] (with the port unless it is 80) with [pin]. */
    data class Sharing(val address: String, val pin: String, val busy: Boolean) : LanScreenState

    /** 24: not on Wi-Fi. [reason] says why sharing last stopped. */
    data class NoWifi(val reason: LanStopReason?) : LanScreenState
}

/**
 * The screen for the current inputs. Access comes first: without it nothing may be shared. A running server always
 * shows its address and PIN (the controller stops it when its Wi-Fi goes), then no Wi-Fi, then ready.
 */
fun lanScreenState(
    hasAccess: Boolean,
    wifi: WifiState?,
    server: LanServerState,
    reason: LanStopReason?,
    busy: Boolean,
): LanScreenState = when {
    !hasAccess -> LanScreenState.NeedsAccess
    server is LanServerState.Running -> LanScreenState.Sharing(server.address, server.pin, busy)
    wifi == null -> LanScreenState.NoWifi(reason)
    else -> LanScreenState.Ready(wifi.name, reason, busy)
}

/** The line that says why sharing stopped. */
fun LanStopReason.message(): String = when (this) {
    LanStopReason.WifiLost -> "Sharing stopped because the phone left Wi-Fi."
    LanStopReason.WifiChanged -> "Sharing stopped because the phone moved to another Wi-Fi network."
    LanStopReason.LeftScreen -> "Sharing stopped when the launcher left this screen."
    LanStopReason.PortUnavailable -> "Sharing could not start because no port was free. Try again."
    LanStopReason.ServerError -> "Sharing stopped after an error. Try again."
    LanStopReason.TooManyWrongPins -> "Sharing stopped after too many wrong PINs. Start again for a new PIN."
}

/** The PIN in two groups of three ("482 913"), joined by a no-break space so the groups never part. */
fun groupedPin(pin: String): String = if (pin.length == 6) pin.substring(0, 3) + ' ' + pin.substring(3) else pin

/** What TalkBack says for the PIN: one digit at a time ("PIN 4 8 2 9 1 3"). */
fun spokenPin(pin: String): String = "PIN " + pin.toList().joinToString(" ")
