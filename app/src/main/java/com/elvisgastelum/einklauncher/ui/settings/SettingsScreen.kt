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
import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings.Companion.FLASH_EVERY_N_FLIPS_RANGE
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Test tag of the settings root. */
const val SETTINGS_SCREEN_TAG = "settings_screen"

/** One line of the settings list. */
private sealed interface SettingRow {
    /** A line whose tap does [onClick]; the label already carries the current value. */
    data class Item(val label: String, val onClick: () -> Unit) : SettingRow

    /** The flash-interval line: a label with "-" and "+" text buttons. */
    data class Stepper(val label: String, val onMinus: () -> Unit, val onPlus: () -> Unit) : SettingRow
}

/**
 * Every launcher setting, written through [repository]. [settings] is the current value (for labels);
 * tapping a row cycles the latest stored value to the next one, applies it immediately and persists it.
 * [page] and [onPageChange] hold the current page, owned by the caller so it survives sub-screens. [onClose] goes back
 * to the list; the three open callbacks navigate to the sub-screens. Paged, no scrolling and no
 * animations.
 */
@Composable
fun SettingsScreen(
    repository: SettingsRepository,
    settings: LauncherSettings,
    page: Int,
    onPageChange: (Int) -> Unit,
    onClose: () -> Unit,
    onOpenFavoritesOrder: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }
    val measurer = rememberTextMeasurer()
    // One single-line row (AppRow height), for the stepper's "-" and "+" line.
    val rowHeightPx = settingsRowHeightPx()

    val flashN = settings.flashEveryNFlips
    val rowModels = listOf<SettingRow>(
        SettingRow.Item("Text size: ${settings.textSize.display()}") {
            scope.launch { repository.setTextSize(repository.settings.first().textSize.next()) }
        },
        SettingRow.Item("Theme: ${settings.theme.display()}") {
            scope.launch { repository.setTheme(repository.settings.first().theme.next()) }
        },
        SettingRow.Item("Typeface: ${settings.typeface.display()}") {
            scope.launch { repository.setTypeface(repository.settings.first().typeface.next()) }
        },
        SettingRow.Item("Clock: ${settings.clockFormat.display()}") {
            scope.launch { repository.setClockFormat(repository.settings.first().clockFormat.next()) }
        },
        SettingRow.Item("Date: ${onOff(settings.showDate)}") {
            scope.launch { repository.setShowDate(!repository.settings.first().showDate) }
        },
        SettingRow.Item("Invert tap zones: ${onOff(settings.invertTapZones)}") {
            scope.launch { repository.setInvertTapZones(!repository.settings.first().invertTapZones) }
        },
        SettingRow.Item("Refresh flash: ${onOff(settings.refreshFlash)}") {
            scope.launch { repository.setRefreshFlash(!repository.settings.first().refreshFlash) }
        },
        SettingRow.Stepper(
            label = "Flash every N: $flashN" + if (settings.flashEveryNFlipsOverride == null) " (default)" else "",
            onMinus = { scope.launch { repository.setFlashEveryNFlips((repository.settings.first().flashEveryNFlips - 1).coerceIn(FLASH_EVERY_N_FLIPS_RANGE)) } },
            onPlus = { scope.launch { repository.setFlashEveryNFlips((repository.settings.first().flashEveryNFlips + 1).coerceIn(FLASH_EVERY_N_FLIPS_RANGE)) } },
        ),
        SettingRow.Item("Favorites order", onOpenFavoritesOrder),
        SettingRow.Item("Hidden apps", onOpenHiddenApps),
        SettingRow.Item("About & licences", onOpenAbout),
    )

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

private fun onOff(value: Boolean) = if (value) "On" else "Off"

private fun TextSize.display() = name

private fun ThemeMode.display() = when (this) {
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}

private fun LauncherTypeface.display() = when (this) {
    LauncherTypeface.INTER -> "Inter"
    LauncherTypeface.PUBLIC_SANS -> "Public Sans"
    LauncherTypeface.ATKINSON_HYPERLEGIBLE -> "Atkinson Hyperlegible"
    LauncherTypeface.SYSTEM -> "System"
}

private fun ClockFormat.display() = when (this) {
    ClockFormat.AUTOMATIC -> "Automatic"
    ClockFormat.H12 -> "12 h"
    ClockFormat.H24 -> "24 h"
}

/** The next value in declaration order, wrapping from the last back to the first. */
private inline fun <reified E : Enum<E>> E.next(): E = enumValues<E>().let { it[(ordinal + 1) % it.size] }
