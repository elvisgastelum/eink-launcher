package com.elvisgastelum.einklauncher.lan.http

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.Locale

/** The multipart body is malformed, over a limit, or ended early. */
class MultipartException(message: String) : IOException(message)

/** One part of a multipart body; [body] ends at the part's delimiter and is valid until the next part is read. */
class MultipartPart(
    val name: String,
    /** The file name; null for a plain field, "" when no file was chosen. */
    val filename: String?,
    val contentType: String?,
    val body: InputStream,
)

/**
 * A streaming, strict reader for `multipart/form-data` request bodies as browsers send them. Part bodies are
 * never held in memory: a fixed buffer is searched for the delimiter across refills.
 */
class MultipartReader(private val input: InputStream, boundary: String) {
    private val opening = "--$boundary".toByteArray(Charsets.US_ASCII)
    private val delimiter = "\r\n--$boundary".toByteArray(Charsets.US_ASCII)
    private val buffer = ByteArray(BUFFER_BYTES)
    private var start = 0
    private var end = 0
    private var started = false
    private var finished = false
    private var parts = 0
    private var current: PartBody? = null

    /** The next part, or null after the closing delimiter. Drains what is left of the previous part first. */
    fun nextPart(): MultipartPart? {
        current?.drain()
        current = null
        if (finished) return null
        if (!started) {
            started = true
            for (expected in opening) if (readByte() != expected.toInt() and 0xFF) throw MultipartException("Missing opening boundary")
        }
        // After a boundary: spaces/tabs and CRLF start a part, "--" ends the body.
        val first = readByte()
        if (first == '-'.code) {
            if (readByte() != '-'.code) throw MultipartException("Malformed boundary line")
            finished = true
            return null
        }
        var c = first
        while (c == ' '.code || c == '\t'.code) c = readByte()
        if (c != '\r'.code || readByte() != '\n'.code) throw MultipartException("Malformed boundary line")
        if (++parts > MAX_PARTS) throw MultipartException("Too many parts")

        val headers = readHeaders()
        val disposition = headers["content-disposition"] ?: throw MultipartException("Missing Content-Disposition")
        val params = parseDisposition(disposition)
        val name = params["name"] ?: throw MultipartException("Missing field name")
        val filename = params["filename"]?.replace("%22", "\"")
        val body = PartBody()
        current = body
        return MultipartPart(name, filename, headers["content-type"], body)
    }

    private fun readHeaders(): Map<String, String> {
        val headers = HashMap<String, String>()
        val line = ByteArrayOutputStream()
        var total = 0
        var lines = 0
        while (true) {
            line.reset()
            while (true) {
                val c = readByte()
                if (++total > MAX_HEADER_BYTES) throw MultipartException("Part headers too large")
                if (c == '\n'.code) break
                line.write(c)
            }
            val bytes = line.toByteArray()
            if (bytes.isEmpty() || bytes.last() != '\r'.code.toByte()) throw MultipartException("Malformed part header")
            if (bytes.size == 1) return headers
            if (++lines > MAX_HEADER_LINES) throw MultipartException("Too many part headers")
            val text = strictUtf8(bytes.copyOf(bytes.size - 1)) ?: throw MultipartException("Part headers are not UTF-8")
            val colon = text.indexOf(':')
            if (colon <= 0) throw MultipartException("Malformed part header")
            val key = text.substring(0, colon)
            if (!TOKEN.matches(key)) throw MultipartException("Malformed part header name")
            headers.putIfAbsent(key.lowercase(Locale.ROOT), text.substring(colon + 1).trim())
        }
    }

    private fun parseDisposition(value: String): Map<String, String> {
        val result = HashMap<String, String>()
        var i = 0
        fun skipSpaces() {
            while (i < value.length && (value[i] == ' ' || value[i] == '\t')) i++
        }
        val semi = value.indexOf(';').let { if (it < 0) value.length else it }
        if (value.substring(0, semi).trim().lowercase(Locale.ROOT) != "form-data") {
            throw MultipartException("Content-Disposition is not form-data")
        }
        i = semi
        while (i < value.length) {
            i++ // the ';'
            skipSpaces()
            if (i >= value.length) break
            val eq = value.indexOf('=', i)
            if (eq < 0) throw MultipartException("Malformed Content-Disposition")
            val key = value.substring(i, eq).trim().lowercase(Locale.ROOT)
            if (!TOKEN.matches(key)) throw MultipartException("Malformed Content-Disposition")
            i = eq + 1
            skipSpaces()
            val parsed: String
            if (i < value.length && value[i] == '"') {
                val close = value.indexOf('"', i + 1)
                if (close < 0) throw MultipartException("Malformed Content-Disposition")
                parsed = value.substring(i + 1, close)
                i = close + 1
            } else {
                var j = i
                while (j < value.length && value[j] != ';') j++
                parsed = value.substring(i, j).trim()
                if (!TOKEN.matches(parsed)) throw MultipartException("Malformed Content-Disposition")
                i = j
            }
            skipSpaces()
            if (i < value.length && value[i] != ';') throw MultipartException("Malformed Content-Disposition")
            result.putIfAbsent(key, parsed)
        }
        return result
    }

