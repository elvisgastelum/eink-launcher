package com.elvisgastelum.einklauncher.ui.paging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageDotBandsTest {
    @Test
    fun `dots are centred as a group at whole multiples of the pitch`() {
        assertEquals(listOf(2, 40, 78), pageDotTops(100, 3, 20, 38f))
    }

    @Test
    fun `a fractional pitch rounds each multiple, not the gap`() {
        assertEquals(listOf(2, 40, 78), pageDotTops(100, 3, 21, 37.95f))
    }

    @Test
    fun `no dots give no tops`() {
        assertTrue(pageDotTops(48, 0, 20, 38f).isEmpty())
    }

    @Test
    fun `each band reaches halfway to the next dot and the ends reach the strip's ends`() {
        assertEquals(listOf(0, 31, 69, 100), pageDotBandEdges(listOf(2, 40, 78), 20, 100))
    }

    @Test
    fun `one dot takes the whole strip`() {
        assertEquals(listOf(0, 48), pageDotBandEdges(listOf(14), 20, 48))
    }

    @Test
    fun `two dots in a strip taller than the group split it at the middle`() {
        assertEquals(listOf(0, 43, 84), pageDotBandEdges(pageDotTops(84, 2, 21, 38f), 21, 84))
    }
}
