package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.clock.HomeClock
import com.elvisgastelum.einklauncher.ui.components.LauncherAppRow
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the home screen root. */
const val HOME_SCREEN_TAG = "home_screen"

private const val ROW_PROBE_SLOT = "rowProbe"
private const val HEADER_SLOT = "header"
private const val ROWS_SLOT = "rows"
private const val FOOTER_SLOT = "footer"

/**
 * Home: the clock with the status line and action button above, the paged favorites as rows, and the footer
 * pinned to the bottom. The rows per page are measured so rows never overlap the header or footer and are never
 * cut off; the favorites split into pages of that size. Swiping up shows the next page and swiping down the
 * previous one (it no longer opens the app list); [onPageFlip] is called once per real page change. A long press
 * on any empty space, insets included, calls [onOpenSettings]; double tap and sideways swipes run the saved
 * bindings. A tap on a row launches the app at once and a long press calls [onLongPress].
 * [favorites] are already resolved (see [resolveFavorites]); with none, a hint is shown instead of rows.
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
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    // Last measured page count, saved with the page so a restored page is not clamped to 0 before the first measure.
    val pageCountState = rememberSaveable { mutableIntStateOf(1) }
    val pageCount = pageCountState.intValue
    val badgeFor = rememberFavoriteBadges(favorites, settings)
    val headerGap = EInkTheme.spacing.L
    // Gap between favorite rows, as in the reference home; it keeps 4 to 6 rows per page at text size M.
    val rowGap = EInkTheme.spacing.L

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
                .systemBarsAndImeFinalPadding()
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
                        LauncherAppRow(label = "Ag", layout = settings.appRowLayout, onClick = {})
                    }
                }.maxOfOrNull { it.measure(loose).height } ?: 0

                val headerPlaceables = subcompose(HEADER_SLOT) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            HomeClock(
                                clockFormat = settings.clockFormat,
                                showDate = settings.showDate,
                                onMinuteChange = onClockMinute,
                            )
                            HomeStatusLine(settings)
                        }
                        HomeActionButton(settings)
                    }
                }.map { it.measure(loose) }
                val headerHeight = headerPlaceables.maxOfOrNull { it.height } ?: 0

                val footerPlaceables = subcompose(FOOTER_SLOT) {
                    HomeFooter(settings, Modifier.fillMaxWidth())
                }.map { it.measure(loose) }
                val footerHeight = footerPlaceables.maxOfOrNull { it.height } ?: 0

                val available = (height - headerHeight - spacerPx - footerHeight).coerceAtLeast(0)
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
                        if (favorites.isEmpty()) {
                            Text(
                                text = "No favorites yet",
                                style = EInkTheme.typography.body,
                                color = EInkTheme.colors.secondaryContent,
                            )
                        }
                        favoritesOnPage(favorites, current, rows).forEach { app ->
                            LauncherAppRow(
                                label = app.label,
                                layout = settings.appRowLayout,
                                onClick = { onLaunch(app) },
                                onLongClick = { onLongPress(app) },
                                badgeDescription = badgeFor(app),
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
