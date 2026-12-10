package com.elvisgastelum.einklauncher.domain.index

import java.text.Normalizer
import java.util.Locale

/**
 * Pure A-Z index arithmetic for the launcher list. Labels are given in display order (the app list order);
 * the trailing Settings row is not part of the list.
 */
object LetterIndex {

    /** Bucket for labels that do not start with a Latin letter (digits, symbols, other scripts). */
    const val OTHER: Char = '#'

    /** Index letter of [label]: first non-whitespace character, accents stripped, uppercased; [OTHER] outside A-Z. */
    fun letterOf(label: String): Char {
        val first = label.firstOrNull { !it.isWhitespace() } ?: return OTHER
        val base = Normalizer.normalize(first.toString(), Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        val upper = base.uppercase(Locale.ROOT).firstOrNull() ?: return OTHER
        return if (upper in 'A'..'Z') upper else OTHER
    }

    /** Distinct letters of [labels] in order of first appearance, so they follow the list's own sort. */
    fun letters(labels: List<String>): List<Char> = labels.map(::letterOf).distinct()

    /** Index of the first label whose letter is [letter], or -1 when none. */
    fun firstIndexOf(labels: List<String>, letter: Char): Int = labels.indexOfFirst { letterOf(it) == letter }

    /** Page holding the first label of [letter] (page p holds items p*rows until (p+1)*rows), or null when absent. */
    fun pageForLetter(labels: List<String>, letter: Char, rowsPerPage: Int): Int? {
        val index = firstIndexOf(labels, letter)
        if (index < 0) return null
        return index / rowsPerPage.coerceAtLeast(1)
    }

    /** Letter of the first label on [page], or null when the page is negative or holds no app (e.g. only Settings). */
    fun currentLetter(labels: List<String>, page: Int, rowsPerPage: Int): Char? {
        if (page < 0) return null
        val rows = rowsPerPage.coerceAtLeast(1)
        val index = page.toLong() * rows
        if (index >= labels.size) return null
        return letterOf(labels[index.toInt()])
    }

    /**
     * Which of [count] equal-height slots spanning [height] holds [y]: floor(y / height * count) clamped to
     * 0 until [count]. Returns -1 when [count] <= 0, and 0 when [height] <= 0 or [y] is NaN.
     */
    fun slotAt(y: Float, height: Float, count: Int): Int {
        if (count <= 0) return -1
        if (height <= 0f || y.isNaN()) return 0
        val slot = kotlin.math.floor(y / height * count).toDouble()
        return slot.coerceIn(0.0, (count - 1).toDouble()).toInt()
    }
}
