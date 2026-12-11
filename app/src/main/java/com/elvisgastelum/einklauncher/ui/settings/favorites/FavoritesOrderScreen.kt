package com.elvisgastelum.einklauncher.ui.settings.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.settings.SettingsPagedLayout
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsWrappedRow
import com.elvisgastelum.einklauncher.ui.settings.settingsPages
import com.elvisgastelum.einklauncher.ui.settings.settingsWrappedRowHeightPx
import kotlinx.coroutines.launch

/** Test tag of the Favorites order root. */
const val FAVORITES_ORDER_SCREEN_TAG = "favorites_order_screen"

/**
 * Opens from a row of the settings screen; [onBack] returns to it. [apps] is every app, hidden ones included, for their labels.
 * Lists [repository].favorites in order, each with Move up, Move down and Remove text buttons (moveFavoriteUp,
 * moveFavoriteDown, removeFavorite, which act on the latest stored list by key). A favorite whose app is gone stays
 * listed as "(not installed)" so it can be removed. Paged by swipe and page dots, no scrolling, no drag and no animations.
 */
@Composable
fun FavoritesOrderScreen(
    repository: SettingsRepository,
    apps: List<AppEntry>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    // Null while the first read is still loading: no rows and no empty text yet.
    val favorites by repository.favorites.collectAsState(initial = null)
    var page by rememberSaveable { mutableIntStateOf(0) }
    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }
    // The moved key and the list at tap time: the page follows the key once a different (post-move) list arrives.
    var follow by remember { mutableStateOf<Pair<AppKey, List<AppKey>?>?>(null) }

    val measurer = rememberTextMeasurer()
    val rowHeightPx = settingsRowHeightPx()
    val list = favorites.orEmpty()
    // The app's name (wrapped, never cut), then Move up, Move down and Remove each in a full-width slot of its own.
    val itemHeights = list.map { settingsWrappedRowHeightPx(measurer, settingsEntryLabel(it, apps), areaWidthPx) + 3 * rowHeightPx }
    val pages = settingsPages(itemHeights, areaHeightPx)
    // An area shorter than one row (also the first, unmeasured frame) shows nothing and no paging.
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() }.map { it to list[it] } else emptyList()

    LaunchedEffect(favorites, pages) {
        val (key, before) = follow ?: return@LaunchedEffect
        val latest = favorites ?: return@LaunchedEffect
        if (latest == before) return@LaunchedEffect
        val index = latest.indexOf(key)
        if (index >= 0) {
            val target = pages.indexOfFirst { index in it }
            if (target >= 0) page = target
        }
        follow = null
    }

    val rowHeightDp = with(LocalDensity.current) { rowHeightPx.toDp() }
    SettingsPagedLayout(
        title = "Favorites order",
        exitLabel = "Back",
        onExit = onBack,
        pageCount = pageCount,
        currentPage = current,
        onPageChange = { page = it },
        onAreaSizeChanged = {
            areaHeightPx = it.height
            areaWidthPx = it.width
        },
        modifier = modifier.testTag(FAVORITES_ORDER_SCREEN_TAG),
        status = {
            if (favorites != null && list.isEmpty()) {
                SettingsStatus("No favorites yet. Long-press an app in the list to add one.")
            }
        },
    ) { _ ->
        visible.forEach { (index, key) ->
            SettingsWrappedRow(label = settingsEntryLabel(key, apps), onClick = null)
            Box(Modifier.fillMaxWidth().height(rowHeightDp), contentAlignment = Alignment.CenterStart) {
                if (index > 0) {
                    TextAction(
                        text = "Move up",
                        onClick = {
                            follow = key to favorites
                            scope.launch { repository.moveFavoriteUp(key) }
                        },
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(rowHeightDp), contentAlignment = Alignment.CenterStart) {
                if (index < list.size - 1) {
                    TextAction(
                        text = "Move down",
                        onClick = {
                            follow = key to favorites
                            scope.launch { repository.moveFavoriteDown(key) }
                        },
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(rowHeightDp), contentAlignment = Alignment.CenterStart) {
                TextAction(
                    text = "Remove",
                    onClick = {
                        follow = null
                        scope.launch { repository.removeFavorite(key) }
                    },
                )
            }
        }
    }
}
