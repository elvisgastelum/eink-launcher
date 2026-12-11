package com.elvisgastelum.einklauncher.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanNameTest {
    @Test
    fun defaultIsHibreak() {
        assertEquals("hibreak", LanName.DEFAULT)
    }

    @Test
    fun validNamesHaveNoProblem() {
        listOf("hibreak", "a", "my-phone-2", "a".repeat(63)).forEach {
            assertNull(it, LanName.problem(it))
            assertTrue(it, LanName.isValid(it))
        }
    }

    @Test
    fun spacesAndCapitalsAreNormalizedAway() {
        assertEquals("hibreak", LanName.normalize(" HiBreak "))
        assertNull(LanName.problem(" HiBreak "))
        assertTrue(LanName.isValid(" HiBreak "))
    }

    @Test
    fun nothingButSpacesIsEmpty() {
        listOf("", "   ").forEach { assertEquals(it, LanNameProblem.Empty, LanName.problem(it)) }
    }

    @Test
    fun otherCharactersAreBad() {
        listOf("hi break", "hi.break", "hi_break", "caf\u00e9", "h\u0131break", "hibreak.local").forEach {
            assertEquals(it, LanNameProblem.BadCharacter, LanName.problem(it))
            assertFalse(it, LanName.isValid(it))
        }
    }

    @Test
    fun sixtyFourCharactersAreTooLong() {
        assertEquals(LanNameProblem.TooLong, LanName.problem("a".repeat(64)))
    }

    @Test
    fun hyphenAtEitherEdgeIsRefused() {
        listOf("-hibreak", "hibreak-").forEach {
            assertEquals(it, LanNameProblem.HyphenAtEdge, LanName.problem(it))
        }
    }

    @Test
    fun validOrNullReturnsTheNormalizedNameOrNull() {
        assertEquals("hibreak", LanName.validOrNull(" HiBreak "))
        assertNull(LanName.validOrNull("hi break"))
        assertNull(LanName.validOrNull(""))
    }
}
