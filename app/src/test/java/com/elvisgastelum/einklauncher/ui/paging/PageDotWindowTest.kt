package com.elvisgastelum.einklauncher.ui.paging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageDotWindowTest {
    @Test
    fun `pages that fit give the full range`() {
        assertEquals(0 until 5, pageDotWindow(2, 5, 10))
        assertEquals(0 until 5, pageDotWindow(0, 5, 5))
    }

    @Test
    fun `30 pages with 10 visible give a clamped window containing the current page`() {
        listOf(0, 15, 29).forEach { current ->
            val window = pageDotWindow(current, 30, 10)
            assertEquals(10, window.count())
            assertTrue(current in window)
            assertTrue(window.first >= 0 && window.last <= 29)
        }
        assertEquals(0..9, pageDotWindow(0, 30, 10))
        assertEquals(20..29, pageDotWindow(29, 30, 10))
    }

    @Test
    fun `walking by the window edges reaches every page`() {
        listOf(2, 3, 10).forEach { size ->
            var current = 0
            var steps = 0
            while (current != 29 && steps < 30) {
                val window = pageDotWindow(current, 30, size)
                assertEquals(size, window.count())
                assertTrue(current in window)
                current = window.last
                steps++
            }
            assertEquals("size $size forward", 29, current)
            assertTrue("size $size forward steps", steps <= 30)
        }
        listOf(3, 10).forEach { size ->
            var current = 29
            var steps = 0
            while (current != 0 && steps < 30) {
                val window = pageDotWindow(current, 30, size)
                assertEquals(size, window.count())
                assertTrue(current in window)
                current = window.first
                steps++
            }
            assertEquals("size $size backward", 0, current)
            assertTrue("size $size backward steps", steps <= 30)
        }
    }

    @Test
    fun `zero visible still shows one page`() {
        val window = pageDotWindow(7, 30, 0)
        assertEquals(1, window.count())
        assertTrue(7 in window)
    }

    @Test
    fun `no pages gives an empty range`() {
        assertTrue(pageDotWindow(0, 0, 10).isEmpty())
    }

    @Test
    fun `description is one based`() {
        assertEquals("Page 3 of 30", pageDotDescription(2, 30))
    }
}
