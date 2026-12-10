package com.elvisgastelum.einklauncher.ui.settings.favorites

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

/** Test tag of the Favorites order root. */
const val FAVORITES_ORDER_SCREEN_TAG = "favorites_order_screen"

/**
 * Stub, filled by MVP-25. Opens from a row of the settings screen; [onBack] returns to it.
 * [apps] is every app, hidden ones included, for their labels; it will use [repository].favorites with moveFavoriteUp, moveFavoriteDown and removeFavorite.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun FavoritesOrderScreen(
    repository: SettingsRepository,
    apps: List<AppEntry>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .testTag(FAVORITES_ORDER_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        SettingsTitle("Favorites order")
        AppRow(label = "Back", onClick = onBack)
    }
}
