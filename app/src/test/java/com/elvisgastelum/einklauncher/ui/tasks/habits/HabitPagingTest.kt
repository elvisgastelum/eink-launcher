package com.elvisgastelum.einklauncher.ui.tasks.habits

import org.junit.Assert.assertEquals
import org.junit.Test

class HabitPagingTest {
    @Test
    fun aHeaderMovesToTheNextPageWithItsFirstHabit() {
        // Three rows, then a header and its row: the header fits on the first page, its row does not.
        val headers = listOf(false, false, false, true, false)
        val heights = listOf(10, 10, 10, 5, 10)
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4)), habitPages(headers, heights, 35))
    }

    @Test
    fun withoutHeadersThePagesAreTheTaskPages() {
        val heights = listOf(10, 10, 10, 10)
        assertEquals(listOf(listOf(0, 1, 2), listOf(3)), habitPages(List(4) { false }, heights, 35))
    }

    @Test
    fun aHeaderStaysWithItsHabitWhenBothFit() {
        val headers = listOf(true, false, false, true, false)
        val heights = listOf(5, 10, 10, 5, 10)
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4)), habitPages(headers, heights, 30))
        assertEquals(listOf(listOf(0, 1, 2, 3, 4)), habitPages(headers, heights, 40))
    }

    @Test
    fun aHeaderTooTallToShareAPageWithItsHabitStaysOnItsOwnPage() {
        // A short area (landscape with the keyboard up): the header and its row together would be cut off.
        val headers = listOf(true, false)
        val heights = listOf(5, 10)
        assertEquals(listOf(listOf(0), listOf(1)), habitPages(headers, heights, 12))
    }
}
