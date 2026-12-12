package com.elvisgastelum.einklauncher.lan

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanPagesTest {

    @Test
    fun sizesUseDecimalUnitsWithOneDecimalBelowTen() {
        mapOf(
            0L to "0 B",
            999L to "999 B",
            1_000L to "1.0 KB",
            9_940L to "9.9 KB",
            9_960L to "10 KB",
            340_000L to "340 KB",
            880_000L to "880 KB",
            999_400L to "999 KB",
            999_999L to "1.0 MB",
            1_200_000L to "1.2 MB",
            12_345_678L to "12 MB",
            3_000_000_000L to "3.0 GB",
        ).forEach { (bytes, text) -> assertEquals("$bytes", text, LanPages.formatSize(bytes)) }
    }

    @Test
    fun datesShowTheYearOnlyWhenItIsNotThisYear() {
        val pages = LanPages("E-Ink Launcher", Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC))
        assertEquals("Dec 9", pages.formatDate(Instant.parse("2026-12-09T10:00:00Z").toEpochMilli()))
        assertEquals("Nov 30", pages.formatDate(Instant.parse("2026-11-30T23:59:00Z").toEpochMilli()))
        assertEquals("Mar 4, 2025", pages.formatDate(Instant.parse("2025-03-04T10:00:00Z").toEpochMilli()))
    }

    @Test
    fun datesUseThePhonesTimeZone() {
        val zone = ZoneId.of("America/Los_Angeles")
        val pages = LanPages("E-Ink Launcher", Clock.fixed(Instant.parse("2026-12-10T20:00:00Z"), zone))
        assertEquals("Dec 9", pages.formatDate(Instant.parse("2026-12-10T02:00:00Z").toEpochMilli()))
    }

    @Test
    fun escapeCoversEveryHtmlSpecialCharacter() {
        assertEquals("&lt;a href=&quot;x&quot;&gt;&#39;&amp;", LanPages.escape("<a href=\"x\">'&"))
    }

    @Test
    fun anUnreadableFolderShowsItsNoticeWithoutNewFolderOrUpload() {
        val html = pagesAt().filesPage(listOf("Locked"), null)
        assertTrue(html, html.contains("Android doesn't let apps read this folder."))
        assertFalse(html, html.contains("""id="new-folder""""))
        assertFalse(html, html.contains("""id="upload""""))
        assertFalse(html, html.contains("""id="drop""""))
    }

    @Test
    fun aReadableFolderStillOffersNewFolderAndUpload() {
        val html = pagesAt().filesPage(listOf("Books"), emptyList())
        assertTrue(html, html.contains("""id="new-folder""""))
        assertTrue(html, html.contains("""id="upload""""))
        assertTrue(html, html.contains("""id="drop""""))
    }

    private fun pagesAt() =
        LanPages("E-Ink Launcher", Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC))
}
