package com.elvisgastelum.einklauncher.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanNameTest {
    @Test
    fun fallbackIsEinkLauncherAndValid() {
        assertEquals("eink-launcher", LanName.FALLBACK)
        assertNull(LanName.problem(LanName.FALLBACK))
    }

    @Test
    fun aPhoneNameBecomesItsLocalName() {
        mapOf(
            "HiBreak" to "hibreak",
            "Hibreak S" to "hibreak-s",
            "Hibreak\tS" to "hibreak-s",
            "Hibreak\u00a0S" to "hibreak-s",
            "Elvis's Phone" to "elviss-phone",
            "Mi Tel\u00e9fono 13" to "mi-telfono-13",
            "  Pixel 8 Pro  " to "pixel-8-pro",
            "-Kitchen Tablet-" to "kitchen-tablet",
        ).forEach { (phone, expected) ->
            val name = LanName.fromDeviceName(phone)
            assertEquals(phone, expected, name)
            assertNull(name, LanName.problem(name))
        }
    }

    @Test
    fun aPhoneWithNoUsableNameFallsBackToEinkLauncher() {
        listOf(null, "", "   ", "!!!", "\u65e5\u672c\u8a9e", " - ", "\u2019\u2019").forEach {
            assertEquals(it, "eink-launcher", LanName.fromDeviceName(it))
        }
    }

    @Test
    fun aLongPhoneNameIsCutTo63WithNoHyphenAtTheEnd() {
        assertEquals("a".repeat(63), LanName.fromDeviceName("a".repeat(70)))
        assertEquals("a".repeat(62), LanName.fromDeviceName("a".repeat(62) + " b"))
        val name = LanName.fromDeviceName("Ab ".repeat(30))
        assertTrue(name, name.length <= 63)
        assertNull(name, LanName.problem(name))
        assertFalse(name, name.endsWith('-'))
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
