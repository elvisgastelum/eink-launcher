package com.elvisgastelum.einklauncher.ui.settings.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.settings.SettingsDisabledRow
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsTitle
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.launch

/** Test tag of the Favorites order root. */
const val FAVORITES_ORDER_SCREEN_TAG = "favorites_order_screen"

/**
 * Opens from a row of the settings screen; [onBack] returns to it. [apps] is every app, hidden ones included, for their labels.
 * Lists [repository].favorites in order, each with Move up, Move down and Remove text buttons (moveFavoriteUp,
 * moveFavoriteDown, removeFavorite, which act on the latest stored list by key). A favorite whose app is gone stays
 * listed as "(not installed)" so it can be removed. Paged, no scrolling, no drag and no animations.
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
    // The moved key and the list at tap time: the page follows the key once a different (post-move) list arrives.
    var follow by remember { mutableStateOf<Pair<AppKey, List<AppKey>?>?>(null) }

    val rowHeightPx = settingsRowHeightPx()
    val itemHeightPx = 2 * rowHeightPx
    val itemsPerPage = Paging.rowsPerPage(areaHeightPx, itemHeightPx)
    val list = favorites.orEmpty()
    // An area shorter than one item (also the first, unmeasured frame) shows nothing and no paging.
    val fitsItem = areaHeightPx >= itemHeightPx
    val pageCount = if (fitsItem) maxOf(1, (list.size + itemsPerPage - 1) / itemsPerPage) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsItem) list.withIndex().toList().drop(current * itemsPerPage).take(itemsPerPage) else emptyList()

    LaunchedEffect(favorites, itemsPerPage) {
        val (key, before) = follow ?: return@LaunchedEffect
        val latest = favorites ?: return@LaunchedEffect
        if (latest == before) return@LaunchedEffect
        val index = latest.indexOf(key)
        if (index >= 0) page = index / itemsPerPage
        follow = null
    }

    Column(
        modifier
            .fillMaxSize()
            .testTag(FAVORITES_ORDER_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        SettingsTitle("Favorites order")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (pageCount > 1) {
                if (current > 0) {
                    AppRow(label = "Previous", onClick = { page = current - 1 }, modifier = Modifier.weight(1f))
                } else {
                    SettingsDisabledRow("Previous", Modifier.weight(1f))
                }
                if (current < pageCount - 1) {
                    AppRow(label = "Next", onClick = { page = current + 1 }, modifier = Modifier.weight(1f))
                } else {
                    SettingsDisabledRow("Next", Modifier.weight(1f))
                }
            }
            AppRow(label = "Back", onClick = onBack, modifier = Modifier.weight(1f))
        }
        if (pageCount > 1) SettingsStatus(Paging.indicatorText(current, pageCount))
        if (favorites != null && list.isEmpty()) {
            SettingsStatus("No favorites yet. Long-press an app in the list to add one.")
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { areaHeightPx = it.height },
        ) {
            Column {
                visible.forEach { (index, key) ->
                    SettingsDisabledRow(settingsEntryLabel(key, apps))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (index > 0) {
                            AppRow(
                                label = "Move up",
                                onClick = {
                                    follow = key to favorites
                                    scope.launch { repository.moveFavoriteUp(key) }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            SettingsDisabledRow("Move up", Modifier.weight(1f))
                        }
                        if (index < list.size - 1) {
                            AppRow(
                                label = "Move down",
                                onClick = {
                                    follow = key to favorites
                                    scope.launch { repository.moveFavoriteDown(key) }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            SettingsDisabledRow("Move down", Modifier.weight(1f))
                        }
                        AppRow(
                            label = "Remove",
                            onClick = {
                                follow = null
                                scope.launch { repository.removeFavorite(key) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
