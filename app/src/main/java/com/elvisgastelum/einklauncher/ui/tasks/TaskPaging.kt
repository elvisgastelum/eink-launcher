package com.elvisgastelum.einklauncher.ui.tasks

/**
 * Splits rows of [heightsPx] into pages that each fit [areaHeightPx], in order, as row indexes. A row
 * taller than the area gets a page of its own, so paging always reaches every row. While the area is not
 * measured yet ([areaHeightPx] <= 0) every row is on one page.
 */
internal fun taskPages(heightsPx: List<Int>, areaHeightPx: Int): List<List<Int>> {
    if (heightsPx.isEmpty()) return emptyList()
    if (areaHeightPx <= 0) return listOf(heightsPx.indices.toList())
    val pages = mutableListOf<List<Int>>()
    var page = mutableListOf<Int>()
    var used = 0
    heightsPx.forEachIndexed { index, height ->
        if (page.isNotEmpty() && used + height > areaHeightPx) {
            pages += page
            page = mutableListOf()
            used = 0
        }
        page += index
        used += height
    }
    if (page.isNotEmpty()) pages += page
    return pages
}
