package com.elvisgastelum.einklauncher.ui.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.PageEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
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

private const val PROBE_SLOT = "probe"
private const val ROWS_SLOT = "rows"

/**
 * The paged A-Z list: [apps] are the visible (not hidden) apps, sorted; [settings] carries the
 * paging options (`invertTapZones`). Only the rows that fit the screen are composed, followed by a
 * "Settings" row that always ends the last page. Pages turn instantly by a swipe (up or left for next,
 * down or right for previous) or by the right-edge tap zones; [onPageFlip] is called once per real
 * page change (the refresh controller counts it), never when nothing changed. Nothing scrolls or
 * animates. Back and Home are handled by navigation.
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
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val rowsState = remember { mutableIntStateOf(1) }
    val rowsPerPage = rowsState.intValue
    val pageCount = Paging.pageCount(apps.size, rowsPerPage)
    val currentPage = Paging.clampPage(page, pageCount)

    LaunchedEffect(rowsPerPage, apps.size) {
        page = Paging.recomputePage(page, rowsPerPage, apps.size)
    }

    fun flip(delta: Int) {
        val target = currentPage + delta
        if (target in 0 until pageCount) {
            page = target
            onPageFlip()
        }
    }

    val next = { flip(1) }
    val previous = { flip(-1) }

    Column(
        modifier
            .fillMaxSize()
            .testTag(APP_LIST_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag(APP_LIST_PAGE_TAG)
                .onPageSwipe(onNext = next, onPrevious = previous),
        ) {
            PageRows(
                apps = apps,
                page = currentPage,
                onRowsPerPage = { rowsState.intValue = it },
                onLaunch = onLaunch,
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
                        .noMotionClickable(onClick = if (settings.invertTapZones) next else previous),
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag(APP_LIST_TAP_ZONE_BOTTOM_TAG)
                        .noMotionClickable(onClick = if (settings.invertTapZones) previous else next),
                )
            }
        }
        Text(
            text = Paging.indicatorText(currentPage, pageCount),
            style = EInkTheme.typography.body,
            color = EInkTheme.colors.content,
            modifier = Modifier.testTag(APP_LIST_PAGE_INDICATOR_TAG),
        )
    }
}

/**
 * Measures one [AppRow] against the available height to get the rows per page (reported through
 * [onRowsPerPage]) and composes only the rows of [page].
 */
@Composable
private fun PageRows(
    apps: List<AppEntry>,
    page: Int,
    onRowsPerPage: (Int) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val probe = subcompose(PROBE_SLOT) { AppRow(label = "Ag", onClick = {}) }
            .map { it.measure(Constraints(maxWidth = width)) }
        val rowHeight = probe.maxOfOrNull { it.height } ?: 0
        val rows = Paging.rowsPerPage(height, rowHeight)
        onRowsPerPage(rows)

        val placeables = subcompose(ROWS_SLOT) {
            Column {
                Paging.pageEntries(apps, page, rows).forEach { entry ->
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
        }.map { it.measure(Constraints(maxWidth = width)) }

        layout(width, height) {
            placeables.forEach { it.place(0, 0) }
        }
    }
}
