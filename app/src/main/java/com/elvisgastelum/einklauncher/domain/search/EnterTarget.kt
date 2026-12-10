package com.elvisgastelum.einklauncher.domain.search

/**
 * The item Enter should open for ranked [results], or null when Enter must do nothing.
 *
 * Never picks arbitrarily: duplicate top labels, weak matches among several results and
 * non-exact settings matches all yield null. A hidden item is never targeted.
 */
fun <K> enterTarget(results: List<SearchResult<K>>): SearchItem<K>? {
    val top = results.firstOrNull() ?: return null
    if (top.item.hidden) return null
    if (results.size >= 2 &&
        FuzzyMatcher.normalize(results[1].item.label) == FuzzyMatcher.normalize(top.item.label)
    ) {
        return null
    }
    if (top.item.isSettings) return top.item.takeIf { top.kind == MatchKind.EXACT }
    if (results.size == 1) return top.item
    return top.item.takeIf { top.kind == MatchKind.EXACT || top.kind == MatchKind.PREFIX }
}