    /** Refills the buffer when empty; false at the end of the input. */
    private fun fill(): Boolean {
        if (start < end) return true
        start = 0
        end = 0
        val n = input.read(buffer, 0, buffer.size)
        if (n <= 0) return false
        end = n
        return true
    }

    private fun readByte(): Int {
        if (!fill()) throw MultipartException("Unexpected end of the body")
        return buffer[start++].toInt() and 0xFF
    }

    /** The bytes of the current part, up to (not including) the next `\r\n--boundary`. */
    private inner class PartBody : InputStream() {
        private var done = false

        override fun read(): Int {
            val one = ByteArray(1)
            while (true) {
                val n = read(one, 0, 1)
                if (n < 0) return -1
                if (n == 1) return one[0].toInt() and 0xFF
            }
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (done) return -1
            while (true) {
                // Keep at least a delimiter's worth of bytes so a delimiter split across reads is seen whole.
                while (end - start < delimiter.size) {
                    if (!refill()) break
                }
                val at = indexOfDelimiter()
                if (at >= 0) {
                    if (at == start) {
                        start += delimiter.size
                        done = true
                        return -1
                    }
                    return give(b, off, len, at - start)
                }
                val safe = end - start - (delimiter.size - 1)
                if (safe > 0) return give(b, off, len, safe)
                // Fewer bytes than a delimiter remain and none match: the input ended inside the part.
                throw MultipartException("Unexpected end of the body")
            }
        }

        private fun give(b: ByteArray, off: Int, len: Int, available: Int): Int {
            val n = minOf(len, available)
            System.arraycopy(buffer, start, b, off, n)
            start += n
            return n
        }

        /** Moves the unread bytes to the front and reads more; false when the input has ended. */
        private fun refill(): Boolean {
            if (start > 0) {
                System.arraycopy(buffer, start, buffer, 0, end - start)
                end -= start
                start = 0
            }
            if (end == buffer.size) return false
            val n = input.read(buffer, end, buffer.size - end)
            if (n <= 0) return false
            end += n
            return true
        }

        private fun indexOfDelimiter(): Int {
            val last = end - delimiter.size
            var i = start
            while (i <= last) {
                if (buffer[i] == delimiter[0]) {
                    var k = 1
                    while (k < delimiter.size && buffer[i + k] == delimiter[k]) k++
                    if (k == delimiter.size) return i
                }
                i++
            }
            return -1
        }

        fun drain() {
            val sink = ByteArray(BUFFER_BYTES)
            while (read(sink, 0, sink.size) >= 0) Unit
        }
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

    companion object {
        private const val BUFFER_BYTES = 64 * 1024
        private const val MAX_HEADER_BYTES = 8 * 1024
        private const val MAX_HEADER_LINES = 20
        private const val MAX_PARTS = 1000
        private val TOKEN = Regex("[!#$%&'*+.^_`|~0-9A-Za-z-]+")
        private val BCHARS = Regex("[0-9A-Za-z'()+_,\\-./:=? ]{1,70}")

        /**
         * The boundary of a `multipart/form-data` content type, or null when the type is something else or
         * the boundary is missing or not made of RFC 2046 boundary characters (1 to 70, not ending in a space).
         */
        fun boundaryOf(contentType: String?): String? {
            if (contentType == null) return null
            val pieces = contentType.split(';')
            if (pieces[0].trim().lowercase(Locale.ROOT) != "multipart/form-data") return null
            for (piece in pieces.drop(1)) {
                val eq = piece.indexOf('=')
                if (eq < 0 || piece.substring(0, eq).trim().lowercase(Locale.ROOT) != "boundary") continue
                var value = piece.substring(eq + 1).trim()
                if (value.length >= 2 && value.startsWith('"') && value.endsWith('"')) {
                    value = value.substring(1, value.length - 1)
                } else if (!TOKEN.matches(value)) {
                    return null
                }
                return if (BCHARS.matches(value) && !value.endsWith(' ')) value else null
            }
            return null
        }
    }
}
