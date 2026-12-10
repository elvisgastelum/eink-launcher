package com.elvisgastelum.einklauncher.ui.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.PageEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.search.EnterAction
import com.elvisgastelum.einklauncher.ui.search.NO_APPS_MATCH_TEXT
import com.elvisgastelum.einklauncher.ui.search.SearchField
import com.elvisgastelum.einklauncher.ui.search.searchApps
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the app list root. */
const val APP_LIST_SCREEN_TAG = "app_list_screen"

/** Test tag of the page area (the rows plus the tap zones), the target of page swipes. */
const val APP_LIST_PAGE_TAG = "app_list_page"

/** Test tag of the page indicator text, e.g. "2 / 7". */
const val APP_LIST_PAGE_INDICATOR_TAG = "app_list_page_indicator"

/** Test tag of the top half of the right-edge tap zone. */
const val APP_LIST_TAP_ZONE_TOP_TAG = "app_list_tap_zone_top"

/** Test tag of the bottom half of the right-edge tap zone. */
const val APP_LIST_TAP_ZONE_BOTTOM_TAG = "app_list_tap_zone_bottom"

private const val ROW_PROBE_SLOT = "rowProbe"
private const val INDICATOR_PROBE_SLOT = "indicatorProbe"
private const val PAGE_SLOT = "page"
private const val INDICATOR_SLOT = "indicator"

/**
 * The paged A-Z list under a search field: [apps] are the visible (not hidden) apps, sorted; [settings] carries the
 * paging options: the top half of the list goes to the previous page and the bottom half to the next.
 * Only the rows that fit the screen are composed, followed by a
 * "Settings" row that always ends the last page. Pages turn instantly by a swipe (up or left for next,
 * down or right for previous) or by the right-edge tap zones; [onPageFlip] is called once per real
 * page change (the refresh controller counts it), never when nothing changed. Nothing scrolls or
 * animates. Typing in the search field filters [apps] (fuzzy, instantly) and returns to page 0; Enter
 * launches or opens Settings only when the result is unambiguous; launching an app (Enter or a row tap) clears the
 * query and returns to the unfiltered first page. Back and Home are handled by navigation.
 *
 * [focusSearch] focuses the search field when the list opens from the Search action; [onSearchFocused] runs
 * right after, so the request is consumed and fires once. [onClose] closes the
 * list; a later ticket uses it.
 */
@Composable
fun AppListScreen(
    apps: List<AppEntry>,
    settings: LauncherSettings,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onPageFlip: () -> Unit,
    modifier: Modifier = Modifier,
    focusSearch: Boolean = false,
    onSearchFocused: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val search = remember(query, apps) { searchApps(query, apps) }
    val shown = search.apps
    // Last measured rows per page (0 = not measured yet); drives the persisted clamp below.
    val measuredRowsState = remember { mutableIntStateOf(0) }
    val measuredRows = measuredRowsState.intValue
    // Latest measured rows and page count, read by flip() so it never acts on a stale composition.
    val latest = remember { intArrayOf(0, 1) }

    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            searchFocus.requestFocus()
            onSearchFocused()
        }
    }

    LaunchedEffect(measuredRows, shown.size) {
        if (measuredRows > 0 && shown.isNotEmpty()) {
            page = Paging.recomputePage(page, measuredRows, shown.size)
        }
    }

    fun flip(delta: Int) {
        val current = Paging.clampPage(page, latest[1])
        val target = current + delta
        if (target in 0 until latest[1]) {
            page = target
            onPageFlip()
        }
    }

    val next = { flip(1) }
    val previous = { flip(-1) }

    // Launching clears the search so the launcher returns to the unfiltered first page.
    fun launch(app: AppEntry) {
        if (query.isNotEmpty()) {
            query = ""
            page = 0
        }
        onLaunch(app)
    }

    Column(
        modifier
            .fillMaxSize()
            .testTag(APP_LIST_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        SearchField(
            modifier = Modifier.focusRequester(searchFocus),
            query = query,
            onQueryChange = { text ->
                if (text != query) {
                    query = text
                    page = 0
                }
            },
            onGo = {
                when (val action = search.enter) {
                    is EnterAction.Launch -> launch(action.app)
                    EnterAction.OpenSettings -> onOpenSettings()
                    EnterAction.None -> Unit
                }
            },
        )
        Spacer(Modifier.height(EInkTheme.spacing.S))
        SubcomposeLayout(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val rowHeight = subcompose(ROW_PROBE_SLOT) {
                Box(Modifier.clearAndSetSemantics {}) { AppRow(label = "Ag", onClick = {}) }
            }.maxOfOrNull { it.measure(Constraints(maxWidth = width)).height } ?: 0
            val indicatorHeight = subcompose(INDICATOR_PROBE_SLOT) {
                Box(Modifier.clearAndSetSemantics {}) { IndicatorText("0 / 0") }
            }.maxOfOrNull { it.measure(Constraints(maxWidth = width)).height } ?: 0

            val pageHeight = (height - indicatorHeight).coerceAtLeast(0)
            val rows = Paging.rowsPerPage(pageHeight, rowHeight)
            val pageCount = Paging.pageCount(shown.size, rows)
            val currentPage = Paging.clampPage(page, pageCount)
            latest[1] = pageCount
            if (latest[0] != rows) {
                latest[0] = rows
                measuredRowsState.intValue = rows
            }

            val pagePlaceables = subcompose(PAGE_SLOT) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .testTag(APP_LIST_PAGE_TAG)
                        .onPageSwipe(onNext = next, onPrevious = previous),
                ) {
                    PageRows(
                        entries = Paging.pageEntries(shown, currentPage, rows),
                        showNoMatch = query.isNotBlank() && shown.isEmpty(),
                        onLaunch = { launch(it) },
                        onLongPress = onLongPress,
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    Column(
                        Modifier
                            .width(EInkTheme.sizes.MinTouchTarget)
                            .fillMaxHeight(),
                    ) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag(APP_LIST_TAP_ZONE_TOP_TAG)
                                .noMotionClickable(onClick = previous),
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag(APP_LIST_TAP_ZONE_BOTTOM_TAG)
                                .noMotionClickable(onClick = next),
                        )
                    }
                }
            }.map { it.measure(Constraints.fixed(width, pageHeight)) }

            val indicatorPlaceables = subcompose(INDICATOR_SLOT) {
                IndicatorText(
                    text = Paging.indicatorText(currentPage, pageCount),
                    modifier = Modifier.testTag(APP_LIST_PAGE_INDICATOR_TAG),
                )
            }.map { it.measure(Constraints(maxWidth = width)) }

            layout(width, height) {
                pagePlaceables.forEach { it.place(0, 0) }
                indicatorPlaceables.forEach { it.place(0, pageHeight) }
            }
        }
    }
}

@Composable
private fun IndicatorText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = EInkTheme.typography.body,
        color = EInkTheme.colors.content,
        modifier = modifier,
    )
}

/** The rows of one page, top-aligned. */
@Composable
private fun PageRows(
    entries: List<PageEntry<AppEntry>>,
    showNoMatch: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (showNoMatch) {
            Text(
                text = NO_APPS_MATCH_TEXT,
                style = EInkTheme.typography.body,
                color = EInkTheme.colors.content,
            )
        }
        entries.forEach { entry ->
            when (entry) {
                is PageEntry.App -> AppRow(
                    label = entry.app.label,
                    onClick = { onLaunch(entry.app) },
                    onLongClick = { onLongPress(entry.app) },
                )
                PageEntry.Settings -> AppRow(label = "Settings", onClick = onOpenSettings)
            }
        }
    }
}
