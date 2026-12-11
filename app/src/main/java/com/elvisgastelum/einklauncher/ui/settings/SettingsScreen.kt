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

/** Test tag of the settings main list. */
const val SETTINGS_SCREEN_TAG = "settings_screen"

/** Test tag of a section's sub-screen, which lists that section's rows. */
const val SETTINGS_SECTION_SCREEN_TAG = "settings_section_screen"

/**
 * The settings main list, titled "Settings": one row per section header, in the order the headers first appear in
 * [sections], each opening that header's sub-screen through [onOpenSection]; a section without a header puts its own
 * rows here instead, opening its sub-pages through [onOpenSubPage] with its section id and page key. [onClose] leaves
 * settings. [page] and [onPageChange] hold the current page, owned by the caller so it survives the screens opened from
 * here. [apps] (empty by default) lets a row name an app in its value. Needs a [PopUpHost] above it.
 */
@Composable
fun SettingsScreen(
    repository: SettingsRepository,
    settings: LauncherSettings,
    page: Int,
    onPageChange: (Int) -> Unit,
    onClose: () -> Unit,
    sections: List<SettingsSection>,
    onOpenSection: (header: String) -> Unit,
    onOpenSubPage: (sectionId: String, page: String) -> Unit,
    modifier: Modifier = Modifier,
    apps: List<AppEntry> = emptyList(),
) {
    val scope = rememberCoroutineScope()
    val listed = mutableSetOf<String>()
    val rows = sections.flatMap { section ->
        val header = section.header
        when {
            header == null -> section.rows(
                SettingsSectionScope(repository, settings, scope, apps) { onOpenSubPage(section.id, it) },
            )
            listed.add(header) -> listOf(SettingRow.Item(header) { onOpenSection(header) })
            else -> emptyList()
        }
    }
    SettingsRowsScreen(
        title = "Settings",
        exitLabel = "Close",
        onExit = onClose,
        rows = rows,
        page = page,
        onPageChange = onPageChange,
        modifier = modifier.testTag(SETTINGS_SCREEN_TAG),
    )
}

/**
 * The sub-screen of the section [header], titled [header]: the rows of every section in [sections] with that header, in
 * section order. A row opening a sub-page calls [onOpenSubPage] with its section id and page key; the screen's Back
 * action calls [onBack]. [page] and [onPageChange] hold the current page, owned by the caller so it survives the
 * sub-pages opened from here. [apps] (empty by default) lets a row name an app in its value. Needs a [PopUpHost] above it.
 */
@Composable
fun SettingsSectionScreen(
    header: String,
    repository: SettingsRepository,
    settings: LauncherSettings,
    page: Int,
    onPageChange: (Int) -> Unit,
    onBack: () -> Unit,
    sections: List<SettingsSection>,
    onOpenSubPage: (sectionId: String, page: String) -> Unit,
    modifier: Modifier = Modifier,
    apps: List<AppEntry> = emptyList(),
) {
    val scope = rememberCoroutineScope()
    val rows = sections.filter { it.header == header }.flatMap { section ->
        section.rows(SettingsSectionScope(repository, settings, scope, apps) { onOpenSubPage(section.id, it) })
    }
    SettingsRowsScreen(
        title = header,
        exitLabel = "Back",
        onExit = onBack,
        rows = rows,
        page = page,
        onPageChange = onPageChange,
        modifier = modifier.testTag(SETTINGS_SECTION_SCREEN_TAG),
    )
}

/**
 * A paged list of settings [rows] under [title], with the [exitLabel] action calling [onExit]. Tapping a row switches an
 * On/Off setting, opens a screen, or opens a choice pop-up, and the chosen value is applied immediately and persisted.
 * Paged by swipe and page dots, no scrolling and no animations; every text wraps over as many lines as the width needs.
 */
@Composable
private fun SettingsRowsScreen(
    title: String,
    exitLabel: String,
    onExit: () -> Unit,
    rows: List<SettingRow>,
    page: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier,
) {
    val popUps = LocalPopUps.current
    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }
    val measurer = rememberTextMeasurer()
    // One single-line settings row: the least area worth showing rows in.
    val rowHeightPx = settingsRowHeightPx()

    val heights = rows.map { row ->
        when (row) {
            is SettingRow.Item -> settingsNameValueRowHeightPx(measurer, row.name, row.value, areaWidthPx)
            is SettingRow.Choice ->
                settingsNameValueRowHeightPx(measurer, row.name, row.options[row.current], areaWidthPx)
            is SettingRow.Stepper -> settingsStepperRowHeightPx(measurer, row.name, row.value, areaWidthPx)
            is SettingRow.Note -> settingsNoteRowHeightPx(measurer, row.text, areaWidthPx)
        }
    }
    val pages = settingsPages(heights, areaHeightPx).map { page -> page.map { rows[it] } }
    // An area shorter than one row (also the first, unmeasured frame) shows no rows and no paging,
    // rather than overflowing onto the controls or offering pages of nothing.
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() } else emptyList()

    SettingsPagedLayout(
        title = title,
        exitLabel = exitLabel,
        onExit = onExit,
        pageCount = pageCount,
        currentPage = current,
        onPageChange = onPageChange,
        onAreaSizeChanged = {
            areaHeightPx = it.height
            areaWidthPx = it.width
        },
        modifier = modifier,
    ) { _ ->
        visible.forEach { row ->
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
