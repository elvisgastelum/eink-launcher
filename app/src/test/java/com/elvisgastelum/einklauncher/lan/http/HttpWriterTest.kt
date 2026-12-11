package com.elvisgastelum.einklauncher.lan.http

import java.io.ByteArrayOutputStream
import java.io.File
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
}
