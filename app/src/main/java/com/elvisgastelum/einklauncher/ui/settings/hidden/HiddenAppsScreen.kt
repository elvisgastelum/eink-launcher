package com.elvisgastelum.einklauncher.ui.settings.hidden

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.settings.SettingsDisabledRow
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsTitle
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsEntryLabel
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.launch

/** Test tag of the Hidden apps root. */
const val HIDDEN_APPS_SCREEN_TAG = "hidden_apps_screen"

/**
 * Opens from a row of the settings screen; [onBack] returns to it. [apps] is every app, hidden ones included, for their labels.
 * Lists [repository].hiddenApps by label, each with an Unhide text button (setHidden(key, false)): the app returns
 * to the list and search, never to favorites. This is the only place hidden apps are reachable. A hidden key whose
 * app is gone stays listed as "(not installed)" so it can be unhidden. Paged, no scrolling and no animations.
 */
@Composable
fun HiddenAppsScreen(
    repository: SettingsRepository,
    apps: List<AppEntry>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // Null while the first read is still loading: no rows and no empty text yet.
    val hidden by repository.hiddenApps.collectAsState(initial = null)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var areaHeightPx by remember { mutableIntStateOf(0) }

    val rowHeightPx = settingsRowHeightPx()
    val itemsPerPage = Paging.rowsPerPage(areaHeightPx, rowHeightPx)
    val items = remember(hidden, apps) {
        hidden.orEmpty()
            .map { it to settingsEntryLabel(it, apps) }
            .sortedWith(compareBy({ it.second.lowercase() }, { it.first.serialized }))
    }
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, (items.size + itemsPerPage - 1) / itemsPerPage) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) items.drop(current * itemsPerPage).take(itemsPerPage) else emptyList()

    Column(
        modifier
            .fillMaxSize()
            .testTag(HIDDEN_APPS_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        SettingsTitle("Hidden apps")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (pageCount > 1) {
                if (current > 0) {
                    AppRow(label = "Previous", onClick = { page = current - 1 }, modifier = Modifier.weight(1f))
                } else {
                    SettingsDisabledRow("Previous", Modifier.weight(1f))
                }
                if (current < pageCount - 1) {
                    AppRow(label = "Next", onClick = { page = current + 1 }, modifier = Modifier.weight(1f))
                } else {
                    SettingsDisabledRow("Next", Modifier.weight(1f))
                }
            }
            AppRow(label = "Back", onClick = onBack, modifier = Modifier.weight(1f))
        }
        if (pageCount > 1) SettingsStatus(Paging.indicatorText(current, pageCount))
        if (hidden != null && items.isEmpty()) SettingsStatus("No hidden apps.")

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { areaHeightPx = it.height },
        ) {
            Column {
                visible.forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        SettingsDisabledRow(label, Modifier.weight(1f))
                        AppRow(
                            label = "Unhide",
                            onClick = { scope.launch { repository.setHidden(key, false) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
