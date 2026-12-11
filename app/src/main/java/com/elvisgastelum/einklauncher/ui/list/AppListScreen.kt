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
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.PageEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.domain.index.LetterIndex
import com.elvisgastelum.einklauncher.ui.components.LauncherAppRow
import com.elvisgastelum.einklauncher.ui.gestures.GestureScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.ScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.index.LetterIndexBar
import com.elvisgastelum.einklauncher.ui.paging.PageDots
import com.elvisgastelum.einklauncher.ui.search.EnterAction
import com.elvisgastelum.einklauncher.ui.search.LAUNCHER_SETTINGS_LABEL
import com.elvisgastelum.einklauncher.ui.search.NO_APPS_MATCH_TEXT
import com.elvisgastelum.einklauncher.ui.search.SearchField
import com.elvisgastelum.einklauncher.ui.search.searchApps
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the app list root. */
const val APP_LIST_SCREEN_TAG = "app_list_screen"

/** Test tag of the page area (the rows plus the right-edge strip), the target of page gestures. */
const val APP_LIST_PAGE_TAG = "app_list_page"

/** Test tag of the A-Z letter index at the right edge, shown while the query is blank. */
const val APP_LIST_LETTER_INDEX_TAG = "app_list_letter_index"

/** Test tag of the page dots at the right edge, shown while a query is typed. */
const val APP_LIST_PAGE_DOTS_TAG = "app_list_page_dots"

/**
 * Where the design draws page dots on every paged screen, search included: centres 20.5 px from the edge of the
 * 600 px sketch of the 720 px phone, 14 dp at the HiBreak's 276 dpi. Each dot's target is twice as wide, so the
 * dot sits in its middle and the whole target stays on the screen.
 */
private val DOT_CENTRE_FROM_EDGE = 14.dp

private const val ROW_PROBE_SLOT = "rowProbe"
private const val PAGE_SLOT = "page"

