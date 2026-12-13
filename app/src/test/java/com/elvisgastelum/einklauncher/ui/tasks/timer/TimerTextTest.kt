package com.elvisgastelum.einklauncher.ui.tasks.timer

import org.junit.Assert.assertEquals
import org.junit.Test

/** Time spent is written in whole hours and minutes, never in seconds (MVP-129). */
class TimerTextTest {
    @Test
    fun theTaskPageAndHomeWriteHoursAndMinutes() {
        assertEquals(
            listOf("0 min", "1 min", "38 min", "59 min", "1 h", "1 h 5 min", "1 h 12 min", "24 h", "16666 h 39 min"),
            listOf(0, 1, 38, 59, 60, 65, 72, 1440, 999_999).map(::spentText),
        )
    }

    @Test
    fun theRowTagIsShort() {
        assertEquals(
            listOf("0m", "38m", "1h", "1h 12m", "2h"),
            listOf(0, 38, 60, 72, 120).map(::spentTag),
        )
    }
}
