package com.elvisgastelum.einklauncher.ui.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures

/**
 * A screen of [pageCount] pages showing [content] for [currentPage] with [PageDots] at the right edge.
 * State is hoisted: [onPageChange] is called once per real change (never past either end). Page turns
 * go through the `launcherGestures` arbiter: swipe up is the next page, swipe down the previous one,
 * and swipe down on the first page calls [onSwipeDownOnFirstPage] when given. The dots are inset from
 * [gestureInsets] so they stay clear of the system gesture areas.
 */
@Composable
fun PagedScreen(
    pageCount: Int,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onSwipeDownOnFirstPage: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    gestureInsets: WindowInsets = WindowInsets.systemGestures,
    content: @Composable BoxScope.(page: Int) -> Unit,
) {
    val page = Paging.clampPage(currentPage, pageCount)
    Row(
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
        Box(Modifier.weight(1f).fillMaxHeight()) { content(page) }
        if (pageCount > 1) {
            Box(Modifier.testTag("pageDots")) {
                PageDots(
                    page,
                    pageCount,
                    onPageSelected = onPageChange,
                    Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(
                            gestureInsets.only(WindowInsetsSides.End + WindowInsetsSides.Vertical),
                        ),
                )
            }
        }
    }
}
