package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.ui.clock.HomeClock
import com.elvisgastelum.einklauncher.ui.components.IconAction
import com.elvisgastelum.einklauncher.ui.components.LAUNCHER_APP_ROW_BADGE_TAG
import com.elvisgastelum.einklauncher.ui.components.LauncherAppRow
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.gestures.GestureScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.ScreenGestures
import com.elvisgastelum.einklauncher.ui.lan.LAN_SHARING_ICON_DESCRIPTION
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.PagedTextEndInset
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the home screen root. */
const val HOME_SCREEN_TAG = "home_screen"

/** Test tag of the LAN sharing icon in the top-right corner of home. */
const val HOME_LAN_SHARING_TAG = "home_lan_sharing"

private const val ROW_PROBE_SLOT = "rowProbe"
private const val HEADER_SLOT = "header"
private const val ROWS_SLOT = "rows"
private const val FOOTER_SLOT = "footer"
private const val SIGN_SLOT = "sign"

/** Home's gestures: `resolveSwipe` gives its fixed sideways swipes here (right to left the app list, left to right Tasks). */
private val HomeGestures = ScreenGestures(GestureScreen.Home)

/**
 * A favorite being moved on home (screen 5a), started from Move in its menu: [key]'s row is underlined, and Up, Down
 * and Done call [onUp], [onDown] and [onDone].
 */
class FavoriteMove(val key: AppKey, val onUp: () -> Unit, val onDown: () -> Unit, val onDone: () -> Unit)

