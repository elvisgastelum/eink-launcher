package com.elvisgastelum.einklauncher.domain.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnterTargetTest {

    private fun item(
        key: String,
        label: String,
        hidden: Boolean = false,
        isSettings: Boolean = false,
    ) = SearchItem(key, label, hidden, isSettings)

    private fun result(item: SearchItem<String>, kind: MatchKind) = SearchResult(item, kind)

    @Test
    fun emptyResultsHaveNoTarget() {
        assertNull(enterTarget(emptyList<SearchResult<String>>()))
    }

    @Test
    fun singleResultOfAnyKindIsTheTarget() {
        for (kind in MatchKind.values()) {
            val only = item("a", "Calendar")

            assertEquals("kind $kind", only, enterTarget(listOf(result(only, kind))))
        }
    }

    @Test
    fun exactTopWithOthersIsTheTarget() {
        val top = item("a", "Maps")
        val other = item("b", "Maps Pro")

        val target = enterTarget(listOf(result(top, MatchKind.EXACT), result(other, MatchKind.PREFIX)))

        assertEquals(top, target)
    }

    @Test
    fun prefixTopWithOthersIsTheTarget() {
        val top = item("a", "Maps")
        val other = item("b", "Google Maps")

        val target = enterTarget(listOf(result(top, MatchKind.PREFIX), result(other, MatchKind.WORD_PREFIX)))

        assertEquals(top, target)
    }

    @Test
    fun wordPrefixTopWithOthersHasNoTarget() {
        val results = listOf(
            result(item("a", "Google Maps"), MatchKind.WORD_PREFIX),
            result(item("b", "Roadmap"), MatchKind.SUBSTRING),
        )

        assertNull(enterTarget(results))
    }

    @Test
    fun substringTopWithOthersHasNoTarget() {
        val results = listOf(
            result(item("a", "Roadmap"), MatchKind.SUBSTRING),
            result(item("b", "Mop"), MatchKind.FUZZY),
        )

        assertNull(enterTarget(results))
    }

    @Test
    fun fuzzyTopWithOthersHasNoTarget() {
        val results = listOf(
            result(item("a", "Calendar"), MatchKind.FUZZY),
            result(item("b", "Calendly"), MatchKind.FUZZY),
        )

        assertNull(enterTarget(results))
    }

    // settings

    @Test
    fun settingsExactSingleResultIsTheTarget() {
        val settings = item("settings", "Settings", isSettings = true)

        assertEquals(settings, enterTarget(listOf(result(settings, MatchKind.EXACT))))
    }

    @Test
    fun settingsExactTopAmongSeveralIsTheTarget() {
        val settings = item("settings", "Settings", isSettings = true)
        val other = item("helper", "Settings Helper")

        val target = enterTarget(listOf(result(settings, MatchKind.EXACT), result(other, MatchKind.PREFIX)))

        assertEquals(settings, target)
    }

    @Test
    fun settingsSinglePrefixResultIsTheTarget() {
        val settings = item("settings", "E-Ink Launcher Settings", isSettings = true)

        assertEquals(settings, enterTarget(listOf(result(settings, MatchKind.PREFIX))))
    }

    @Test
    fun settingsSingleFuzzyResultIsTheTarget() {
        val settings = item("settings", "E-Ink Launcher Settings", isSettings = true)

        assertEquals(settings, enterTarget(listOf(result(settings, MatchKind.FUZZY))))
    }

    @Test
    fun settingsNonExactTopAmongSeveralDoesNotFallThroughToSecond() {
        val settings = item("settings", "Settings", isSettings = true)
        val other = item("settle", "Settle")

        val target = enterTarget(listOf(result(settings, MatchKind.PREFIX), result(other, MatchKind.PREFIX)))

        assertNull(target)
    }

    // duplicates

    @Test
    fun duplicateNormalizedLabelsOnTopHaveNoTarget() {
        val results = listOf(
            result(item("k1", "Notes"), MatchKind.EXACT),
            result(item("k2", "  notes "), MatchKind.EXACT),
        )

        assertNull(enterTarget(results))
    }

    @Test
    fun settingsItemTiedWithAppOfSameLabelHasNoTarget() {
        val items = listOf(
            item("launcher-settings", "Settings", isSettings = true),
            item("android-settings", "Settings"),
        )

        assertNull(enterTarget(FuzzyMatcher.match("settings", items)))
        assertNull(enterTarget(FuzzyMatcher.match("settings", items.reversed())))
    }

    @Test
    fun duplicateLabelsDifferingOnlyByDiacriticsHaveNoTarget() {
        val results = listOf(
            result(item("k1", "Café"), MatchKind.EXACT),
            result(item("k2", "Cafe"), MatchKind.EXACT),
        )

        assertNull(enterTarget(results))
    }

    // hidden

    @Test
    fun hiddenTopItemIsNeverTheTarget() {
        val hidden = item("h", "Maps", hidden = true)

        assertNull(enterTarget(listOf(result(hidden, MatchKind.EXACT))))
    }

    @Test
    fun hiddenItemIsNeverTargetedEndToEnd() {
        val items = listOf(item("h", "Maps", hidden = true))

        assertNull(enterTarget(FuzzyMatcher.match("maps", items)))
    }

    @Test
    fun visibleItemIsTargetedWhenHiddenExactMatchIsPresent() {
        val visible = item("v", "Maps Pro")
        val items = listOf(item("h", "Maps", hidden = true), visible)

        assertEquals(visible, enterTarget(FuzzyMatcher.match("maps", items)))
    }

    // end to end

    @Test
    fun endToEndExactMatchWinsOverLongerPrefix() {
        val calendar = item("a", "Calendar")
        val items = listOf(item("b", "Calendar Pro"), calendar)

        assertEquals(calendar, enterTarget(FuzzyMatcher.match("calendar", items)))
    }

    @Test
    fun endToEndWordPrefixAmbiguityHasNoTarget() {
        val items = listOf(item("a", "Google Maps"), item("b", "Apple Maps"))

        assertNull(enterTarget(FuzzyMatcher.match("maps", items)))
    }

    @Test
    fun endToEndSingleFuzzyMatchIsTheTarget() {
        val calendar = item("a", "Calendar")

        assertEquals(calendar, enterTarget(FuzzyMatcher.match("calender", listOf(calendar))))
    }

    @Test
    fun endToEndDuplicateLabelsHaveNoTarget() {
        val items = listOf(item("k1", "Notes"), item("k2", "Notes"))

        assertNull(enterTarget(FuzzyMatcher.match("notes", items)))
    }

    @Test
    fun endToEndSettingsPrefixHasNoTargetButExactDoes() {
        val settings = item("settings", "Settings", isSettings = true)
        val items = listOf(item("settle", "Settle"), settings, item("helper", "Settings Helper"))

        assertNull(enterTarget(FuzzyMatcher.match("set", items)))
        assertEquals(settings, enterTarget(FuzzyMatcher.match("settings", items)))
    }
}
