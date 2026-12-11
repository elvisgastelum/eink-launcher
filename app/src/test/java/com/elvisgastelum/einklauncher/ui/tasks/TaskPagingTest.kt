package com.elvisgastelum.einklauncher.ui.tasks

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskPagingTest {
    @Test fun noRowsNoPages() = assertEquals(emptyList<List<Int>>(), taskPages(emptyList(), 100))

    @Test fun everythingThatFitsIsOnePage() =
        assertEquals(listOf(listOf(0, 1, 2)), taskPages(listOf(30, 30, 30), 100))

    @Test fun splitsExactlyAtTheBoundary() {
        // 50 + 50 fills the page exactly and stays; the third row starts a new page.
        assertEquals(listOf(listOf(0, 1), listOf(2)), taskPages(listOf(50, 50, 1), 100))
        assertEquals(listOf(listOf(0), listOf(1, 2)), taskPages(listOf(60, 50, 50), 100))
    }

    @Test fun aRowTallerThanTheAreaGetsItsOwnPage() =
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), taskPages(listOf(10, 150, 10), 100))

    @Test fun unmeasuredAreaHoldsEveryRowOnOnePage() {
        assertEquals(listOf(listOf(0, 1, 2)), taskPages(listOf(50, 50, 50), 0))
        assertEquals(listOf(listOf(0, 1)), taskPages(listOf(50, 50), -1))
    }
}
