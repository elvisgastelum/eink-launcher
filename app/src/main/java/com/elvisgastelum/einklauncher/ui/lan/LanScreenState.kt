package com.elvisgastelum.einklauncher.ui.lan

import com.elvisgastelum.einklauncher.lan.LanNameStatus
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.lan.LanStopReason
import com.elvisgastelum.einklauncher.lan.WifiState

/** What the LAN sharing screen shows (screens 21, 22, 24 and 28). */
sealed interface LanScreenState {
    /** 21: All files access is off. */
    data object NeedsAccess : LanScreenState

    /**
     * Local network access (Android 17 and later) was refused, so sharing cannot start until it is allowed in
     * Android's settings.
     */
    data object LocalNetworkRefused : LanScreenState

    /**
     * 22: on Wi-Fi and not sharing. [wifiName] is null when Android hides it; [reason] says why sharing last stopped.
     * [localHost] is the `<name>.local` sharing will announce, or null until the stored name is read.
     * [needsLocalNetwork] is true while local network access is not allowed yet: Start sharing asks for it first.
     */
    data class Ready(
        val wifiName: String?,
        val reason: LanStopReason?,
        val busy: Boolean,
        val localHost: String? = null,
        val needsLocalNetwork: Boolean = false,
    ) : LanScreenState

    /**
     * 28: sharing on [address] (with the port unless it is 80) with [pin]. [address] is `http://<name>.local` while
     * the name is announced, with the IP address as [otherAddress]; otherwise it is the IP address, and [nameNote]
     * says why the name does not work.
     */
    data class Sharing(
        val address: String,
        val pin: String,
        val busy: Boolean,
        val otherAddress: String? = null,
        val nameNote: String? = null,
    ) : LanScreenState

    /** 24: not on Wi-Fi. [reason] says why sharing last stopped. */
    data class NoWifi(val reason: LanStopReason?) : LanScreenState
}

/**
 * The screen for the current inputs. Access comes first: without it nothing may be shared. A running server always
 * shows its address and PIN (the controller stops it when its Wi-Fi goes), then a refused local network access
 * ([localNetworkRefused]: only Android's settings can allow it now), then no Wi-Fi, then ready. [localHost] is the
 * stored `<name>.local`, which Ready shows; [needsLocalNetwork] is whether Ready says why Start sharing will ask for
 * local network access.
 */
fun lanScreenState(
    hasAccess: Boolean,
    wifi: WifiState?,
    server: LanServerState,
    reason: LanStopReason?,
    busy: Boolean,
    localHost: String? = null,
    needsLocalNetwork: Boolean = false,
    localNetworkRefused: Boolean = false,
): LanScreenState = when {
    !hasAccess -> LanScreenState.NeedsAccess
    server is LanServerState.Running -> sharing(server, busy)
    localNetworkRefused -> LanScreenState.LocalNetworkRefused
    wifi == null -> LanScreenState.NoWifi(reason)
    else -> LanScreenState.Ready(wifi.name, reason, busy, localHost, needsLocalNetwork)
}

private fun sharing(server: LanServerState.Running, busy: Boolean): LanScreenState.Sharing {
    val localAddress = server.localAddress
    return if (localAddress != null) {
        LanScreenState.Sharing(localAddress, server.pin, busy, otherAddress = server.address)
    } else {
        LanScreenState.Sharing(server.address, server.pin, busy, nameNote = server.nameNote())
    }
}

/** Why the `.local` name does not lead to the phone, or null when it does or none was tried. */
private fun LanServerState.Running.nameNote(): String? {
    val name = localHost ?: return null
    return when (nameStatus) {
        LanNameStatus.Announced -> null
        LanNameStatus.InUse -> "Another device on this Wi-Fi already uses $name. You can change the name in Settings."
        LanNameStatus.Unavailable -> "The phone could not announce $name on this Wi-Fi."
    }
}

/** The line that says why sharing stopped. */
fun LanStopReason.message(): String = when (this) {
    LanStopReason.WifiLost -> "Sharing stopped because the phone left Wi-Fi."
    LanStopReason.WifiChanged -> "Sharing stopped because the phone moved to another Wi-Fi network."
    LanStopReason.Idle -> "Sharing stopped after 30 minutes with no computer connected."
    LanStopReason.PortUnavailable -> "Sharing could not start because no port was free. Try again."
    LanStopReason.ServerError -> "Sharing stopped after an error. Try again."
    LanStopReason.TooManyWrongPins -> "Sharing stopped after too many wrong PINs. Start again for a new PIN."
}

/** The PIN in two groups of three ("482 913"), joined by a no-break space so the groups never part. */
fun groupedPin(pin: String): String = if (pin.length == 6) pin.substring(0, 3) + ' ' + pin.substring(3) else pin

/** What TalkBack says for the PIN: one digit at a time ("PIN 4 8 2 9 1 3"). */
fun spokenPin(pin: String): String = "PIN " + pin.toList().joinToString(" ")
