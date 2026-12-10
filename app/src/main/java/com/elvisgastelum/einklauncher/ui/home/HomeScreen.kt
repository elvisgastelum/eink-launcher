package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.clock.HomeClock
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the home screen root. */
const val HOME_SCREEN_TAG = "home_screen"

/**
 * Home: the clock, then the favorites as text rows. Swiping up anywhere opens the app list, a long press on
 * empty space calls [onOpenSettings], and double tap and sideways swipes run the saved bindings.
 * [favorites] are already resolved (see [resolveFavorites]).
 */
@Composable
fun HomeScreen(
    favorites: List<AppEntry>,
    settings: LauncherSettings,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onSwipeUp: () -> Unit,
    onOpenSettings: () -> Unit,
    onClockMinute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The swipe area covers the whole screen, including the inset padding.
    Column(
        modifier
            .fillMaxSize()
            .testTag(HOME_SCREEN_TAG)
            .launcherGestures(onNextPage = onSwipeUp, onLongPress = onOpenSettings)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        HomeClock(
            clockFormat = settings.clockFormat,
            showDate = settings.showDate,
            onMinuteChange = onClockMinute,
        )
        Spacer(Modifier.height(EInkTheme.spacing.L))
        if (favorites.isEmpty()) {
            Text(
                text = "Swipe up for all apps",
                style = EInkTheme.typography.body,
                color = EInkTheme.colors.secondaryContent,
            )
        }
        favorites.forEach { app ->
            AppRow(
                label = app.label,
                onClick = { onLaunch(app) },
                onLongClick = { onLongPress(app) },
            )
        }
    }
}
