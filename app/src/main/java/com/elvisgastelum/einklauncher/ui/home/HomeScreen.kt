package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.ui.clock.HomeClock
import com.elvisgastelum.einklauncher.ui.components.IconAction
import com.elvisgastelum.einklauncher.ui.components.LauncherAppRow
import com.elvisgastelum.einklauncher.ui.lan.LAN_SHARING_ICON_DESCRIPTION
import com.elvisgastelum.einklauncher.ui.lan.LanSharingIcon
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the home screen root. */
const val HOME_SCREEN_TAG = "home_screen"

/** Test tag of the LAN sharing icon in the top-right corner of home. */
const val HOME_LAN_SHARING_TAG = "home_lan_sharing"

private const val ROW_PROBE_SLOT = "rowProbe"
private const val HEADER_SLOT = "header"
private const val ROWS_SLOT = "rows"
private const val FOOTER_SLOT = "footer"

/**
 * Home: the clock with the status line below it, the paged favorites as rows, and a bottom row with the footer note
 * at the left and the home button icon at the right. The clock row holds the LAN sharing icon in its top-right corner
 * (a 48 dp touch target and its gap), so the clock shrinks to fit beside it when it must; a tap calls [onOpenLanSharing]. The rows per page are
 * measured so rows never overlap the header or the bottom row and are never cut off; the favorites split into pages
 * of that size. Swiping up shows the next page and swiping down the
 * previous one (it no longer opens the app list); [onPageFlip] is called once per real page change. A long press
 * on any empty space inside the safe area calls [onOpenSettings]; double tap and sideways swipes run the saved
 * bindings. A tap on a row launches the app at once and a long press calls [onLongPress].
 * [favorites] are already resolved (see [resolveFavorites]); with none, a hint is shown instead of rows.
 * [taskCounts] feed the open task count at the end of the status line; tapping it calls [onOpenTasks] with its tab.
 */
@Composable
fun HomeScreen(
    favorites: List<AppEntry>,
    settings: LauncherSettings,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onOpenSettings: () -> Unit,
    onClockMinute: () -> Unit,
    onPageFlip: () -> Unit,
    modifier: Modifier = Modifier,
    taskCounts: TaskCounts? = null,
    onOpenTasks: (TaskFilter) -> Unit = {},
    onOpenLanSharing: () -> Unit = {},
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    // Last measured page count, saved with the page so a restored page is not clamped to 0 before the first measure.
    val pageCountState = rememberSaveable { mutableIntStateOf(1) }
    val pageCount = pageCountState.intValue
    val badgeFor = rememberFavoriteBadges(favorites, settings)
    val headerGap = EInkTheme.spacing.L
    val footerGap = EInkTheme.spacing.S
    // Favorites in their 32 Bold role with tight rows: about 10 per page at text size M on a 720 x 1440 screen.
    val rowStyle = EInkTheme.typography.favorites
    val rowPadding = EInkTheme.spacing.XS
    val rowGap = EInkTheme.spacing.XS
    // The top-right corner holds the LAN sharing icon: its gap and a 48 dp touch target.
    val topRightIconSlot = EInkTheme.spacing.S + EInkTheme.sizes.MinTouchTarget

    PagedScreen(
        pageCount = pageCount,
        currentPage = page,
        onPageChange = { target ->
            if (target != Paging.clampPage(page, pageCountState.intValue)) {
                page = target
                onPageFlip()
            }
        },
        modifier = modifier.testTag(HOME_SCREEN_TAG),
        onLongPress = onOpenSettings,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(EInkTheme.spacing.M),
        ) {
            SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val loose = Constraints(maxWidth = width)
                val spacerPx = headerGap.roundToPx()
                val rowGapPx = rowGap.roundToPx()

                val rowHeight = subcompose(ROW_PROBE_SLOT) {
                    Box(Modifier.clearAndSetSemantics {}) {
                        LauncherAppRow(
                            label = "Ag",
                            layout = settings.appRowLayout,
                            onClick = {},
                            textStyle = rowStyle,
                            verticalPadding = rowPadding,
                        )
                    }
                }.maxOfOrNull { it.measure(loose).height } ?: 0

                val headerPlaceables = subcompose(HEADER_SLOT) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth()) {
                            HomeClock(
                                clockFormat = settings.clockFormat,
                                onMinuteChange = onClockMinute,
                                modifier = Modifier.weight(1f),
                            )
                            Box(Modifier.width(topRightIconSlot), contentAlignment = Alignment.TopEnd) {
                                IconAction(
                                    contentDescription = LAN_SHARING_ICON_DESCRIPTION,
                                    onClick = onOpenLanSharing,
                                    modifier = Modifier.testTag(HOME_LAN_SHARING_TAG),
                                ) {
                                    LanSharingIcon()
                                }
                            }
                        }
                        HomeStatusLine(settings, taskCounts = taskCounts, onOpenTasks = onOpenTasks)
                    }
                }.map { it.measure(loose) }
                val headerHeight = headerPlaceables.maxOfOrNull { it.height } ?: 0

                val footerPlaceables = subcompose(FOOTER_SLOT) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // The note takes what the icon leaves and ellipsizes there, so it never runs under the icon.
                        Box(Modifier.weight(1f)) { HomeFooter(settings) }
                        HomeActionButton(settings)
                    }
                }.map { it.measure(loose) }
                val footerHeight = footerPlaceables.maxOfOrNull { it.height } ?: 0
                val footerGapPx = if (footerHeight > 0) footerGap.roundToPx() else 0

                val available = (height - headerHeight - spacerPx - footerGapPx - footerHeight).coerceAtLeast(0)
                val availableDp = available.toDp()
                // n rows need n * rowHeight + (n - 1) * rowGap.
                val rows = maxOf(Paging.rowsPerPage(available + rowGapPx, rowHeight + rowGapPx), 1)
                val count = favoritePageCount(favorites.size, rows)
                if (pageCountState.intValue != count) {
                    pageCountState.intValue = count
                    // Keep the saved page in range so a later growth does not jump back without a page flip.
                    if (page > count - 1) page = count - 1
                }
                val current = Paging.clampPage(page, count)

                val rowsPlaceables = subcompose(ROWS_SLOT) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(rowGap)) {
                        if (favorites.isEmpty()) NoFavorites(Modifier.fillMaxWidth().height(availableDp))
                        favoritesOnPage(favorites, current, rows).forEach { app ->
                            LauncherAppRow(
                                label = app.label,
                                layout = settings.appRowLayout,
                                onClick = { onLaunch(app) },
                                onLongClick = { onLongPress(app) },
                                badgeDescription = badgeFor(app),
                                textStyle = rowStyle,
                                verticalPadding = rowPadding,
                            )
                        }
                    }
                }.map { it.measure(Constraints(maxWidth = width, maxHeight = available)) }

                layout(width, height) {
                    headerPlaceables.forEach { it.place(0, 0) }
                    rowsPlaceables.forEach { it.place(0, headerHeight + spacerPx) }
                    footerPlaceables.forEach { it.place(0, height - footerHeight) }
                }
            }
        }
    }
}

/** The empty home, centred in the space the rows would use. */
@Composable
private fun NoFavorites(modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "No favorites yet",
            style = EInkTheme.typography.body,
            color = EInkTheme.colors.content,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Long-press an app in the list to add one.",
            style = EInkTheme.typography.body,
            color = EInkTheme.colors.secondaryContent,
            textAlign = TextAlign.Center,
        )
    }
}
