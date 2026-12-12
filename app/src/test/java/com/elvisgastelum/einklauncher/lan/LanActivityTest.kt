package com.elvisgastelum.einklauncher.lan

import org.junit.Assert.assertEquals
import org.junit.Test

class LanActivityTest {
    private var now = 1_000L
    private val activity = LanActivity { now }

    @Test
    fun idleTimeCountsFromTheStart() {
        now += 5_000

        assertEquals(5_000L, activity.idleMillis())
    }

    @Test
    fun restartCountsIdleTimeFromNow() {
        now += 5_000
        activity.restart()
        now += 2_000

        assertEquals(2_000L, activity.idleMillis())
    }

    @Test
    fun nothingIsIdleWhileAHoldIsOpen() {
        val hold = activity.hold()
        now += 60 * 60_000L

        assertEquals(0L, activity.idleMillis())
        hold.close()
    }

    @Test
    fun idleTimeCountsFromTheLastHoldThatClosed() {
        val first = activity.hold()
        val second = activity.hold()
        now += 10_000
        first.close()
        now += 10_000

        assertEquals(0L, activity.idleMillis())

        second.close()
        now += 3_000

        assertEquals(3_000L, activity.idleMillis())
    }

    @Test
    fun closingAHoldTwiceCountsOnce() {
        val first = activity.hold()
        val second = activity.hold()
        first.close()
        first.close()
        now += 10_000

        assertEquals("the second hold is still open", 0L, activity.idleMillis())
        second.close()
    }

    @Test
    fun touchCountsAsActivityWithoutHolding() {
        now += 10_000
        activity.touch()
        now += 4_000

        assertEquals(4_000L, activity.idleMillis())
    }
}
