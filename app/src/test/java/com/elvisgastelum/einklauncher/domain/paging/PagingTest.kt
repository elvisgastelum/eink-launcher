package com.elvisgastelum.einklauncher.domain.paging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PagingTest {

    private fun apps(count: Int): List<String> = List(count) { "a$it" }

    @Test
    fun settingsRowOnlyWithZeroAppsIsOnePage() {
        assertEquals(1, Paging.pageCount(0, 10))
        assertEquals(listOf(PageEntry.Settings), Paging.pageEntries(emptyList<String>(), 0, 10))
    }

    @Test
    fun rowsPerPageIsFloorOfHeightOverRowHeightWithMinimumOne() {
        assertEquals(10, Paging.rowsPerPage(1000, 96))
        assertEquals(9, Paging.rowsPerPage(959, 96))
        assertEquals(1, Paging.rowsPerPage(50, 96))
        assertEquals(1, Paging.rowsPerPage(0, 96))
        assertEquals(1, Paging.rowsPerPage(1000, 0))
    }

    @Test
    fun exactMultipleFillsPagesWithSettingsLast() {
        val apps = apps(9)
        assertEquals(2, Paging.pageCount(apps.size, 5))

        val page1 = Paging.pageEntries(apps, 1, 5)
        assertEquals(5, page1.size)
        assertEquals(PageEntry.Settings, page1.last())

        val page0 = Paging.pageEntries(apps, 0, 5)
        assertEquals((0..4).map { PageEntry.App("a$it") }, page0)
    }

    @Test
    fun partialLastPage() {
        val apps = apps(12)
        assertEquals(13, Paging.itemCount(apps.size))
        assertEquals(3, Paging.pageCount(apps.size, 5))
        assertEquals(
            listOf(PageEntry.App("a10"), PageEntry.App("a11"), PageEntry.Settings),
            Paging.pageEntries(apps, 2, 5),
        )
    }

    @Test
    fun twoHundredFiftyApps() {
        val apps = apps(250)
        assertEquals(21, Paging.pageCount(apps.size, 12))

        val pages = (0 until 21).map { Paging.pageEntries(apps, it, 12) }
        assertEquals(11, pages[20].size)
        assertEquals(PageEntry.Settings, pages[20].last())
        pages.dropLast(1).forEach { assertEquals(12, it.size) }

        val expected = apps.map<String, PageEntry<String>> { PageEntry.App(it) } + listOf(PageEntry.Settings)
        assertEquals(expected, pages.flatten())
        assertEquals(1, pages.flatten().count { it == PageEntry.Settings })
    }

    @Test
    fun heightShrinkKeepsPageInRange() {
        val appCount = 40

        // Shrinking adds pages, so the current page is still in range and stays.
        val shrunk = Paging.recomputePage(3, 4, appCount)
        assertEquals(3, shrunk)
        assertTrue(shrunk < Paging.pageCount(appCount, 4))

        // Growing removes pages: a page past the new end is clamped to the last page.
        assertEquals(2, Paging.recomputePage(10, 20, appCount))

        assertEquals(2, Paging.clampPage(99, 3))
        assertEquals(0, Paging.clampPage(-1, 3))
    }

    @Test
    fun openingAndClosingTheKeyboardKeepsTheCurrentPage() {
        val keyboardOpen = Paging.recomputePage(1, 4, 40)
        assertEquals(1, Paging.recomputePage(keyboardOpen, 10, 40))
    }

    @Test
    fun withoutSettingsTheListHoldsOnlyTheApps() {
        assertEquals(5, Paging.itemCount(5, withSettings = false))
        assertEquals(1, Paging.pageCount(0, 10, withSettings = false))
        assertTrue(Paging.pageEntries(emptyList<String>(), 0, 10, withSettings = false).isEmpty())
    }

    @Test
    fun withoutSettingsNoPageHoldsTheRowAndPagesFollowTheApps() {
        val apps = apps(10)
        assertEquals(2, Paging.pageCount(apps.size, 5, withSettings = false))
        assertEquals(3, Paging.pageCount(apps.size, 5))

        val pages = (0 until 2).map { Paging.pageEntries(apps, it, 5, withSettings = false) }
        assertTrue(pages.flatten().none { it == PageEntry.Settings })
        assertEquals(apps.map { PageEntry.App(it) }, pages.flatten())
    }

    @Test
    fun recomputePageWithoutSettingsClampsToTheShorterList() {
        assertEquals(1, Paging.recomputePage(2, 5, 10, withSettings = false))
    }
}
