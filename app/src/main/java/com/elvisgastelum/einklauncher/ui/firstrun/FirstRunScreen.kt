package com.elvisgastelum.einklauncher.ui.firstrun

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
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the first-run root. */
const val FIRST_RUN_SCREEN_TAG = "first_run_screen"

/**
 * Stub, filled by MVP-21: shown instead of every other screen while `firstRunDone` is false.
 * Choices are written through [repository]; [apps] are the visible apps, e.g. to pick favorites; [onDone] marks first run done, after which navigation
 * shows home. Until then it is a single "Start" row, so the launcher is never a dead end.
 */
@Composable
fun FirstRunScreen(
    repository: SettingsRepository,
    apps: List<AppEntry>,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .testTag(FIRST_RUN_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        AppRow(label = "Start", onClick = onDone)
    }
}
