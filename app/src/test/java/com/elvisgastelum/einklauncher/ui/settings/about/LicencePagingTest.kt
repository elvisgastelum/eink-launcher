package com.elvisgastelum.einklauncher.ui.settings.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LicencePagingTest {
    private fun uniform(count: Int, height: Float, max: Float) =
        pageLineRanges(count, { it * height }, { (it + 1) * height }, max)

    private fun assertCovers(ranges: List<IntRange>, lineCount: Int) {
        var next = 0
        ranges.forEach {
            assertEquals(next, it.first)
            assertTrue(it.last >= it.first)
            next = it.last + 1
        }
        assertEquals(lineCount, next)
    }

    @Test
    fun uniformLinesFillEachPage() {
        val ranges = uniform(10, 10f, 35f)
        assertEquals(listOf(0..2, 3..5, 6..8, 9..9), ranges)
    }

    @Test
    fun exactFitIsAllowed() {
        assertEquals(listOf(0..1, 2..3), uniform(4, 10f, 20f))
    }

    @Test
    fun everythingFitsOnOnePage() {
        assertEquals(listOf(0..4), uniform(5, 10f, 1000f))
    }

    @Test
    fun unevenHeightsAreMeasuredNotCounted() {
        val heights = floatArrayOf(10f, 30f, 10f, 10f, 50f, 10f)
        val tops = FloatArray(heights.size).also { for (i in 1 until it.size) it[i] = it[i - 1] + heights[i - 1] }
        val ranges = pageLineRanges(heights.size, { tops[it] }, { tops[it] + heights[it] }, 50f)
        // 10+30+10 = 50 fits; adding 10 does not. Line 3 (10) + line 4 (50) = 60 > 50, so line 3 is alone.
        assertEquals(listOf(0..2, 3..3, 4..4, 5..5), ranges)
        assertCovers(ranges, heights.size)
    }

    @Test
    fun areaSmallerThanOneLineGivesOneLinePerPage() {
        val ranges = uniform(4, 10f, 3f)
        assertEquals(listOf(0..0, 1..1, 2..2, 3..3), ranges)
    }

    @Test
    fun rangesAreContiguousAndCoverEveryLine() {
        assertCovers(uniform(137, 17f, 100f), 137)
    }

    @Test
    fun noPageExceedsTheAreaUnlessASingleLineDoes() {
        val ranges = uniform(50, 12f, 100f)
        ranges.forEach { assertTrue((it.last + 1) * 12f - it.first * 12f <= 100f) }
    }

    @Test
    fun emptyTextHasNoPages() {
        assertEquals(emptyList<IntRange>(), uniform(0, 10f, 100f))
    }
}
