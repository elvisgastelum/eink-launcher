package com.elvisgastelum.einklauncher.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingRow
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSection
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSectionScope
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the settings root. */
const val SETTINGS_SCREEN_TAG = "settings_screen"

/**
 * Every launcher setting, written through [repository]. [settings] is the current value (for labels);
 * tapping a row cycles the latest stored value to the next one, applies it immediately and persists it.
 * [page] and [onPageChange] hold the current page, owned by the caller so it survives sub-screens. [onClose] goes back
 * to the list. The rows come from [sections], in order; a row opening a sub-page calls [onOpenSubPage] with its
 * section id and page key. Paged, no scrolling and no
 * animations.
 */
@Composable
fun SettingsScreen(
    repository: SettingsRepository,
    settings: LauncherSettings,
    page: Int,
    onPageChange: (Int) -> Unit,
    onClose: () -> Unit,
    sections: List<SettingsSection>,
    onOpenSubPage: (sectionId: String, page: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }
    val measurer = rememberTextMeasurer()
    // One single-line row (AppRow height), for the stepper's "-" and "+" line.
    val rowHeightPx = settingsRowHeightPx()

    val rowModels = sections.flatMap { section ->
        val sectionScope = SettingsSectionScope(
            repository = repository,
            settings = settings,
            scope = scope,
            openSubPage = { onOpenSubPage(section.id, it) },
        )
        section.rows(sectionScope)
    }

    // Each row wraps its label over as many lines as the width needs; the stepper adds its "-" "+" line.
    val heights = rowModels.map { row ->
        when (row) {
            is SettingRow.Item -> settingsWrappedRowHeightPx(measurer, row.label, areaWidthPx)
            is SettingRow.Stepper -> settingsWrappedRowHeightPx(measurer, row.label, areaWidthPx) + rowHeightPx
        }
    }
    val pages = settingsPages(heights, areaHeightPx).map { page -> page.map { rowModels[it] } }
    // An area shorter than one row (also the first, unmeasured frame) shows no rows and no paging,
    // rather than overflowing onto the controls or offering pages of nothing.
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() } else emptyList()

    Column(
        modifier
            .fillMaxSize()
            .testTag(SETTINGS_SCREEN_TAG)
            .launcherGestures()
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        SettingsTitle("Settings")
        // Exits first, so a squeezed Column never takes their height.
        SettingsHeader(pageCount, current, onPageChange = onPageChange, exitLabel = "Close", onExit = onClose)
        if (pageCount > 1) SettingsStatus(Paging.indicatorText(current, pageCount))

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged {
                    areaHeightPx = it.height
                    areaWidthPx = it.width
                },
        ) {
            Column {
                visible.forEach { row ->
                    when (row) {
                        is SettingRow.Item -> SettingsWrappedRow(label = row.label, onClick = row.onClick)
                        is SettingRow.Stepper -> {
                            SettingsWrappedRow(label = row.label, onClick = null)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                AppRow(label = "-", onClick = row.onMinus, modifier = Modifier.weight(1f))
                                AppRow(label = "+", onClick = row.onPlus, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
