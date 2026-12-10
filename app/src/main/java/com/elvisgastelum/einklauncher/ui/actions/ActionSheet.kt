package com.elvisgastelum.einklauncher.ui.actions

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.components.Overlay
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the action sheet. */
const val ACTION_SHEET_TAG = "action_sheet"

/**
 * Stub, filled by MVP-22: the long-press actions for [target] (favorite, reorder, rename, hide,
 * app info, uninstall), written through [repository]. Visible while [target] is not null;
 * [onDismiss] closes it (scrim tap and Back do the same). [isFavorite] tells which favorite
 * actions apply. Until then it only shows the app's name.
 */
@Composable
fun ActionSheet(
    target: AppEntry?,
    isFavorite: Boolean,
    repository: SettingsRepository,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Overlay(
        visible = target != null,
        onDismissRequest = onDismiss,
        modifier = modifier.testTag(ACTION_SHEET_TAG),
        dismissLabel = "Close",
    ) {
        Text(text = target?.label.orEmpty(), style = EInkTheme.typography.title)
    }
}