/**
 * Home: the clock with the status line below it, the paged favorites as rows, and a bottom row with the footer note
 * at the left and the home button icon at the right. The clock row holds the LAN sharing icon in its top-right corner
 * (a 48 dp touch target and its gap), so the clock shrinks to fit beside it when it must; a tap calls [onOpenLanSharing]. The rows per page are
 * measured so rows never overlap the header or the bottom row and are never cut off; the favorites split into pages
 * of that size. Swiping up shows the next page and swiping down the
 * previous one (it no longer opens the app list); [onPageFlip] is called once per real page change. A long press
 * on any empty space inside the safe area calls [onOpenSettings]; double tap and sideways swipes run their fixed
 * actions, and the home button always opens the app list. A tap on a row launches the app at once and a long press calls [onLongPress].
 * [favorites] are already resolved (see [resolveFavorites]); with none, a hint is shown instead of rows.
 * [taskCounts] feed the open task count and the habits left today at the end of the status line; tapping either calls [onOpenTasks] with its tab.
 *
 * During a [move] (screen 5a) the status line reads "Moving <app>", the footer and the icons hide, and Up, Down and
 * Done (the main action) sit at the bottom centre. The moved favorite is underlined and its page stays shown, so the
 * view follows it across pages; swipes and dots do not change the page then. Up is greyed on the first favorite and
 * Down on the last. Done, Back or a tap on any favorite ends the move (the tap launches nothing), and long-presses do
 * nothing. A move whose favorite is no longer on home ends by itself. The sharing sign stays during a move; its own
 * tap does nothing then, as the LAN sharing icon is hidden, but Stop still works.
 *
 * While LAN sharing runs, [sharing] is non-null and the sharing sign (screen 29) sits above the bottom row on every
 * page: a tap on it calls [onOpenLanSharing] and its Stop calls [HomeSharing.onStop]. The favorites give up the rows
 * the sign needs, so the rows per page and the page count are measured with it, and they come back when it goes.
 *
 * While a task's timer runs (MVP-129), [running] is non-null and a thin line under the status line names the task and
 * its minutes ([HomeTimerLine]); a tap on it calls [HomeRunningTimer.onOpen]. It is part of the header, so the rows per
 * page are measured with it. It hides during a move.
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
    move: FavoriteMove? = null,
    sharing: HomeSharing? = null,
    running: HomeRunningTimer? = null,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    // Last measured page count, saved with the page so a restored page is not clamped to 0 before the first measure.
    val pageCountState = rememberSaveable { mutableIntStateOf(1) }
    val pageCount = pageCountState.intValue
    // Last measured rows per page: during a move the shown page is the one that holds the moved favorite.
    val rowsPerPageState = remember { mutableIntStateOf(0) }
    val movingIndex = move?.let { m -> favorites.indexOfFirst { it.key == m.key } } ?: -1
    val moving = move?.takeIf { movingIndex >= 0 }
    val shownPage = if (moving != null && rowsPerPageState.intValue > 0) movingIndex / rowsPerPageState.intValue else page
    // Where the moved favorite was in the last composition (-1 when not moving), and the favorite of the latest move,
    // which the first measure after the move ends uses to show its page with the normal rows.
    val lastMovingIndex = remember { mutableIntStateOf(-1) }
    var endedMove by remember { mutableStateOf<AppKey?>(null) }
    SideEffect {
        if (shownPage != page) {
            page = shownPage
            // Only Up or Down carrying the favorite across counts as a flip, not the rows changing as the move starts.
            if (lastMovingIndex.intValue >= 0 && movingIndex != lastMovingIndex.intValue) onPageFlip()
        }
        lastMovingIndex.intValue = if (moving != null) movingIndex else -1
        if (moving != null) endedMove = moving.key
    }
    // Its app left home (removed, hidden or uninstalled elsewhere). An empty list is also the first frame after a
    // restore, before the favorites load, so that one waits.
    val lost = move != null && movingIndex < 0 && favorites.isNotEmpty()
    LaunchedEffect(move, lost) { if (lost) move?.onDone() }
    BackHandler(enabled = moving != null) { moving?.onDone() }
    val badgeFor = rememberFavoriteBadges(favorites, settings)
    val headerGap = EInkTheme.spacing.L
    val footerGap = EInkTheme.spacing.S
    // Favorites in their 32 Bold role, one row every 1.3 x the text size and never shorter than its line height (about
    // 42 dp at text size M), and at most MAX_FAVORITES_PER_PAGE (9) on a page. Each one taps and long-presses only on
    // its name.
    val rowStyle = EInkTheme.typography.favorites
    // The top-right corner holds the LAN sharing icon: its gap and a 48 dp touch target.
    val topRightIconSlot = EInkTheme.spacing.S + EInkTheme.sizes.MinTouchTarget
    // The favorites end where the page dots begin. Centred ones, and the centred note when there are none, give up
    // the same width at the start, so they stay centred on the screen.
    val rowsStart = if (settings.appRowLayout == AppRowLayout.CENTERED || favorites.isEmpty()) {
        Modifier.padding(start = PagedTextEndInset)
    } else {
        Modifier
    }

    ProvideScreenGestures(HomeGestures) {
        PagedScreen(
            pageCount = pageCount,
            currentPage = shownPage,
            onPageChange = { target ->
                if (moving == null && target != Paging.clampPage(page, pageCountState.intValue)) {
                    page = target
                    onPageFlip()
                }
            },
            modifier = modifier.testTag(HOME_SCREEN_TAG),
            onLongPress = { if (moving == null) onOpenSettings() },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(EInkTheme.sizes.Margin),
            ) {
                SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
                    val width = constraints.maxWidth
                    val height = constraints.maxHeight
                    val loose = Constraints(maxWidth = width)
                    val spacerPx = headerGap.roundToPx()

                    val rowHeight = subcompose(ROW_PROBE_SLOT) {
                        Box(Modifier.clearAndSetSemantics {}) {
                            LauncherAppRow(
                                label = "Ag",
                                layout = settings.appRowLayout,
                                onClick = {},
                                textStyle = rowStyle,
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
                                // Screen 5a: the icon hides during a move, but its slot stays so the clock keeps its size.
                                Box(Modifier.width(topRightIconSlot), contentAlignment = Alignment.TopEnd) {
                                    if (moving == null) {
                                        IconAction(
                                            contentDescription = LAN_SHARING_ICON_DESCRIPTION,
                                            onClick = onOpenLanSharing,
                                            modifier = Modifier.testTag(HOME_LAN_SHARING_TAG),
                                        ) {
                                            HomeSharingIcon()
                                        }
                                    }
                                }
                            }
                            if (moving != null) {
                                HomeMovingLine(favorites[movingIndex].label)
                            } else {
                                HomeStatusLine(settings, taskCounts = taskCounts, onOpenTasks = onOpenTasks)
                                // MVP-129: the running task's line.
                                if (running != null) HomeTimerLine(running)
                            }
                        }
                    }.map { it.measure(loose) }
                    val headerHeight = headerPlaceables.maxOfOrNull { it.height } ?: 0

                    val footerPlaceables = subcompose(FOOTER_SLOT) {
                        if (moving != null) {
                            MoveControls(moving, canUp = movingIndex > 0, canDown = movingIndex < favorites.lastIndex)
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                // The note takes what the icon leaves and ellipsizes there, so it never runs under the icon.
                                Box(Modifier.weight(1f)) { HomeFooter(settings) }
                                HomeActionButton()
                            }
                        }
                    }.map { it.measure(loose) }
                    val footerHeight = footerPlaceables.maxOfOrNull { it.height } ?: 0
                    val footerGapPx = if (footerHeight > 0) footerGap.roundToPx() else 0

                    // Screen 29: the sharing sign sits above the bottom row, so the rows give up its height and a gap.
                    val signPlaceables = if (sharing != null) {
                        subcompose(SIGN_SLOT) {
                            HomeSharingSign(sharing, onOpen = if (moving == null) onOpenLanSharing else null)
                        }.map { it.measure(loose) }
                    } else {
                        emptyList()
                    }
                    val signHeight = signPlaceables.maxOfOrNull { it.height } ?: 0
                    val signGapPx = if (signHeight > 0) footerGap.roundToPx() else 0

                    val bottomHeight = footerGapPx + footerHeight + signGapPx + signHeight
                    val available = (height - headerHeight - spacerPx - bottomHeight).coerceAtLeast(0)
                    val availableDp = available.toDp()
                    val rows = favoriteRowsPerPage(available, rowHeight)
                    val count = favoritePageCount(favorites.size, rows)
                    if (pageCountState.intValue != count) {
                        pageCountState.intValue = count
                        // Keep the saved page in range so a later growth does not jump back without a page flip.
                        if (page > count - 1) page = count - 1
                    }
                    if (rowsPerPageState.intValue != rows) rowsPerPageState.intValue = rows
                    // The move fit its own rows per page (Up, Down and Done replace the bottom row, "Moving" the status
                    // line), which can differ from these: once it ends, show the page that holds the moved favorite now.
                    val ended = endedMove
                    if (moving == null && ended != null) {
                        val index = favorites.indexOfFirst { it.key == ended }
                        if (index >= 0) page = index / rows
                        endedMove = null
                    }
                    val current = if (moving != null) movingIndex / rows else Paging.clampPage(page, count)

                    val rowsPlaceables = subcompose(ROWS_SLOT) {
                        // As tall as the rows' area on every page, so the page dots stay level with all of it even
                        // when the last page holds only a few favorites.
                        Column(Modifier.fillMaxSize().pagedText().then(rowsStart)) {
                            if (favorites.isEmpty()) NoFavorites(Modifier.fillMaxWidth().height(availableDp))
                            favoritesOnPage(favorites, current, rows).forEach { app ->
                                if (moving != null && app.key == moving.key) {
                                    MovingFavoriteRow(
                                        label = app.label,
                                        layout = settings.appRowLayout,
                                        onClick = moving.onDone,
                                        badgeDescription = badgeFor(app),
                                        textStyle = rowStyle,
                                    )
                                } else {
                                    LauncherAppRow(
                                        label = app.label,
                                        layout = settings.appRowLayout,
                                        onClick = { if (moving != null) moving.onDone() else onLaunch(app) },
                                        // Stays set during a move (see noMotionClickable), but does nothing then.
                                        onLongClick = { if (moving == null) onLongPress(app) },
                                        badgeDescription = badgeFor(app),
                                        textStyle = rowStyle,
                                        fillWidth = false,
                                    )
                                }
                            }
                        }
                    }.map { it.measure(Constraints(maxWidth = width, maxHeight = available)) }

                    layout(width, height) {
                        headerPlaceables.forEach { it.place(0, 0) }
                        rowsPlaceables.forEach { it.place(0, headerHeight + spacerPx) }
                        signPlaceables.forEach { it.place(0, height - footerHeight - footerGapPx - signHeight) }
                        footerPlaceables.forEach { it.place(0, height - footerHeight) }
                    }
                }
            }
        }
    }
}

/** Up and Down (greyed when [canUp] or [canDown] is false) and Done as the main action, at the bottom centre. */
@Composable
private fun MoveControls(move: FavoriteMove, canUp: Boolean, canDown: Boolean) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextAction("Up", onClick = move.onUp, enabled = canUp)
        TextAction("Down", onClick = move.onDown, enabled = canDown)
        TextAction("Done", onClick = move.onDone, style = TextActionStyle.Main)
    }
}

