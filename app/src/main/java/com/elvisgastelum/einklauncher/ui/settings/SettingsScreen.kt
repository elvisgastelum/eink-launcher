package com.elvisgastelum.einklauncher.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the settings root. */
const val SETTINGS_SCREEN_TAG = "settings_screen"

/**
 * Stub, filled by MVP-23: every launcher setting, written through [repository]. [settings] is the
 * current value; [apps] is the whole catalog, hidden apps included, so they can be unhidden.
 * [onClose] goes back to the list (Back does the same).
 */
@Composable
fun SettingsScreen(
    repository: SettingsRepository,
    settings: LauncherSettings,
    apps: List<AppEntry>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .testTag(SETTINGS_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        AppRow(label = "Close settings", onClick = onClose)
    }
}
