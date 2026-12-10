package com.elvisgastelum.einklauncher.domain.search

import java.text.Normalizer
import java.util.Locale

/** Diacritic- and case-insensitive app search with typo tolerance. Pure Kotlin, no Android. */
object FuzzyMatcher {
    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val WHITESPACE = Regex("\\s+")
    private val WORD_SEPARATORS = Regex("[^\\p{L}\\p{N}]+")
    private const val MIN_FUZZY_LENGTH = 3
    private const val LONG_QUERY_LENGTH = 6

    /** Lowercases, strips diacritics, trims and collapses whitespace: "  Café  Ñandú " -> "cafe nandu". */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
            .trim()
            .replace(WHITESPACE, " ")

    /**
     * Visible [items] matching [query], best first: by [MatchKind], then edit distance (fuzzy only),
     * then normalized label, then input order. Hidden items are never returned.
     */
    fun <K> match(query: String, items: List<SearchItem<K>>): List<SearchResult<K>> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val ranked = ArrayList<Ranked<K>>()
        items.forEachIndexed { index, item ->
            if (item.hidden) return@forEachIndexed
            val label = normalize(item.label)
            val (kind, distance) = classify(q, label) ?: return@forEachIndexed
            ranked += Ranked(SearchResult(item, kind), distance, label, index)
        }
        return ranked
            .sortedWith(
                compareBy<Ranked<K>> { it.result.kind }
                    .thenBy { it.distance }
                    .thenBy { it.label }
                    .thenBy { it.index },
            )
            .map { it.result }
    }

    private class Ranked<K>(
        val result: SearchResult<K>,
        val distance: Int,
        val label: String,
        val index: Int,
    )

    private fun classify(q: String, l: String): Pair<MatchKind, Int>? {
        if (l == q) return MatchKind.EXACT to 0
        if (l.startsWith(q)) return MatchKind.PREFIX to 0
        if (hasWordPrefix(q, l)) return MatchKind.WORD_PREFIX to 0
        if (l.contains(q)) return MatchKind.SUBSTRING to 0
        val distance = fuzzyDistance(q, l) ?: return null
        return MatchKind.FUZZY to distance
    }

    private fun hasWordPrefix(q: String, l: String): Boolean {
        var i = l.indexOf(q, 1)
        while (i > 0) {
            if (!l[i - 1].isLetterOrDigit()) return true
            i = l.indexOf(q, i + 1)
        }
        return false
    }

    private fun fuzzyDistance(q: String, l: String): Int? {
        if (q.length < MIN_FUZZY_LENGTH) return null
        val allowed = if (q.length >= LONG_QUERY_LENGTH) 2 else 1
        val words = l.split(WORD_SEPARATORS).filter { it.isNotEmpty() }
        var best = Int.MAX_VALUE
        for (source in listOf(l) + words) {
            best = minOf(best, osaDistance(q, source))
            for (len in (q.length - 1)..(q.length + 1)) {
                val n = minOf(len, source.length)
                if (n > 0) best = minOf(best, osaDistance(q, source.substring(0, n)))
            }
        }
        return best.takeIf { it <= allowed }
    }

    /** Optimal string alignment distance: Levenshtein plus adjacent transposition. */
    private fun osaDistance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = minOf(v, d[i - 2][j - 2] + 1)
                }
                d[i][j] = v
            }
        }
        return d[a.length][b.length]
    }
}
