package com.elvisgastelum.einklauncher.lan.http

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlCodingTest {
    @Test
    fun parseFormPairsKeepsRepeatedKeysInOrder() {
        assertEquals(
            listOf("a" to "1", "b" to "x y", "a" to "2"),
            UrlCoding.parseFormPairs("a=1&b=x+y&a=2"),
        )
    }

    @Test
    fun parseFormPairsRejectsMalformedParts() {
        assertNull(UrlCoding.parseFormPairs("a=%zz"))
        assertNull(UrlCoding.parseFormPairs("a=1&b=%c0%ae"))
        assertNull(UrlCoding.parseFormPairs("%4=1"))
    }

    @Test
    fun parseFormPairsOfEmptyTextIsEmpty() {
        assertEquals(emptyList<Pair<String, String>>(), UrlCoding.parseFormPairs(""))
    }

    @Test
    fun parseFormStillRejectsRepeatedKeys() {
        assertNull(UrlCoding.parseForm("a=1&a=2"))
        assertEquals(mapOf("a" to "1", "b" to ""), UrlCoding.parseForm("a=1&b"))
    }
}
