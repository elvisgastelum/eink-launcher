package com.elvisgastelum.einklauncher.ui.gestures

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwipeClassifierTest {
    private val t = 100f

    @Test
    fun `each direction at exactly the threshold`() {
        assertEquals(SwipeDirection.Up, classifySwipe(0f, -t, t))
        assertEquals(SwipeDirection.Down, classifySwipe(0f, t, t))
        assertEquals(SwipeDirection.LeftToRight, classifySwipe(t, 0f, t))
        assertEquals(SwipeDirection.RightToLeft, classifySwipe(-t, 0f, t))
    }

    @Test
    fun `just below the threshold is null on each axis`() {
        val s = t - 1f
        assertNull(classifySwipe(0f, -s, t))
        assertNull(classifySwipe(0f, s, t))
        assertNull(classifySwipe(s, 0f, t))
        assertNull(classifySwipe(-s, 0f, t))
    }

    @Test
    fun `a tie goes to the vertical axis`() {
        assertEquals(SwipeDirection.Up, classifySwipe(-t, -t, t))
        assertEquals(SwipeDirection.Down, classifySwipe(t, t, t))
    }

    @Test
    fun `a diagonal with larger horizontal travel is horizontal`() {
        assertEquals(SwipeDirection.LeftToRight, classifySwipe(t + 20f, t - 30f, t))
        assertEquals(SwipeDirection.RightToLeft, classifySwipe(-(t + 20f), -(t - 30f), t))
    }

    @Test
    fun `a short dominant axis is null even when the other axis is long enough in isolation`() {
        assertNull(classifySwipe(t - 1f, t - 2f, t))
    }

    @Test
    fun `zero travel is null`() {
        assertNull(classifySwipe(0f, 0f, t))
    }
}
