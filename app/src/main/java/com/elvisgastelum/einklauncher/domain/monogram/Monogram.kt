package com.elvisgastelum.einklauncher.domain.monogram

/** Words of a label: runs of letters or digits, so punctuation and spaces separate them. */
private val WORD = Regex("[\\p{L}\\p{N}]+")

/**
 * Short icon text for an app [name], built from Unicode code points (never Char indexes):
 * 1. Trimmed blank name gives "".
 * 2. A first code point from a script other than Latin, Common or Inherited gives that code point, uppercased.
 * 3. With no letters or digits at all, the first code point of the trimmed name.
 * 4. Two or more words give the uppercased first code point of each of the first two words.
 * 5. One word gives its first code point uppercased, then its second code point lowercased; a one-code-point word
 *    is only uppercased.
 * Duplicates are allowed: "Calendar" and "Calculator" both give "Ca".
 */
fun monogram(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return ""

    val first = trimmed.codePointAt(0)
    val script = Character.UnicodeScript.of(first)
    if (script != Character.UnicodeScript.LATIN &&
        script != Character.UnicodeScript.COMMON &&
        script != Character.UnicodeScript.INHERITED
    ) {
        return codePointString(Character.toUpperCase(first))
    }

    val words = WORD.findAll(trimmed).map { it.value }.toList()
    if (words.isEmpty()) return codePointString(first)

    if (words.size >= 2) {
        return upperFirstCodePoint(words[0]) + upperFirstCodePoint(words[1])
    }

    val word = words[0]
    val firstCodePoint = word.codePointAt(0)
    val secondIndex = Character.charCount(firstCodePoint)
    if (secondIndex >= word.length) return codePointString(Character.toUpperCase(firstCodePoint))

    val secondCodePoint = word.codePointAt(secondIndex)
    return codePointString(Character.toUpperCase(firstCodePoint)) +
        codePointString(Character.toLowerCase(secondCodePoint))
}

/** Uppercased first code point of [word]; [word] must not be empty. */
private fun upperFirstCodePoint(word: String): String =
    codePointString(Character.toUpperCase(word.codePointAt(0)))

/** The single code point [codePoint] as a String, so a supplementary character is never split. */
private fun codePointString(codePoint: Int): String = String(Character.toChars(codePoint))
