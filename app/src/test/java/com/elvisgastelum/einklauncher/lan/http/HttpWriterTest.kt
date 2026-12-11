package com.elvisgastelum.einklauncher.lan.http

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HttpWriterTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun written(response: HttpResponse): String {
        val out = ByteArrayOutputStream()
        HttpWriter.write(response, out)
        return out.toString(Charsets.UTF_8)
    }

    @Test
    fun writesStatusHeadersLengthAndClosesTheConnection() {
        val text = written(HttpResponse.text(404, "Not found."))
        assertTrue(text.startsWith("HTTP/1.1 404 Not Found\r\n"))
        assertTrue(text.contains("Content-Type: text/plain; charset=utf-8\r\n"))
        assertTrue(text.contains("Content-Length: 10\r\n"))
        assertTrue(text.contains("Connection: close\r\n"))
        assertTrue(text.endsWith("\r\n\r\nNot found."))
    }

    @Test
    fun streamsFilesWithTheirLength() {
        val file = File(temp.root, "Dune.epub").apply { writeText("spice") }
        val text = written(HttpResponse(200, emptyList(), HttpResponse.Body.FileContent(file, file.length())))
        assertTrue(text.contains("Content-Length: 5\r\n"))
        assertTrue(text.endsWith("\r\n\r\nspice"))
    }

    @Test
    fun refusesLineBreaksInHeaders() {
        val response = HttpResponse(200, listOf("X-Name" to "a\r\nSet-Cookie: evil=1"))
        assertThrows(IllegalArgumentException::class.java) { written(response) }
    }

    @Test
    fun redirectsWithSeeOther() {
        val text = written(HttpResponse.redirect("/?path=Books"))
        assertTrue(text.startsWith("HTTP/1.1 303 See Other\r\n"))
        assertTrue(text.contains("Location: /?path=Books\r\n"))
        assertEquals(0, HttpResponse.redirect("/").bodyText().length)
    }

    private fun streamed(response: HttpResponse): ByteArray {
        val out = ByteArrayOutputStream()
        HttpWriter.write(response, out)
        return out.toByteArray()
    }

    @Test
    fun sendsAStreamChunkedWithoutContentLength() {
        val response = HttpResponse(
            200,
            listOf("Content-Type" to "application/zip"),
            HttpResponse.Body.Stream { out ->
                out.write("hel".toByteArray())
                out.write("lo".toByteArray())
            },
        )
        val text = written(response)
        assertEquals(
            "HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nTransfer-Encoding: chunked\r\n" +
                "Connection: close\r\n\r\n5\r\nhello\r\n0\r\n\r\n",
            text,
        )
        assertTrue(!text.contains("Content-Length"))
        assertEquals("", response.bodyText())
    }

    @Test
    fun emptyWritesEmitNoChunkAndCloseKeepsTheSocketOpen() {
        val socket = object : ByteArrayOutputStream() {
            var closed = false
            override fun close() {
                closed = true
            }
        }
        HttpWriter.write(
            HttpResponse(
                200,
                emptyList(),
                HttpResponse.Body.Stream { out ->
                    out.write(ByteArray(0))
                    out.write("ab".toByteArray())
                    out.write(ByteArray(0), 0, 0)
                    out.close()
                },
            ),
            socket,
        )
        assertTrue(socket.toString(Charsets.UTF_8).endsWith("\r\n\r\n2\r\nab\r\n0\r\n\r\n"))
        assertTrue(!socket.closed)
    }

    @Test
    fun splitsALargeStreamIntoChunksOfAtMost64Kb() {
        val data = ByteArray(200_000) { (it * 31).toByte() }
        val bytes = streamed(HttpResponse(200, emptyList(), HttpResponse.Body.Stream { it.write(data) }))
        val head = "\r\n\r\n".toByteArray()
        var pos = (0..bytes.size - 4).first { i -> head.indices.all { bytes[i + it] == head[it] } } + 4
        val body = ByteArrayOutputStream()
        while (true) {
            val eol = (pos until bytes.size).first { bytes[it] == '\r'.code.toByte() }
            val size = String(bytes, pos, eol - pos, Charsets.US_ASCII).toInt(16)
            pos = eol + 2
            if (size == 0) break
            assertTrue(size <= 64 * 1024)
            body.write(bytes, pos, size)
            pos += size + 2
        }
        assertEquals(data.toList(), body.toByteArray().toList())
    }

    @Test
    fun aFailingStreamLeavesNoLastChunk() {
        val out = ByteArrayOutputStream()
        val response = HttpResponse(
            200,
            emptyList(),
            HttpResponse.Body.Stream {
                it.write("partial".toByteArray())
                throw IOException("disk gone")
            },
        )
        assertThrows(IOException::class.java) { HttpWriter.write(response, out) }
        assertTrue(!out.toString(Charsets.UTF_8).contains("0\r\n\r\n"))
    }
}
