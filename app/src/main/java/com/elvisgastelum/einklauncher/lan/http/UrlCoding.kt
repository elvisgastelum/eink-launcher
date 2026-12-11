package com.elvisgastelum.einklauncher.lan.http

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** Percent-encoding for query strings and form bodies, strict about malformed input. */
object UrlCoding {
    private const val HEX = "0123456789ABCDEF"

    /**
     * Decodes `%XX` escapes (and `+` as a space when [plusAsSpace]) exactly once, then reads the bytes as
     * strict UTF-8. Characters above U+00FF cannot come from the wire, which is read as ISO-8859-1.
     *
     * Returns null for a broken escape or bytes that are not valid UTF-8, including overlong forms such as
     * `%c0%ae`, so no encoded variant can turn into a different character than its plain form.
     */
    fun decode(value: String, plusAsSpace: Boolean): String? {
        val bytes = ByteArrayOutputStream(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            when {
                c == '%' -> {
                    if (i + 2 >= value.length) return null
                    val high = hexValue(value[i + 1])
                    val low = hexValue(value[i + 2])
                    if (high < 0 || low < 0) return null
                    bytes.write(high shl 4 or low)
                    i += 3
                }
                c == '+' && plusAsSpace -> {
                    bytes.write(' '.code)
                    i++
                }
                c.code > 0xFF -> return null
                else -> {
                    bytes.write(c.code)
                    i++
                }
            }
        }
        return strictUtf8(bytes.toByteArray())
    }

    /**
     * Percent-encodes every byte of [value]'s UTF-8 form except unreserved characters, and `/` when
     * [keepSlash], so a path like `Books/The Hobbit` stays readable as `Books/The%20Hobbit`.
     */
    fun encode(value: String, keepSlash: Boolean = true): String {
        val out = StringBuilder(value.length)
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val b = byte.toInt() and 0xFF
            val c = b.toChar()
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '.' || c == '_' || c == '~' ||
                (keepSlash && c == '/')
            ) {
                out.append(c)
            } else {
                out.append('%').append(HEX[b shr 4]).append(HEX[b and 0x0F])
            }
        }
        return out.toString()
    }

    /**
     * Parses `a=1&b=2` (a query string or a form body), keeping repeated keys in order. Returns null when
     * any part is malformed.
     */
    fun parseFormPairs(raw: String): List<Pair<String, String>>? {
        val result = ArrayList<Pair<String, String>>()
        if (raw.isEmpty()) return result
        for (pair in raw.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = decode(if (eq < 0) pair else pair.substring(0, eq), plusAsSpace = true) ?: return null
            val value = if (eq < 0) "" else decode(pair.substring(eq + 1), plusAsSpace = true) ?: return null
            result += key to value
        }
        return result
    }

    /**
     * Parses `a=1&b=2` (a query string or a form body). Returns null when any part is malformed or a key
     * repeats: two values for one key are ambiguous, and the server never guesses which one is meant.
     */
    fun parseForm(raw: String): Map<String, String>? {
        val result = LinkedHashMap<String, String>()
        for ((key, value) in parseFormPairs(raw) ?: return null) {
            if (result.put(key, value) != null) return null
        }
        return result
    }

    private fun hexValue(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> -1
    }

    private fun strictUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }
}
