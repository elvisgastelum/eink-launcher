package com.elvisgastelum.einklauncher.ui.settings.hidden

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.settings.SettingsTitle
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the Hidden apps root. */
const val HIDDEN_APPS_SCREEN_TAG = "hidden_apps_screen"

/**
 * Stub, filled by MVP-25. Opens from a row of the settings screen; [onBack] returns to it.
 * [apps] is every app, hidden ones included; it will use [repository].hiddenApps and setHidden(key, false) to unhide.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun HiddenAppsScreen(
    repository: SettingsRepository,
    apps: List<AppEntry>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .testTag(HIDDEN_APPS_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        SettingsTitle("Hidden apps")
        AppRow(label = "Back", onClick = onBack)
    }
}
