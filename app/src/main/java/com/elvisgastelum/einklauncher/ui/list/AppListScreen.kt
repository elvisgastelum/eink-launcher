package com.elvisgastelum.einklauncher.ui.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the app list root. */
const val APP_LIST_SCREEN_TAG = "app_list_screen"

/**
 * Stub, filled by MVP-19: the paged A-Z list with search. [apps] are the visible (not hidden)
 * apps, sorted; [settings] carries the paging options (e.g. `invertTapZones`). Call [onPageFlip] once per page turn (the refresh controller counts it), and
 * [onOpenSettings] from the list's settings entry. Back and Home are handled by navigation.
 *
 * Until then it shows every app as a plain row plus a "Settings" row, without paging.
 */
@Composable
fun AppListScreen(
    apps: List<AppEntry>,
    settings: LauncherSettings,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onPageFlip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .testTag(APP_LIST_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        AppRow(label = "Settings", onClick = onOpenSettings)
        apps.forEach { app ->
            AppRow(label = app.label, onClick = { onLaunch(app) }, onLongClick = { onLongPress(app) })
        }
    }
}
