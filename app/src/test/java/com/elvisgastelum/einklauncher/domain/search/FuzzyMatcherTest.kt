package com.elvisgastelum.einklauncher.domain.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyMatcherTest {

    private fun item(
        key: String,
        label: String,
        hidden: Boolean = false,
        isSettings: Boolean = false,
    ) = SearchItem(key, label, hidden, isSettings)

    private fun keys(results: List<SearchResult<String>>) = results.map { it.item.key }

    private fun kindOf(query: String, label: String): MatchKind? =
        FuzzyMatcher.match(query, listOf(item("k", label))).singleOrNull()?.kind

    // normalize

    @Test
    fun normalizeLowercasesStripsDiacriticsAndCollapsesWhitespace() {
        assertEquals("cafe nandu", FuzzyMatcher.normalize("  Café  Ñandú "))
    }

    @Test
    fun normalizeLowercasesText() {
        assertEquals("hello world", FuzzyMatcher.normalize("HeLLo WORLD"))
    }

    @Test
    fun normalizeRemovesDiacritics() {
        assertEquals("aeiou", FuzzyMatcher.normalize("ÀÉÎõü"))
    }

    @Test
    fun normalizeCollapsesMixedWhitespaceRuns() {
        assertEquals("a b c", FuzzyMatcher.normalize(" a \t b\n\n c "))
    }

    // case and diacritic insensitivity

    @Test
    fun matchIsCaseInsensitive() {
        assertEquals(MatchKind.EXACT, kindOf("CALENDAR", "calendar"))
        assertEquals(MatchKind.EXACT, kindOf("calendar", "CALENDAR"))
    }

    @Test
    fun plainQueryFindsAccentedLabel() {
        assertEquals(MatchKind.EXACT, kindOf("cafe", "Café"))
    }

    @Test
    fun accentedQueryFindsPlainLabel() {
        assertEquals(MatchKind.EXACT, kindOf("café", "Cafe"))
    }

    // each kind

    @Test
    fun detectsExact() {
        assertEquals(MatchKind.EXACT, kindOf("maps", "Maps"))
    }

    @Test
    fun detectsPrefix() {
        assertEquals(MatchKind.PREFIX, kindOf("ma", "Maps"))
    }

    @Test
    fun detectsWordPrefixAfterSpace() {
        assertEquals(MatchKind.WORD_PREFIX, kindOf("maps", "Google Maps"))
    }

    @Test
    fun detectsWordPrefixAfterHyphen() {
        assertEquals(MatchKind.WORD_PREFIX, kindOf("reader", "e-Reader"))
    }

    @Test
    fun detectsWordPrefixAfterUnderscore() {
        assertEquals(MatchKind.WORD_PREFIX, kindOf("app", "my_app"))
    }

    @Test
    fun detectsSubstring() {
        assertEquals(MatchKind.SUBSTRING, kindOf("end", "Calendar"))
    }

    @Test
    fun detectsFuzzy() {
        assertEquals(MatchKind.FUZZY, kindOf("calender", "Calendar"))
    }

    @Test
    fun prefixWithoutTypoIsPrefixNotFuzzy() {
        assertEquals(MatchKind.PREFIX, kindOf("calen", "Calendar"))
    }

    // ranking

    @Test
    fun ranksExactThenPrefixThenWordPrefixThenSubstringThenFuzzy() {
        val items = listOf(
            item("fuzzy", "Mop"),
            item("substring", "Roadmap"),
            item("word", "Google Map"),
            item("prefix", "Maps Pro"),
            item("exact", "Map"),
        )

        val results = FuzzyMatcher.match("map", items)

        assertEquals(listOf("exact", "prefix", "word", "substring", "fuzzy"), keys(results))
        assertEquals(
            listOf(
                MatchKind.EXACT,
                MatchKind.PREFIX,
                MatchKind.WORD_PREFIX,
                MatchKind.SUBSTRING,
                MatchKind.FUZZY,
            ),
            results.map { it.kind },
        )
    }

    @Test
    fun fuzzyResultsAreOrderedByDistanceBeforeLabel() {
        // "clendar" -> "Calendar" is 1 edit; -> "Bklendar" is 2 edits, though "bklendar" sorts first by label.
        val items = listOf(item("far", "Bklendar"), item("near", "Calendar"))

        val results = FuzzyMatcher.match("clendar", items)

        assertEquals(listOf("near", "far"), keys(results))
        assertEquals(listOf(MatchKind.FUZZY, MatchKind.FUZZY), results.map { it.kind })
    }

    @Test
    fun tiesAreOrderedByNormalizedLabel() {
        val items = listOf(item("b", "Beta app"), item("a", "Alpha app"))

        val results = FuzzyMatcher.match("app", items)

        assertEquals(listOf("a", "b"), keys(results))
        assertEquals(listOf(MatchKind.WORD_PREFIX, MatchKind.WORD_PREFIX), results.map { it.kind })
    }

    @Test
    fun identicalLabelsKeepInputOrder() {
        val forward = FuzzyMatcher.match("notes", listOf(item("k1", "Notes"), item("k2", "Notes")))
        val reversed = FuzzyMatcher.match("notes", listOf(item("k2", "Notes"), item("k1", "Notes")))

        assertEquals(listOf("k1", "k2"), keys(forward))
        assertEquals(listOf("k2", "k1"), keys(reversed))
    }

    // hidden

    @Test
    fun hiddenItemsAreNeverReturnedEvenOnExactMatch() {
        val items = listOf(item("h", "Maps", hidden = true))

        assertTrue(FuzzyMatcher.match("maps", items).isEmpty())
    }

    @Test
    fun hiddenItemsAreSkippedWhileVisibleOnesRemain() {
        val items = listOf(item("h", "Maps", hidden = true), item("v", "Maps Pro"))

        assertEquals(listOf("v"), keys(FuzzyMatcher.match("maps", items)))
    }

    // blank, short, no match

    @Test
    fun blankQueryReturnsEmpty() {
        val items = listOf(item("a", "Calendar"))

        assertTrue(FuzzyMatcher.match("", items).isEmpty())
    }

    @Test
    fun whitespaceQueryReturnsEmpty() {
        val items = listOf(item("a", "Calendar"))

        assertTrue(FuzzyMatcher.match("   \t ", items).isEmpty())
    }

    @Test
    fun shortQueryGetsNoFuzzyMatch() {
        assertTrue(FuzzyMatcher.match("cx", listOf(item("a", "Calendar"))).isEmpty())
        assertTrue(FuzzyMatcher.match("mp", listOf(item("a", "Maps"))).isEmpty())
    }

    @Test
    fun shortQueryStillMatchesAsPrefix() {
        assertEquals(MatchKind.PREFIX, kindOf("ca", "Calendar"))
    }

    @Test
    fun noMatchReturnsEmpty() {
        assertTrue(FuzzyMatcher.match("zzzz", listOf(item("a", "Calendar"))).isEmpty())
    }

    // typo examples

    @Test
    fun calendarToleratesTypos() {
        assertEquals(MatchKind.FUZZY, kindOf("calender", "Calendar"))
        assertEquals(MatchKind.FUZZY, kindOf("calnedar", "Calendar"))
        assertEquals(MatchKind.FUZZY, kindOf("clendar", "Calendar"))
    }

    @Test
    fun settingsToleratesTypos() {
        assertEquals(MatchKind.FUZZY, kindOf("setings", "Settings"))
        assertEquals(MatchKind.FUZZY, kindOf("settigns", "Settings"))
    }

    @Test
    fun unrelatedThreeLetterQueryDoesNotMatch() {
        assertTrue(FuzzyMatcher.match("xyz", listOf(item("a", "Calendar"))).isEmpty())
    }

    // settings

    @Test
    fun settingsItemIsMatchedLikeAnyOtherItem() {
        val settings = item("settings", "Settings", isSettings = true)

        val results = FuzzyMatcher.match("sett", listOf(settings))

        assertEquals(1, results.size)
        assertEquals(MatchKind.PREFIX, results[0].kind)
        assertEquals(settings, results[0].item)
    }
}
