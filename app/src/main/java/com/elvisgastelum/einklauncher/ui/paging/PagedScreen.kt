package com.elvisgastelum.einklauncher.ui.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * A screen of [pageCount] pages showing [content] for [currentPage] with [PageDots] at the right edge.
 * State is hoisted: [onPageChange] is called once per real change (never past either end). Page turns
 * go through the `launcherGestures` arbiter: swipe up is the next page, swipe down the previous one,
 * and swipe down on the first page calls [onSwipeDownOnFirstPage] when given.
 *
 * The content always fills the whole screen, with one page or several. The dots are drawn over its
 * right edge, in a strip as wide as the screen edge margin (`EInkTheme.spacing.M`): every caller pads
 * its content by that margin at the end, so the dot targets sit inside the margin and never cover a row. Each
 * dot keeps a 48 dp tall target and is drawn where the design draws it, its centre [DOT_CENTRE_FROM_EDGE] from the
 * edge. The dots add no insets of their own: the app shell keeps every screen inside the safe area, so they sit at
 * its right edge.
 */
@Composable
fun PagedScreen(
    pageCount: Int,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onSwipeDownOnFirstPage: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    content: @Composable BoxScope.(page: Int) -> Unit,
) {
    val page = Paging.clampPage(currentPage, pageCount)
    Box(
        modifier
            .fillMaxSize()
            .testTag("pagedScreen")
            .launcherGestures(
                onNextPage = { if (page < pageCount - 1) onPageChange(page + 1) },
                onPreviousPage = {
                    if (page > 0) onPageChange(page - 1) else onSwipeDownOnFirstPage?.invoke()
                },
                onLongPress = onLongPress,
            ),
    ) {
        Box(Modifier.fillMaxSize()) { content(page) }
        if (pageCount > 1) {
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().testTag("pageDots")) {
                PageDots(
                    page,
                    pageCount,
                    onPageSelected = onPageChange,
                    Modifier.fillMaxHeight(),
                    targetWidth = EInkTheme.spacing.M,
                    dotCentreFromEnd = DOT_CENTRE_FROM_EDGE,
                )
            }
        }
    }
}

/**
 * Where every paged screen of the design draws its dots: centres 20.5 px from the edge of the 600 px sketch of the
 * 720 px phone, 24.6 px on the phone, 14 dp at its 276 dpi. The 8 dp dot reaches 2 dp past the 16 dp margin.
 */
private val DOT_CENTRE_FROM_EDGE = 14.dp
