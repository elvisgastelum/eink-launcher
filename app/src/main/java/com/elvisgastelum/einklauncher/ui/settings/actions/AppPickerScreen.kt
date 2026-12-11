package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import com.elvisgastelum.einklauncher.domain.index.LetterIndex
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.index.LetterIndexBar
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_ROWS_TAG
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsTopBar
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import com.elvisgastelum.einklauncher.ui.settings.settingsPages
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the app picker root. */
const val APP_PICKER_SCREEN_TAG = "app_picker_screen"

/** Test tag of the app picker's A-Z letter index. */
const val APP_PICKER_LETTER_INDEX_TAG = "app_picker_letter_index"

/**
 * Pages the visible (not hidden) [apps] in the order given (the catalog's A-Z, as the app list shows them), with the
 * A-Z letter index at the right (as the app
 * list has it) instead of page dots, and no scrolling. Swipe up turns to the next page, down to the previous one.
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
    var selectedLetter by remember { mutableStateOf<Char?>(null) }
    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }

    val measurer = rememberTextMeasurer()
    val rowHeightPx = settingsRowHeightPx()
    // A one-line app row: the index centres its first letter on it, as the design does.
    val oneLineRowHeight = with(LocalDensity.current) {
        pickerRowHeightPx(measurer, "Ag", note = null, widthPx = Constraints.Infinity).toDp()
    }
    val items = remember(apps) {
        // The app list's order: the catalog already sorts apps A-Z for the phone's language, so both indexes match.
        apps.filterNot { it.isHidden }
    }
    val labels = items.map { it.label }
    val heights = labels.map { pickerRowHeightPx(measurer, it, note = null, widthPx = areaWidthPx) }
    val pages = settingsPages(heights, areaHeightPx)
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() } else emptyList()

    // Rows wrap, so pages differ in size: a letter's page is the one holding its first app.
    fun pageOfLetter(letter: Char): Int? {
        val index = LetterIndex.firstIndexOf(labels, letter)
        return if (index < 0) null else pages.indexOfFirst { index in it }.takeIf { it >= 0 }
    }

    val next = { if (current < pageCount - 1) page = current + 1 }
    val previous = { if (current > 0) page = current - 1 }

    // The gestures cover the whole screen, as on every paged settings page; the letter index keeps its own touches.
    Column(
        modifier
            .fillMaxSize()
            .testTag(APP_PICKER_SCREEN_TAG)
            .launcherGestures(onNextPage = next, onPreviousPage = previous)
            .padding(start = EInkTheme.spacing.M, top = EInkTheme.spacing.M, bottom = EInkTheme.spacing.M),
    ) {
        SettingsTopBar(title, "Back", onBack, Modifier.padding(end = EInkTheme.spacing.M))
        if (items.isEmpty()) SettingsStatus("No apps.")
        Row(Modifier.weight(1f)) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds()
                    .padding(end = EInkTheme.spacing.M)
                    .testTag(SETTINGS_ROWS_TAG)
                    .onSizeChanged {
                        areaHeightPx = it.height
                        areaWidthPx = it.width
                    },
            ) {
                Column {
                    visible.forEach { index ->
                        val app = items[index]
                        PickerRow(app.label, onClick = { onPick(app) })
                    }
                }
            }
            val firstOnPage = visible.firstOrNull()
            LetterIndexBar(
                letters = LetterIndex.letters(labels),
                currentLetter = selectedLetter?.takeIf { pageOfLetter(it) == current }
                    ?: firstOnPage?.let { LetterIndex.letterOf(labels[it]) },
                onLetterSelected = { letter ->
                    selectedLetter = letter
                    pageOfLetter(letter)?.let { page = it }
                },
                modifier = Modifier.testTag(APP_PICKER_LETTER_INDEX_TAG),
                firstRowHeight = oneLineRowHeight,
            )
        }
    }
}
