package com.elvisgastelum.einklauncher.lan.http

import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.Locale

/**
 * One parsed HTTP/1.x request. [path] is the raw path before `?` (routes are plain ASCII, so it is
 * compared as is); [query] holds the decoded query parameters, each key at most once.
 */
class HttpRequest internal constructor(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    private val headers: Map<String, List<String>>,
    /** The declared body length; 0 when the request has no body. */
    val contentLength: Long,
    /** The body, limited to [contentLength] bytes. */
    val body: InputStream,
) {
    /** The first value of a header; names are case-insensitive. */
    fun header(name: String): String? = headers[name.lowercase(Locale.ROOT)]?.firstOrNull()

    /** The same request reading its body from [body], such as a stream that reports progress. */
    internal fun withBody(body: InputStream): HttpRequest = HttpRequest(method, path, query, headers, contentLength, body)

    /** Every value sent for the cookie [name], across all Cookie headers. */
    fun cookieValues(name: String): List<String> =
        headers["cookie"].orEmpty()
            .flatMap { it.split(';') }
            .mapNotNull { part ->
                val eq = part.indexOf('=')
                if (eq > 0 && part.substring(0, eq).trim() == name) part.substring(eq + 1).trim() else null
            }
}

/** What reading a request from a connection produced. */
sealed interface ParseResult {
    data class Parsed(val request: HttpRequest) : ParseResult

    /** The request is malformed or not supported; answer with [status] and close. */
    data class Rejected(val status: Int) : ParseResult

    /** The client closed the connection before sending a whole request head. */
    data object Closed : ParseResult
}

/**
 * A strict reader for HTTP/1.0 and 1.1 request heads. The server answers one request per connection and
 * then closes it, so there is no keep-alive or pipelining to handle; chunked bodies are refused.
 */
object HttpParser {
    /** Request line plus headers; browsers send well under this. */
    const val MAX_HEAD_BYTES = 16 * 1024
    private const val MAX_HEADER_LINES = 100
    private val METHOD = Regex("[A-Z]{1,16}")
    private val TOKEN = Regex("[!#$%&'*+.^_`|~0-9A-Za-z-]+")
    private val DIGITS = Regex("[0-9]{1,18}")

    /** Headers that may appear only once: a second copy could make two readers disagree. */
    private val SINGLE_HEADERS = setOf("host", "content-length", "content-type", "origin")

    /**
     * Reads one request head from [input]. [isPastDeadline] is checked between bytes so a client that
     * sends its head too slowly is answered with 408 instead of holding a connection.
     */
    fun parse(input: InputStream, isPastDeadline: () -> Boolean = { false }): ParseResult {
        val lines = when (val head = readHead(input, isPastDeadline)) {
            is Head.Lines -> head.lines
            Head.Eof -> return ParseResult.Closed
            Head.TooLarge -> return ParseResult.Rejected(431)
            Head.TooSlow -> return ParseResult.Rejected(408)
        }

        val parts = lines.first().split(' ')
        if (parts.size != 3) return ParseResult.Rejected(400)
        val (method, target, version) = parts
        if (!METHOD.matches(method)) return ParseResult.Rejected(400)
        if (version != "HTTP/1.1" && version != "HTTP/1.0") {
            return ParseResult.Rejected(if (version.startsWith("HTTP/")) 505 else 400)
        }
        // Only origin-form targets ("/path?query"); no absolute URLs, "*", fragments or control bytes.
        if (!target.startsWith('/') || target.any { it.code <= 0x20 || it.code == 0x7F || it == '#' }) {
            return ParseResult.Rejected(400)
        }
        val questionMark = target.indexOf('?')
        val path = if (questionMark < 0) target else target.substring(0, questionMark)
        val query = if (questionMark < 0) emptyMap() else UrlCoding.parseForm(target.substring(questionMark + 1))
        if (query == null) return ParseResult.Rejected(400)

        val headers = LinkedHashMap<String, MutableList<String>>()
        for (line in lines.drop(1)) {
            // A leading space or tab would be an obsolete folded line.
            if (line.first() == ' ' || line.first() == '\t') return ParseResult.Rejected(400)
            val colon = line.indexOf(':')
            if (colon <= 0) return ParseResult.Rejected(400)
            val name = line.substring(0, colon)
            if (!TOKEN.matches(name)) return ParseResult.Rejected(400)
            val value = line.substring(colon + 1).trim(' ', '\t')
            if (value.any { (it.code < 0x20 && it != '\t') || it.code == 0x7F }) return ParseResult.Rejected(400)
            headers.getOrPut(name.lowercase(Locale.ROOT)) { mutableListOf() }.add(value)
        }
        if (SINGLE_HEADERS.any { (headers[it]?.size ?: 0) > 1 }) return ParseResult.Rejected(400)
        if (headers.containsKey("transfer-encoding")) return ParseResult.Rejected(501)

        val lengthHeader = headers["content-length"]?.single()
        val contentLength = when {
            lengthHeader == null -> 0L
            DIGITS.matches(lengthHeader) -> lengthHeader.toLong()
            else -> return ParseResult.Rejected(400)
        }
        return ParseResult.Parsed(
            HttpRequest(method, path, query, headers, contentLength, LimitedInputStream(input, contentLength)),
        )
    }

    private sealed interface Head {
        data class Lines(val lines: List<String>) : Head
        data object Eof : Head
        data object TooLarge : Head
        data object TooSlow : Head
    }

    private fun readHead(input: InputStream, isPastDeadline: () -> Boolean): Head {
        val lines = mutableListOf<String>()
        val line = ByteArrayOutputStream()
        var total = 0
        while (true) {
            if (isPastDeadline()) return Head.TooSlow
            val b = input.read()
            if (b < 0) return Head.Eof
            if (++total > MAX_HEAD_BYTES) return Head.TooLarge
            if (b != '\n'.code) {
                line.write(b)
                continue
            }
            var bytes = line.toByteArray()
            line.reset()
            if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes = bytes.copyOf(bytes.size - 1)
            if (bytes.isEmpty()) {
                // Empty lines before the request line are allowed; after it, one ends the head.
                if (lines.isEmpty()) continue
                return Head.Lines(lines)
            }
            lines += String(bytes, Charsets.ISO_8859_1)
            if (lines.size > MAX_HEADER_LINES) return Head.TooLarge
        }
    }
}

/** Reads at most [remaining] bytes from [input], so a handler can never read past its own body. */
private class LimitedInputStream(input: InputStream, private var remaining: Long) : FilterInputStream(input) {
    override fun read(): Int {
        if (remaining <= 0) return -1
        val b = super.read()
        if (b >= 0) remaining--
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0) return -1
        val n = super.read(b, off, minOf(len.toLong(), remaining).toInt())
        if (n > 0) remaining -= n
        return n
    }

    override fun skip(n: Long): Long {
        val skipped = super.skip(minOf(n, remaining))
        remaining -= skipped
        return skipped
    }

    override fun available(): Int = minOf(super.available().toLong(), remaining).toInt()

    override fun markSupported(): Boolean = false
}