/**
 * The favorite being moved: laid out as [LauncherAppRow] lays out a home favorite (same height, so the rows per page
 * hold, and a target only as wide as the label), with a heavy bar just under its label, reaching a few dp into the gap
 * below the row but clear of the next row's text, and `selected` for accessibility. A tap calls [onClick].
 */
@Composable
private fun MovingFavoriteRow(
    label: String,
    layout: AppRowLayout,
    onClick: () -> Unit,
    badgeDescription: String?,
    textStyle: TextStyle,
) {
    val color = EInkTheme.colors.content
    val bar = EInkTheme.sizes.FocusBorder
    val centered = layout == AppRowLayout.CENTERED
    Box(Modifier.fillMaxWidth(), contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart) {
        Row(
            Modifier
                .heightIn(min = EInkTheme.rowPitch(textStyle))
                .noMotionClickable(role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    selected = true
                    if (badgeDescription != null) stateDescription = badgeDescription
                },
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = textStyle,
                color = color,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .drawBehind { drawRect(color, Offset(0f, size.height), Size(size.width, bar.toPx())) },
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badgeDescription != null) {
                Text(
                    text = "*",
                    style = textStyle,
                    color = color,
                    modifier = Modifier
                        .padding(start = EInkTheme.spacing.XS)
                        .testTag(LAUNCHER_APP_ROW_BADGE_TAG)
                        .clearAndSetSemantics {},
                )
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
