package com.elvisgastelum.einklauncher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.LocalPopUps
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingRow
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSection
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSectionScope

/** Test tag of the settings root. */
const val SETTINGS_SCREEN_TAG = "settings_screen"

/** One drawn line of the list: a [row], with the [header] of its group above it when it is the group's first. */
private data class SettingsLine(val header: String?, val row: SettingRow)

/**
 * Every launcher setting, written through [repository]. [settings] is the current value (for labels); tapping a row
 * switches an On/Off setting, opens a sub-page, or opens a choice pop-up, and the chosen value is applied immediately
 * and persisted. [page] and [onPageChange] hold the current page, owned by the caller so it survives sub-screens.
 * [onClose] goes back to the list. The rows come from [sections], in order, each group under its uppercase header; a
 * header always shares a page with its first row. A row opening a sub-page calls [onOpenSubPage] with its section id
 * and page key. [apps] (empty by default) lets a row name an app in its value. Paged by swipe and page dots, no
 * scrolling and no animations. Needs a [PopUpHost] above it.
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
    apps: List<AppEntry> = emptyList(),
) {
    val scope = rememberCoroutineScope()
    val popUps = LocalPopUps.current
    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }
    val measurer = rememberTextMeasurer()
    // One single-line row (AppRow height): the least area worth showing rows in.
    val rowHeightPx = settingsRowHeightPx()

    // A group's header rides with its section's first row, unless the previous section with rows had the same header.
    var previousHeader: String? = null
    val lines = sections.flatMap { section ->
        val sectionScope = SettingsSectionScope(
            repository = repository,
            settings = settings,
            scope = scope,
            apps = apps,
            openSubPage = { onOpenSubPage(section.id, it) },
        )
        val rows = section.rows(sectionScope)
        val header = section.header.takeIf { rows.isNotEmpty() && it != previousHeader }
        if (rows.isNotEmpty()) previousHeader = section.header
        rows.mapIndexed { index, row -> SettingsLine(header.takeIf { index == 0 }, row) }
    }

    // Each line is its header (if any) plus its row, every text wrapped over as many lines as the width needs.
    val heights = lines.map { (header, row) ->
        val headerHeight = if (header != null) settingsHeaderHeightPx(measurer, header, areaWidthPx) else 0
        headerHeight + when (row) {
            is SettingRow.Item -> settingsNameValueRowHeightPx(measurer, row.name, row.value, areaWidthPx)
            is SettingRow.Choice ->
                settingsNameValueRowHeightPx(measurer, row.name, row.options[row.current], areaWidthPx)
            is SettingRow.Stepper -> settingsStepperRowHeightPx(measurer, row.name, row.value, areaWidthPx)
            is SettingRow.Note -> settingsNoteRowHeightPx(measurer, row.text, areaWidthPx)
        }
    }
    val pages = settingsPages(heights, areaHeightPx).map { page -> page.map { lines[it] } }
    // An area shorter than one row (also the first, unmeasured frame) shows no rows and no paging,
    // rather than overflowing onto the controls or offering pages of nothing.
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() } else emptyList()

    SettingsPagedLayout(
        title = "Settings",
        exitLabel = "Close",
        onExit = onClose,
        pageCount = pageCount,
        currentPage = current,
        onPageChange = onPageChange,
        onAreaSizeChanged = {
            areaHeightPx = it.height
            areaWidthPx = it.width
        },
        modifier = modifier.testTag(SETTINGS_SCREEN_TAG),
    ) { _ ->
        visible.forEach { (header, row) ->
            if (header != null) SettingsHeader(header)
            when (row) {
                is SettingRow.Item -> SettingsNameValueRow(row.name, row.value, row.onClick)
                is SettingRow.Choice -> SettingsNameValueRow(
                    name = row.name,
                    value = row.options[row.current],
                    onClick = { popUps.showChoice(row.name, row.options, row.current, row.onChoose) },
                )
                is SettingRow.Stepper -> SettingsStepperRow(row.name, row.value, row.onMinus, row.onPlus)
                is SettingRow.Note -> SettingsNoteRow(row.text)
            }
        }
    }
}