/**
 * The paged A-Z list under a search field: [apps] are the visible (not hidden) apps, sorted; [settings] carries the
 * row layout. Only the rows that fit the screen are composed, followed by an "E-Ink Launcher Settings" row that ends
 * the last page (with a query, only when the query matches that label). Pages turn instantly: swipe up is the next
 * page and swipe down the previous one; swipe down on the first page focuses the search field and brings up the
 * keyboard, keeping a typed query. A left-to-right swipe returns home: it closes the list through [onClose] and
 * discards a typed query. A right-to-left swipe and double tap on empty space run the saved gesture bindings
 * (`resolveSwipe` holds these rules for every screen). There are no tap zones and no "n / N" text: with a blank
 * query the right edge shows the A-Z index (the current letter is marked; tap or slide to jump), and while a query
 * is typed it shows page dots instead,
 * drawn where the design draws them. With no app matching, the page says "No apps match", aligned like the rows; the
 * settings row follows it only when the query matches its label.
 * [onPageFlip] is called once per real page change (the refresh controller counts it), never when nothing changed.
 * Nothing scrolls or animates. Typing in the search field filters [apps] (fuzzy, instantly) and returns to page 0;
 * Enter launches or opens Settings only when the result is unambiguous; launching an app (Enter or a row tap) clears
 * the query and returns to the unfiltered first page. Back and Home are handled by navigation.
 *
 * [focusSearch] focuses the search field when the list opens from the Search action; [onSearchFocused] runs
 * right after, so the request is consumed and fires once.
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
    // Letter last picked on the index; it stays highlighted only while its first app is on the current page.
    var selectedLetter by remember { mutableStateOf<Char?>(null) }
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

    LaunchedEffect(measuredRows, shown.size, search.showsSettings) {
        if (measuredRows > 0 && shown.isNotEmpty()) {
            page = Paging.recomputePage(page, measuredRows, shown.size, withSettings = search.showsSettings)
        }
    }

    fun jumpTo(target: Int) {
        val clamped = target.coerceIn(0, (latest[1] - 1).coerceAtLeast(0))
        if (clamped != Paging.clampPage(page, latest[1])) {
            page = clamped
            onPageFlip()
        }
    }

    fun flip(delta: Int) {
        val current = Paging.clampPage(page, latest[1])
        val target = current + delta
        if (target in 0 until latest[1]) jumpTo(target)
    }

    val next = { flip(1) }
    val previous = { flip(-1) }

    // A left-to-right swipe closes the list to home and discards a typed query.
    fun close() {
        if (query.isNotEmpty()) {
            query = ""
            page = 0
        }
        onClose()
    }

    // Swipe down on the first page: the keyboard is asked for too, as the field may already hold focus with it hidden.
    val keyboard = LocalSoftwareKeyboardController.current
    fun focusSearchField() {
        searchFocus.requestFocus()
        keyboard?.show()
    }

    val screenGestures = ScreenGestures(
        GestureScreen.AppList,
        onGoHome = { close() },
        onFocusSearch = { focusSearchField() },
    )

    // Launching clears the search so the launcher returns to the unfiltered first page.
    fun launch(app: AppEntry) {
        if (query.isNotEmpty()) {
            query = ""
            page = 0
        }
        onLaunch(app)
    }

    ProvideScreenGestures(screenGestures) {
        Column(
            modifier
                .fillMaxSize()
                .testTag(APP_LIST_SCREEN_TAG)
                .padding(start = EInkTheme.spacing.M, top = EInkTheme.spacing.M, bottom = EInkTheme.spacing.M),
        ) {
            SearchField(
                modifier = Modifier.padding(end = EInkTheme.spacing.M),
                focusRequester = searchFocus,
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
                    Box(Modifier.clearAndSetSemantics {}) { LauncherAppRow(label = "Ag", layout = settings.appRowLayout, onClick = {}) }
                }.maxOfOrNull { it.measure(Constraints(maxWidth = width)).height } ?: 0
                val rows = Paging.rowsPerPage(height, rowHeight)
                val firstRowHeight = rowHeight.toDp()
                val pageCount = Paging.pageCount(shown.size, rows, withSettings = search.showsSettings)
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
                            .launcherGestures(
                                onNextPage = next,
                                onPreviousPage = previous,
                                isFirstPage = { Paging.clampPage(page, latest[1]) == 0 },
                            ),
                    ) {
                        val noMatch = query.isNotBlank() && shown.isEmpty()
                        PageRows(
                            // Design 04: the no-match page holds the message, with the settings row under it only
                            // when the query matches its label.
                            entries = Paging.pageEntries(shown, currentPage, rows, withSettings = search.showsSettings),
                            showNoMatch = noMatch,
                            layout = settings.appRowLayout,
                            onLaunch = { launch(it) },
                            onLongPress = onLongPress,
                            onOpenSettings = onOpenSettings,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(end = EInkTheme.spacing.M),
                        )
                        if (query.isBlank()) {
                            val labels = shown.map { it.label }
                            LetterIndexBar(
                                letters = LetterIndex.letters(labels),
                                currentLetter = selectedLetter
                                    ?.takeIf { LetterIndex.pageForLetter(labels, it, rows) == currentPage }
                                    ?: LetterIndex.currentLetter(labels, currentPage, rows),
                                onLetterSelected = { letter ->
                                    selectedLetter = letter
                                    LetterIndex.pageForLetter(labels, letter, rows)?.let { jumpTo(it) }
                                },
                                modifier = Modifier.testTag(APP_LIST_LETTER_INDEX_TAG),
                                firstRowHeight = firstRowHeight,
                            )
                        } else {
                            // The dots keep the index's 48 dp column, so the rows keep their width; their targets fill
                            // its outer part, which puts every dot's centre where the design draws it.
                            PageDots(
                                currentPage,
                                pageCount,
                                onPageSelected = { jumpTo(it) },
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(start = EInkTheme.sizes.MinTouchTarget - DOT_CENTRE_FROM_EDGE * 2)
                                    .testTag(APP_LIST_PAGE_DOTS_TAG),
                                targetWidth = DOT_CENTRE_FROM_EDGE * 2,
                            )
                        }
                    }
                }.map { it.measure(Constraints.fixed(width, height)) }

                layout(width, height) {
                    pagePlaceables.forEach { it.place(0, 0) }
                }
            }
        }
    }
}

/** The rows of one page, top-aligned; the "No apps match" message is aligned like the rows. */
@Composable
private fun PageRows(
    entries: List<PageEntry<AppEntry>>,
    showNoMatch: Boolean,
    layout: AppRowLayout,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (showNoMatch) {
            Text(
                text = NO_APPS_MATCH_TEXT,
                modifier = Modifier.fillMaxWidth(),
                style = EInkTheme.typography.body,
                color = EInkTheme.colors.content,
                textAlign = if (layout == AppRowLayout.CENTERED) TextAlign.Center else TextAlign.Start,
            )
        }
        entries.forEach { entry ->
            when (entry) {
                is PageEntry.App -> LauncherAppRow(
                    label = entry.app.label,
                    layout = layout,
                    onClick = { onLaunch(entry.app) },
                    onLongClick = { onLongPress(entry.app) },
                )
                PageEntry.Settings -> LauncherAppRow(label = LAUNCHER_SETTINGS_LABEL, layout = layout, onClick = onOpenSettings)
            }
        }
    }
}
