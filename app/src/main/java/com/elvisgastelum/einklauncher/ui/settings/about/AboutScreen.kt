package com.elvisgastelum.einklauncher.ui.settings.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.settings.SettingsTitle
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the About & licences root. */
const val ABOUT_SCREEN_TAG = "about_screen"

/**
 * Stub, filled by MVP-26. Opens from a row of the settings screen; [onBack] returns to it.
 * The version will come from the PackageManager through LocalContext.
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .testTag(ABOUT_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        SettingsTitle("About & licences")
        AppRow(label = "Back", onClick = onBack)
    }
}
