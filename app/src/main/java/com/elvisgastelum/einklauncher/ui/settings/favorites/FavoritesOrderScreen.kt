package com.elvisgastelum.einklauncher.ui.settings.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.rememberTextMeasurer
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_ROWS_TAG
import com.elvisgastelum.einklauncher.ui.settings.SettingsStatus
import com.elvisgastelum.einklauncher.ui.settings.SettingsTopBar
import com.elvisgastelum.einklauncher.ui.settings.actions.PickerRow
import com.elvisgastelum.einklauncher.ui.settings.actions.pickerRowHeightPx
import com.elvisgastelum.einklauncher.ui.settings.settingsPages
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.launch

/** Test tag of the Favorites order root. */
const val FAVORITES_ORDER_SCREEN_TAG = "favorites_order_screen"

/**
 * Opens from a row of the settings screen; [onBack] returns to it. [apps] is every app, hidden ones included, for their labels.
 * Lists [repository].favorites in order as one-line rows. Tapping a favorite selects it (underlined); Up, Down and Remove
 * at the bottom act on the selected one (moveFavoriteUp, moveFavoriteDown, removeFavorite, which act on the latest stored
 * list by key). A moved favorite stays selected so it can keep moving, and the page follows it; Remove clears the
 * selection. Disabled controls stay visible, greyed. A favorite whose app is gone stays listed as "(not installed)" so it
 * can be removed. Paged by swipe and page dots, no scrolling, no drag and no animations.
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
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var areaHeightPx by remember { mutableIntStateOf(0) }
    var areaWidthPx by remember { mutableIntStateOf(0) }
    // The moved key and the list at tap time: the page follows the key once a different (post-move) list arrives.
    var follow by remember { mutableStateOf<Pair<AppKey, List<AppKey>?>?>(null) }

    val measurer = rememberTextMeasurer()
    val list = favorites.orEmpty()
    // A selection whose key left the list counts as none.
    val selectedKey = selected?.let(AppKey::parse)?.takeIf { it in list }
    val selectedIndex = selectedKey?.let { list.indexOf(it) } ?: -1
    val itemHeights = list.map { pickerRowHeightPx(measurer, settingsEntryLabel(it, apps), null, areaWidthPx) }
    val pages = settingsPages(itemHeights, areaHeightPx)
    // An area shorter than one row (also the first, unmeasured frame) shows nothing and no paging.
    val fitsRow = areaHeightPx >= (itemHeights.minOrNull() ?: 0) && areaHeightPx > 0
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() }.map { list[it] } else emptyList()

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

    // The same structure as SettingsPagedLayout, built here because it has no slot below the row area for the controls.
    Box(modifier.fillMaxSize().testTag(FAVORITES_ORDER_SCREEN_TAG)) {
        PagedScreen(pageCount, current, onPageChange = { page = it }) {
            Column(Modifier.fillMaxSize().padding(EInkTheme.sizes.Margin)) {
                SettingsTopBar(title = "Favorites order", exitLabel = "Back", onExit = onBack)
                if (favorites != null && list.isEmpty()) {
                    SettingsStatus("No favorites yet. Long-press an app in the list to add one.")
                } else if (list.isNotEmpty()) {
                    Text(
                        text = "Tap a favorite, then move it.",
                        style = EInkTheme.typography.body,
                        color = EInkTheme.colors.secondaryContent,
                        modifier = Modifier.padding(vertical = EInkTheme.spacing.S),
                    )
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .pagedText()
                        .testTag(SETTINGS_ROWS_TAG)
                        .onSizeChanged {
                            areaHeightPx = it.height
                            areaWidthPx = it.width
                        },
                ) {
                    Column {
                        visible.forEach { key ->
                            PickerRow(
                                label = settingsEntryLabel(key, apps),
                                onClick = { selected = key.serialized },
                                selected = key == selectedKey,
                            )
                        }
                    }
                }
                if (list.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S),
                        horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextAction(
                            text = "Up",
                            onClick = {
                                selectedKey?.let {
                                    follow = it to favorites
                                    scope.launch { repository.moveFavoriteUp(it) }
                                }
                            },
                            enabled = selectedIndex > 0,
                        )
                        TextAction(
                            text = "Down",
                            onClick = {
                                selectedKey?.let {
                                    follow = it to favorites
                                    scope.launch { repository.moveFavoriteDown(it) }
                                }
                            },
                            enabled = selectedIndex in 0 until list.lastIndex,
                            style = TextActionStyle.Main,
                        )
                        TextAction(
                            text = "Remove",
                            onClick = {
                                selectedKey?.let {
                                    follow = null
                                    selected = null
                                    scope.launch { repository.removeFavorite(it) }
                                }
                            },
                            enabled = selectedKey != null,
                        )
                    }
                }
            }
        }
    }
}
