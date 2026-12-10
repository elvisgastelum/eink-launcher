package com.elvisgastelum.einklauncher.ui.settings.about

/**
 * Greedy page split of [lineCount] measured text lines into contiguous ranges whose height
 * (bottom of the last line minus top of the first) is at most [maxHeightPx]. Every page holds at least
 * one line, even when that line alone is taller than [maxHeightPx]; the ranges cover 0 until [lineCount].
 */
internal fun pageLineRanges(
    lineCount: Int,
    lineTop: (Int) -> Float,
    lineBottom: (Int) -> Float,
    maxHeightPx: Float,
): List<IntRange> {
    val pages = mutableListOf<IntRange>()
    var first = 0
    while (first < lineCount) {
        val top = lineTop(first)
        var last = first
        while (last + 1 < lineCount && lineBottom(last + 1) - top <= maxHeightPx) last++
        pages += first..last
        first = last + 1
    }
    return pages
}
