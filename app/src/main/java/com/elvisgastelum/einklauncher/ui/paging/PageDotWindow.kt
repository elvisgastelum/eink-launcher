package com.elvisgastelum.einklauncher.ui.paging

/**
 * The pages whose dots are shown: all of them when [pageCount] fits in [maxVisible], otherwise a
 * contiguous window of `max(1, maxVisible)` pages roughly centered on [currentPage], clamped to the
 * page range and always containing the (clamped) current page. Empty when [pageCount] is not positive.
 *
 * With 3 or more dots the window always includes both neighbours of the current page, so every page
 * is reachable by dots alone. With 2 dots only the forward neighbour is included, and with 1 dot
 * neither is; swipes still reach every page.
 */
fun pageDotWindow(currentPage: Int, pageCount: Int, maxVisible: Int): IntRange {
    if (pageCount <= 0) return IntRange.EMPTY
    val size = maxOf(1, maxVisible)
    if (pageCount <= size) return 0 until pageCount
    val current = currentPage.coerceIn(0, pageCount - 1)
    val start = (current - (size - 1) / 2).coerceIn(0, pageCount - size)
    return start until start + size
}

/** The spoken description of the dot for the 0-based [page], for example "Page 3 of 30". */
fun pageDotDescription(page: Int, pageCount: Int): String = "Page ${page + 1} of $pageCount"
