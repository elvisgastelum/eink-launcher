package com.elvisgastelum.einklauncher.domain.search

/** How a query matched a label. Declaration order is the rank, best first. */
enum class MatchKind {
    EXACT,
    PREFIX,
    WORD_PREFIX,
    SUBSTRING,
    FUZZY,
}
