package com.elvisgastelum.einklauncher.ui.settings.hidden

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.textActionSizePx
import com.elvisgastelum.einklauncher.ui.settings.SettingsPagedLayout
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.settingsPages
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsEntryLabel
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsRowHeightPx
import kotlinx.coroutines.launch

/** Test tag of the Hidden apps root. */
const val HIDDEN_APPS_SCREEN_TAG = "hidden_apps_screen"

/**
 * Opens from a row of the settings screen; [onBack] returns to it. [apps] is every app, hidden ones included, for their labels.
 * Lists [repository].hiddenApps by label, each row one line: the name (28 Bold, wrapping, never cut) on the left and a
 * plain Unhide text button (setHidden(key, false)) at the right, vertically centred (only a name too long to fit a page
 * beside Unhide takes the full width with Unhide under it): the app returns
 * to the list and search, never to favorites. This is the only place hidden apps are reachable. A hidden key whose
 * app is gone stays listed as "<package> (not installed)", the suffix small and grey, so it can be unhidden. Paged by swipe and page dots, no scrolling and no animations.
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
    // The Unhide action's one-line size: the name wraps in the width left of it.
    val unhideSizePx = textActionSizePx(measurer, "Unhide")
    val nameWidthPx = (areaWidthPx - unhideSizePx.width).coerceAtLeast(0)
    val density = LocalDensity.current
    val typography = EInkTheme.typography
    val suffixStyle = SpanStyle(
        fontSize = typography.value.fontSize,
        fontWeight = typography.value.fontWeight,
        color = EInkTheme.colors.divider,
    )
    val names = items.map { (key, label) ->
        hiddenAppName(label, notInstalled = apps.none { it.key == key }, suffixStyle)
    }
    // A row is one line of name and Unhide: the touch target, or the wrapped name plus padding, or Unhide, whichever is
    // tallest. Only when that row would be taller than a whole page (a very long name at a large text size on a small
    // screen) does the name take the full width with Unhide under it, so the name is never cut.
    val verticalPaddingPx = with(density) { EInkTheme.spacing.S.roundToPx() }
    val minRowPx = with(density) { EInkTheme.sizes.MinTouchTarget.roundToPx() }
    fun nameHeightPx(name: AnnotatedString, widthPx: Int): Int = measurer.measure(
        text = name,
        style = typography.appRow,
        constraints = Constraints(maxWidth = widthPx.coerceAtLeast(0)),
        density = density,
    ).size.height
    val oneLineHeights = names.map { name ->
        maxOf(minRowPx, nameHeightPx(name, nameWidthPx) + 2 * verticalPaddingPx, unhideSizePx.height)
    }
    val stacked = oneLineHeights.map { areaHeightPx in 1 until it }
    val heights = names.mapIndexed { i, name ->
        if (stacked[i]) {
            maxOf(minRowPx, nameHeightPx(name, areaWidthPx) + 2 * verticalPaddingPx) + unhideSizePx.height
        } else {
            oneLineHeights[i]
        }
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
            val key = item.first
            val unhide = { scope.launch { repository.setHidden(key, false) }; Unit }
            if (stacked[index]) {
                Text(
                    text = names[index],
                    style = typography.appRow,
                    color = EInkTheme.colors.content,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = EInkTheme.sizes.MinTouchTarget)
                        .padding(vertical = EInkTheme.spacing.S),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextAction("Unhide", onClick = unhide)
                }
            } else {
                // The padding wraps only the name, so the row is as tall as the heights above: Unhide's touch target
                // already reaches the row's edges.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = EInkTheme.sizes.MinTouchTarget),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = names[index],
                        style = typography.appRow,
                        color = EInkTheme.colors.content,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = EInkTheme.spacing.S),
                    )
                    TextAction("Unhide", onClick = unhide)
                }
            }
        }
    }
}

private const val NOT_INSTALLED_SUFFIX = " (not installed)"

/** [label] as drawn: when the app is gone its " (not installed)" tail is set in [suffixStyle], the text stays the full label. */
private fun hiddenAppName(label: String, notInstalled: Boolean, suffixStyle: SpanStyle): AnnotatedString =
    buildAnnotatedString {
        append(label)
        if (notInstalled && label.endsWith(NOT_INSTALLED_SUFFIX)) {
            addStyle(suffixStyle, label.length - NOT_INSTALLED_SUFFIX.length, label.length)
        }
    }
