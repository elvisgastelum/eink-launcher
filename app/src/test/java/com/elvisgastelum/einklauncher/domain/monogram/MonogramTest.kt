package com.elvisgastelum.einklauncher.domain.monogram

import org.junit.Assert.assertEquals
import org.junit.Test

class MonogramTest {

    @Test
    fun blankNameGivesEmptyMonogram() {
        assertEquals("", monogram(""))
        assertEquals("", monogram("   \t "))
    }

    @Test
    fun leadingAndTrailingWhitespaceIsIgnored() {
        assertEquals("As", monogram("  Asana  "))
        assertEquals("GM", monogram("\tGoogle Maps\n"))
        assertEquals("X", monogram(" x "))
    }

    @Test
    fun nonLatinFirstScriptGivesUppercasedFirstCodePoint() {
        assertEquals("П", monogram("почта"))
        assertEquals("微", monogram("微信"))
        assertEquals("Β", monogram("βeta"))
    }

    @Test
    fun wordsWithoutLettersOrDigitsGiveFirstCodePoint() {
        assertEquals("!", monogram("!!!"))
        assertEquals(".", monogram("  ...  "))
    }

    @Test
    fun twoOrMoreWordsUseFirstCodePointOfFirstTwoWords() {
        assertEquals("GM", monogram("Google Maps"))
        assertEquals("GB", monogram("google (beta)"))
        assertEquals("SG", monogram("Simple Gallery Pro"))
    }

    @Test
    fun oneWordOfOneCodePointIsUppercased() {
        assertEquals("X", monogram("x"))
        assertEquals("7", monogram("7"))
        assertEquals("É", monogram("é"))
    }

    @Test
    fun oneWordUsesUppercasedFirstAndLowercasedSecondCodePoint() {
        assertEquals("As", monogram("Asana"))
        assertEquals("Au", monogram("AUXIO"))
        assertEquals("1p", monogram("1Password"))
    }

    @Test
    fun duplicateMonogramsAreAllowed() {
        assertEquals("Ca", monogram("Calendar"))
        assertEquals("Ca", monogram("Calculator"))
        assertEquals(monogram("Calendar"), monogram("Calculator"))
    }

    @Test
    fun nonBmpFirstCodePointIsKeptWhole() {
        // U+1D49C MATHEMATICAL SCRIPT CAPITAL A, a surrogate pair in UTF-16
        val result = monogram("𝒜pp")
        assertEquals("𝒜p", result)
        assertEquals(2, result.codePointCount(0, result.length))
        assertEquals(0x1D49C, result.codePointAt(0))
    }
}
