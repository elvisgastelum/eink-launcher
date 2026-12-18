package com.elvisgastelum.einklauncher.lan.http

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * One HTTP response. The writer adds Content-Length (or `Transfer-Encoding: chunked` for a [Body.Stream] or
 * [Body.Open]) and `Connection: close`.
 */
class HttpResponse(
    val status: Int,
    val headers: List<Pair<String, String>>,
    val body: Body = Body.Empty,
) {
    sealed interface Body {
        data object Empty : Body

        class Bytes(val bytes: ByteArray) : Body

        /** Streams the first [length] bytes of [file]; the length is fixed when the response is made. */
        class FileContent(val file: File, val length: Long) : Body

        /**
         * Writes the body with [writeTo] while it is sent. The length is unknown, so it goes out with chunked
         * transfer coding; used for a folder's .zip, built as it is sent and never held in memory.
         */
        class Stream(val writeTo: (OutputStream) -> Unit) : Body

        /**
         * Sends the head and an empty line now, so the browser knows the request was accepted; whoever keeps the
         * connection ends the body later with [HttpWriter.lastText]. Until then the browser sees an unfinished answer.
         */
        data object Open : Body
    }

    fun header(name: String): String? = headers.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

    fun headerValues(name: String): List<String> =
        headers.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }

    /** The body as UTF-8 text; empty for no body, a file or a stream. */
    fun bodyText(): String = (body as? Body.Bytes)?.bytes?.toString(Charsets.UTF_8).orEmpty()

    fun withHeaders(extra: List<Pair<String, String>>): HttpResponse = HttpResponse(status, headers + extra, body)

    companion object {
        fun html(status: Int, html: String, vararg extra: Pair<String, String>) = HttpResponse(
            status,
            listOf("Content-Type" to "text/html; charset=utf-8") + extra,
            Body.Bytes(html.toByteArray(Charsets.UTF_8)),
        )

        fun text(status: Int, text: String, vararg extra: Pair<String, String>) = HttpResponse(
            status,
            listOf("Content-Type" to "text/plain; charset=utf-8") + extra,
            Body.Bytes(text.toByteArray(Charsets.UTF_8)),
        )

        /** 303 See Other: the browser follows it with a GET, so a refresh never re-sends a form. */
        fun redirect(location: String, vararg extra: Pair<String, String>) =
            HttpResponse(303, listOf("Location" to location) + extra)
    }
}

/** Writes a response and its body; every response closes the connection afterwards. */
object HttpWriter {
    private const val BUFFER_BYTES = 64 * 1024

    /**
     * Writes [response] to [out]. A file body is opened before anything is written, so a file that vanished
     * fails with [IOException] while the connection can still be closed cleanly.
     *
     * @throws IllegalArgumentException when a header holds a line break or a non-ASCII character.
     */
    fun write(response: HttpResponse, out: OutputStream) {
        val body = response.body
        val length = when (body) {
            HttpResponse.Body.Empty -> 0L
            is HttpResponse.Body.Bytes -> body.bytes.size.toLong()
            is HttpResponse.Body.FileContent -> body.length
            is HttpResponse.Body.Stream, HttpResponse.Body.Open -> -1L
        }
        val head = StringBuilder()
            .append("HTTP/1.1 ").append(response.status).append(' ').append(reason(response.status)).append("\r\n")
        for ((name, value) in response.headers) {
            require(name.isNotEmpty() && (name + value).all { it.code in 0x20..0x7E }) { "Unsafe header: $name" }
            head.append(name).append(": ").append(value).append("\r\n")
        }
        if (length >= 0) {
            head.append("Content-Length: ").append(length).append("\r\n")
        } else {
            head.append("Transfer-Encoding: chunked\r\n")
        }
        head.append("Connection: close\r\n\r\n")

        val fileInput: InputStream? = (body as? HttpResponse.Body.FileContent)?.let { FileInputStream(it.file) }
        fileInput.use { input ->
            out.write(head.toString().toByteArray(Charsets.US_ASCII))
            when (body) {
                HttpResponse.Body.Empty -> Unit
                is HttpResponse.Body.Bytes -> out.write(body.bytes)
                is HttpResponse.Body.FileContent -> copy(input!!, out, body.length)
                is HttpResponse.Body.Stream -> {
                    val chunks = ChunkedOutputStream(out)
                    // An exception skips the last chunk, so the browser sees an incomplete download.
                    body.writeTo(chunks)
                    chunks.finish()
                }
                HttpResponse.Body.Open -> out.write("1\r\n\n\r\n".toByteArray(Charsets.US_ASCII))
            }
            out.flush()
        }
    }

    /** What ends a [HttpResponse.Body.Open] body: [text], which must not be empty, as its last chunk. */
    fun lastText(text: String): ByteArray {
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.isNotEmpty()) { "An empty chunk would end the body" }
        return "${Integer.toHexString(bytes.size)}\r\n".toByteArray(Charsets.US_ASCII) + bytes + "\r\n0\r\n\r\n".toByteArray(Charsets.US_ASCII)
    }

    /** Turns writes into HTTP chunks of at most [BUFFER_BYTES]; close() flushes but leaves [target] open. */
    private class ChunkedOutputStream(private val target: OutputStream) : OutputStream() {
        private val buffer = ByteArray(BUFFER_BYTES)
        private var size = 0

        override fun write(b: Int) {
            if (size == buffer.size) emit()
            buffer[size++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var offset = off
            var remaining = len
            while (remaining > 0) {
                if (size == buffer.size) emit()
                val n = minOf(remaining, buffer.size - size)
                System.arraycopy(b, offset, buffer, size, n)
                size += n
                offset += n
                remaining -= n
            }
        }

        override fun flush() = emit()

        override fun close() = emit()

        /** Sends pending data as a chunk, then the last chunk. */
        fun finish() {
            emit()
            target.write("0\r\n\r\n".toByteArray(Charsets.US_ASCII))
            target.flush()
        }

        private fun emit() {
            if (size == 0) return
            target.write((Integer.toHexString(size) + "\r\n").toByteArray(Charsets.US_ASCII))
            target.write(buffer, 0, size)
            target.write(CRLF)
            size = 0
        }
    }

    private val CRLF = "\r\n".toByteArray(Charsets.US_ASCII)

    private fun copy(input: InputStream, out: OutputStream, length: Long) {
        val buffer = ByteArray(BUFFER_BYTES)
        var remaining = length
        while (remaining > 0) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            // The file shrank after the length was sent: close instead of sending a short, "complete" body.
            if (n < 0) throw IOException("File ended $remaining bytes early")
            out.write(buffer, 0, n)
            remaining -= n
        }
    }

    fun reason(status: Int): String = when (status) {
        200 -> "OK"
        303 -> "See Other"
        400 -> "Bad Request"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        409 -> "Conflict"
        408 -> "Request Timeout"
        413 -> "Content Too Large"
        415 -> "Unsupported Media Type"
        431 -> "Request Header Fields Too Large"
        500 -> "Internal Server Error"
        501 -> "Not Implemented"
        503 -> "Service Unavailable"
        505 -> "HTTP Version Not Supported"
        507 -> "Insufficient Storage"
        else -> "Status"
    }
}
