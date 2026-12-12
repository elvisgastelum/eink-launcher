package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.elvisgastelum.einklauncher.data.settings.LanName
import com.elvisgastelum.einklauncher.lan.LanServerState
import com.elvisgastelum.einklauncher.ui.lan.LanSharingRoute
import com.elvisgastelum.einklauncher.ui.lan.rememberLanSharingDeps

/**
 * LAN sharing: a row that opens its screen (it reads On while sharing runs, which goes on after that screen closes,
 * and Off once it stops), the Name a computer opens (`<name>.local`, edited on its own page) and the All files access
 * state, which opens Android's own page where the switch is.
 */
val lanSection = SettingsSection(
    id = "lan",
    header = "LAN sharing",
    rows = {
        val deps = rememberLanSharingDeps()
        val accessOn = rememberAllFilesAccess()
        val server by deps.controller.serverState.collectAsState()
        listOf(
            SettingRow.Item("LAN sharing", if (server is LanServerState.Running) "On" else "Off") { openSubPage("sharing") },
            SettingRow.Item("Name", settings.lanName + LanName.SUFFIX) { openSubPage("name") },
            SettingRow.Item("All files access", if (accessOn) "On" else "Off") { deps.openAllFilesAccess() },
        )
    },
    subPages = mapOf(
        "sharing" to { LanSharingRoute(onBack = onBack, modifier = modifier) },
        "name" to { LanNameEditor(repository, settings, onBack, modifier) },
    ),
)

/** Whether this app has All files access; read again on every resume. */
@Composable
private fun rememberAllFilesAccess(): Boolean {
    val deps = rememberLanSharingDeps()
    val lifecycleOwner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(deps.hasAllFilesAccess()) }
    DisposableEffect(lifecycleOwner, deps) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = deps.hasAllFilesAccess()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return enabled
}
