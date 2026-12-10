package com.elvisgastelum.einklauncher.domain.index

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetterIndexTest {

    @Test
    fun letterOfHandlesCaseWhitespaceAccentsAndNonLatin() {
        assertEquals('M', LetterIndex.letterOf("Maps"))
        assertEquals('Z', LetterIndex.letterOf("  zoom"))
        assertEquals('E', LetterIndex.letterOf("Émail"))
        assertEquals('N', LetterIndex.letterOf("ñu"))
        assertEquals('#', LetterIndex.letterOf("1Password"))
        assertEquals('#', LetterIndex.letterOf("@home"))
        assertEquals('#', LetterIndex.letterOf("Жук"))
        assertEquals('#', LetterIndex.letterOf(""))
        assertEquals('#', LetterIndex.letterOf("   "))
        assertEquals(LetterIndex.OTHER, LetterIndex.letterOf("9"))
    }

    @Test
    fun lettersFollowFirstAppearanceWithOtherAtStart() {
        val labels = listOf("1Password", "Alarm", "Android", "Maps", "Zoom")
        assertEquals(listOf('#', 'A', 'M', 'Z'), LetterIndex.letters(labels))
    }

    @Test
    fun lettersKeepOtherWhereItsFirstAppIsInTheMiddle() {
        val labels = listOf("Alarm", "Bank", "@home", "Maps", "9gag")
        assertEquals(listOf('A', 'B', '#', 'M'), LetterIndex.letters(labels))
        assertEquals(emptyList<Char>(), LetterIndex.letters(emptyList()))
    }

    @Test
    fun firstIndexOfFindsFirstMatchOrMinusOne() {
        val labels = listOf("Alarm", "Android", "Maps", "Mail")
        assertEquals(0, LetterIndex.firstIndexOf(labels, 'A'))
        assertEquals(2, LetterIndex.firstIndexOf(labels, 'M'))
        assertEquals(-1, LetterIndex.firstIndexOf(labels, 'Z'))
        assertEquals(-1, LetterIndex.firstIndexOf(emptyList(), 'A'))
    }

    @Test
    fun pageForLetterDividesFirstIndexByRows() {
        val labels = listOf("Alarm", "Android", "Bank", "Maps", "Mail")
        assertEquals(0, LetterIndex.pageForLetter(labels, 'A', 2))
        assertEquals(1, LetterIndex.pageForLetter(labels, 'M', 2))
        assertEquals(1, LetterIndex.pageForLetter(labels, 'B', 2))
        assertEquals(3, LetterIndex.pageForLetter(labels, 'M', 1))
        assertEquals(3, LetterIndex.pageForLetter(labels, 'M', 0))
        assertNull(LetterIndex.pageForLetter(labels, 'Z', 2))
    }

    @Test
    fun currentLetterUsesFirstLabelOfPage() {
        val labels = listOf("Alarm", "Android", "Bank", "Maps")
        assertEquals('A', LetterIndex.currentLetter(labels, 0, 2))
        assertEquals('B', LetterIndex.currentLetter(labels, 1, 2))
        assertEquals('B', LetterIndex.currentLetter(labels, 2, 0))
        assertNull(LetterIndex.currentLetter(labels, -1, 2))
        // page 2 holds only the Settings row
        assertNull(LetterIndex.currentLetter(labels, 2, 2))
        assertNull(LetterIndex.currentLetter(labels, 99, 2))
        assertNull(LetterIndex.currentLetter(emptyList(), 0, 2))
    }

    @Test
    fun slotAtMapsYToEqualSlotsAndClamps() {
        assertEquals(0, LetterIndex.slotAt(0f, 100f, 4))
        assertEquals(0, LetterIndex.slotAt(24.9f, 100f, 4))
        assertEquals(1, LetterIndex.slotAt(25f, 100f, 4))
        assertEquals(3, LetterIndex.slotAt(99f, 100f, 4))
        assertEquals(3, LetterIndex.slotAt(100f, 100f, 4))
        assertEquals(3, LetterIndex.slotAt(500f, 100f, 4))
        assertEquals(0, LetterIndex.slotAt(-10f, 100f, 4))
        assertEquals(-1, LetterIndex.slotAt(10f, 100f, 0))
        assertEquals(-1, LetterIndex.slotAt(10f, 100f, -3))
        assertEquals(0, LetterIndex.slotAt(10f, 0f, 4))
        assertEquals(0, LetterIndex.slotAt(10f, -5f, 4))
        assertEquals(0, LetterIndex.slotAt(Float.NaN, 100f, 4))
    }
}
