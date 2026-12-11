package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.settings.SettingsPagedLayout
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsWrappedRow
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import com.elvisgastelum.einklauncher.ui.settings.settingsPages
import com.elvisgastelum.einklauncher.ui.settings.settingsWrappedRowHeightPx

/** Test tag of the app picker root. */
const val APP_PICKER_SCREEN_TAG = "app_picker_screen"

/**
 * Pages the visible (not hidden) [apps] by label, case-insensitive, with page dots and no scrolling.
 * Tapping an app calls [onPick]; [onBack] leaves the picker. Shows "No apps." when there is none.
 */
@Composable
fun AppPickerScreen(
    title: String,
    apps: List<AppEntry>,
    onPick: (AppEntry) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }

    val measurer = rememberTextMeasurer()
    val rowHeightPx = settingsRowHeightPx()
    val items = remember(apps) {
        apps.filterNot { it.isHidden }.sortedWith(compareBy({ it.label.lowercase() }, { it.key.serialized }))
    }
    val heights = items.map { settingsWrappedRowHeightPx(measurer, it.label, areaWidthPx) }
    val pages = settingsPages(heights, areaHeightPx)
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() }.map { items[it] } else emptyList()

    SettingsPagedLayout(
        title = title,
        exitLabel = "Back",
        onExit = onBack,
        pageCount = pageCount,
        currentPage = current,
        onPageChange = { page = it },
        onAreaSizeChanged = {
            areaHeightPx = it.height
            areaWidthPx = it.width
        },
        modifier = modifier.testTag(APP_PICKER_SCREEN_TAG),
        status = { if (items.isEmpty()) SettingsStatus("No apps.") },
    ) { _ ->
        visible.forEach { app -> SettingsWrappedRow(app.label, onClick = { onPick(app) }) }
    }
}
