package com.elvisgastelum.einklauncher.domain.paging

/** One row on a launcher page. The Settings row is always the last item of the list and counts toward page sizing. */
sealed interface PageEntry<out T> {
    data class App<T>(val app: T) : PageEntry<T>
    data object Settings : PageEntry<Nothing>
}

/** Pure paging arithmetic for the launcher list. Pages are 0-based. */
object Paging {

    /** Rows that fit in [availableHeightPx]: floor(available / row), at least 1; invalid inputs yield 1. */
    fun rowsPerPage(availableHeightPx: Int, rowHeightPx: Int): Int {
        if (rowHeightPx <= 0 || availableHeightPx <= 0) return 1
        return (availableHeightPx / rowHeightPx).coerceAtLeast(1)
    }

    /** Total items in the list: every app plus the trailing Settings row. */
    fun itemCount(appCount: Int): Int = maxOf(appCount, 0) + 1

    /** Number of pages needed for [appCount] apps plus Settings; always at least 1. */
    fun pageCount(appCount: Int, rowsPerPage: Int): Int {
        val rows = rowsPerPage.coerceAtLeast(1)
        val items = itemCount(appCount)
        return ((items + rows - 1) / rows).coerceAtLeast(1)
    }

    /** Clamps a 0-based [page] into the valid range for [pageCount] pages. */
    fun clampPage(page: Int, pageCount: Int): Int = page.coerceIn(0, maxOf(pageCount, 1) - 1)

    /** Entries shown on [page] (clamped first); Settings is the last entry of the last page. */
    fun <T> pageEntries(apps: List<T>, page: Int, rowsPerPage: Int): List<PageEntry<T>> {
        val rows = rowsPerPage.coerceAtLeast(1)
        val clamped = clampPage(page, pageCount(apps.size, rows))
        val total = itemCount(apps.size)
        val start = (clamped.toLong() * rows).coerceAtMost(total.toLong()).toInt()
        val end = (start.toLong() + rows).coerceAtMost(total.toLong()).toInt()
        return List(end - start) { offset ->
            val index = start + offset
            if (index < apps.size) PageEntry.App(apps[index]) else PageEntry.Settings
        }
    }

    /** Page that contains the first item of the current page after the row count changes, clamped to range. */
    fun recomputePage(currentPage: Int, oldRowsPerPage: Int, newRowsPerPage: Int, appCount: Int): Int {
        val firstItem = maxOf(currentPage, 0).toLong() * maxOf(oldRowsPerPage, 1)
        val newPage = (firstItem / maxOf(newRowsPerPage, 1)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return clampPage(newPage, pageCount(appCount, newRowsPerPage))
    }

    /** Human-readable page indicator, e.g. "2 / 7". */
    fun indicatorText(currentPage: Int, pageCount: Int): String = "${currentPage + 1} / $pageCount"
}
