package com.elvisgastelum.einklauncher.ui.settings.hidden

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.settings.SettingsPagedLayout
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsWrappedRow
import com.elvisgastelum.einklauncher.ui.settings.settingsPages
import com.elvisgastelum.einklauncher.ui.settings.settingsTextActionWidthPx
import com.elvisgastelum.einklauncher.ui.settings.settingsWrappedRowHeightPx
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsEntryLabel
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import kotlinx.coroutines.launch

/** Test tag of the Hidden apps root. */
const val HIDDEN_APPS_SCREEN_TAG = "hidden_apps_screen"

/**
 * Opens from a row of the settings screen; [onBack] returns to it. [apps] is every app, hidden ones included, for their labels.
 * Lists [repository].hiddenApps by label, each with an Unhide text button (setHidden(key, false)): the app returns
 * to the list and search, never to favorites. This is the only place hidden apps are reachable. A hidden key whose
 * app is gone stays listed as "(not installed)" so it can be unhidden. Paged by swipe and page dots, no scrolling and no animations.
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
    var areaWidthPx by remember { mutableIntStateOf(0) }

    val measurer = rememberTextMeasurer()
    val rowHeightPx = settingsRowHeightPx()
    val items = remember(hidden, apps) {
        hidden.orEmpty()
            .map { it to settingsEntryLabel(it, apps) }
            .sortedWith(compareBy({ it.second.lowercase() }, { it.first.serialized }))
    }
    // The label wraps in the width left of the Unhide action.
    val labelWidthPx = areaWidthPx - settingsTextActionWidthPx(measurer, "Unhide")
    // Height of the Unhide TextAction: the touch target, or its one-line action text when that is taller.
    val unhideHeightPx = with(LocalDensity.current) {
        maxOf(
            EInkTheme.sizes.MinTouchTarget.roundToPx(),
            measurer.measure("UNHIDE", EInkTheme.typography.action, maxLines = 1, softWrap = false, density = this).size.height,
        )
    }
    // Beside Unhide while the label fits one line; a longer label takes the full width and Unhide drops under it,
    // so the name is never cut and never squeezed into a narrow column.
    val density = LocalDensity.current
    val titleStyle = EInkTheme.typography.title
    val stacked = items.map { (_, label) ->
        measurer.measure(
            text = label,
            style = titleStyle,
            constraints = Constraints(maxWidth = labelWidthPx.coerceAtLeast(0)),
            density = density,
        ).lineCount > 1
    }
    val heights = items.mapIndexed { i, (_, label) ->
        if (stacked[i]) settingsWrappedRowHeightPx(measurer, label, areaWidthPx) + unhideHeightPx
        else settingsWrappedRowHeightPx(measurer, label, labelWidthPx)
    }
    val pages = settingsPages(heights, areaHeightPx)
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() }.map { it to items[it] } else emptyList()

    SettingsPagedLayout(
        title = "Hidden apps",
        exitLabel = "Back",
        onExit = onBack,
        pageCount = pageCount,
        currentPage = current,
        onPageChange = { page = it },
        onAreaSizeChanged = {
            areaHeightPx = it.height
            areaWidthPx = it.width
        },
        modifier = modifier.testTag(HIDDEN_APPS_SCREEN_TAG),
        status = { if (hidden != null && items.isEmpty()) SettingsStatus("No hidden apps.") },
    ) { _ ->
        visible.forEach { (index, item) ->
            val (key, label) = item
            val unhide = { scope.launch { repository.setHidden(key, false) } }
            if (stacked[index]) {
                SettingsWrappedRow(label, onClick = null)
                TextAction("Unhide", onClick = { unhide() })
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SettingsWrappedRow(label, onClick = null, Modifier.weight(1f))
                    TextAction("Unhide", onClick = { unhide() })
                }
            }
        }
    }
}
