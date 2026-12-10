package com.elvisgastelum.einklauncher.domain.search

/** A matched [item] together with the best [kind] of match it got. */
data class SearchResult<K>(
    val item: SearchItem<K>,
    val kind: MatchKind,
)
