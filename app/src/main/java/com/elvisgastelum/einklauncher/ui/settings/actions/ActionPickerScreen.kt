package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.settings.SettingsPagedLayout
import com.elvisgastelum.einklauncher.ui.permissions.OptInService
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import com.elvisgastelum.einklauncher.ui.settings.settingsPages

/** Test tag of the action picker root. */
const val ACTION_PICKER_SCREEN_TAG = "action_picker_screen"

/**
 * Pages [PICKER_ACTIONS] under [title] with page dots and no scrolling; the [current] action's row is selected
 * (underlined), "Open app" reads "Open app · <app>" when it is current, and an action that needs the
 * accessibility service says so in a note under it. Tapping an action calls [onPick]; "Open app" shows the
 * app picker in place instead, and its pick calls [onPick] with the OpenApp action. Back (the exit row or the
 * system) leaves the app picker first and then calls [onBack]. [apps] resolves app names.
 */
@Composable
fun ActionPickerScreen(
    title: String,
    current: LauncherAction,
    apps: List<AppEntry>,
    onPick: (LauncherAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showingApps by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = showingApps) { showingApps = false }
    if (showingApps) {
        AppPickerScreen(
            title = "Open app",
            apps = apps,
            onPick = { onPick(LauncherAction.OpenApp(it.key)) },
            onBack = { showingApps = false },
            modifier = modifier,
        )
        return
    }

    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }

    val measurer = rememberTextMeasurer()
    val rowHeightPx = settingsRowHeightPx()
    val labels = PICKER_ACTIONS.map { action ->
        if (action == null) {
            (current as? LauncherAction.OpenApp)?.let { "Open app \u00B7 ${it.displayName(apps)}" } ?: "Open app"
        } else {
            action.displayName(apps)
        }
    }
    val notes = PICKER_ACTIONS.map { action ->
        if (action?.requiredService == OptInService.ACCESSIBILITY) "Needs the accessibility service" else null
    }
    val heights = labels.indices.map { pickerRowHeightPx(measurer, labels[it], notes[it], areaWidthPx) }
    val pages = settingsPages(heights, areaHeightPx)
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val currentPage = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(currentPage) { emptyList() } else emptyList()

    SettingsPagedLayout(
        title = title,
        exitLabel = "Back",
        onExit = onBack,
        pageCount = pageCount,
        currentPage = currentPage,
        onPageChange = { page = it },
        onAreaSizeChanged = {
            areaHeightPx = it.height
            areaWidthPx = it.width
        },
        modifier = modifier.testTag(ACTION_PICKER_SCREEN_TAG),
    ) { _ ->
        visible.forEach { index ->
            val action = PICKER_ACTIONS[index]
            PickerRow(
                label = labels[index],
                onClick = { if (action == null) showingApps = true else onPick(action) },
                selected = if (action == null) current is LauncherAction.OpenApp else action == current,
                note = notes[index],
            )
        }
    }
}
