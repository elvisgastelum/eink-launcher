package com.elvisgastelum.einklauncher.lan.http

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpParserTest {

    private fun parse(raw: String): ParseResult =
        HttpParser.parse(ByteArrayInputStream(raw.toByteArray(Charsets.ISO_8859_1)))

    private fun parsed(raw: String): HttpRequest {
        val result = parse(raw)
        assertTrue("Expected a parsed request, got $result", result is ParseResult.Parsed)
        return (result as ParseResult.Parsed).request
    }

    private fun rejectedStatus(raw: String): Int {
        val result = parse(raw)
        assertTrue("Expected a rejection, got $result", result is ParseResult.Rejected)
        return (result as ParseResult.Rejected).status
    }

    @Test
    fun parsesMethodPathQueryAndHeaders() {
        val request = parsed(
            "GET /?path=Books%2FThe%20Hobbit&x=a+b HTTP/1.1\r\nHost: 192.168.1.5:8080\r\nCookie: a=1; lan_session=abc\r\n\r\n",
        )
        assertEquals("GET", request.method)
        assertEquals("/", request.path)
        assertEquals("Books/The Hobbit", request.query["path"])
        assertEquals("a b", request.query["x"])
        assertEquals("192.168.1.5:8080", request.header("HOST"))
        assertEquals(listOf("abc"), request.cookieValues("lan_session"))
    }

    @Test
    fun acceptsBareLineFeedsAndLeadingEmptyLines() {
        val request = parsed("\r\nGET /download?path=a HTTP/1.0\nHost: h\n\n")
        assertEquals("/download", request.path)
        assertEquals("a", request.query["path"])
    }

    @Test
    fun clientThatSendsNothingIsClosed() {
        assertEquals(ParseResult.Closed, parse(""))
        assertEquals(ParseResult.Closed, parse("GET / HTTP/1.1\r\nHost: h\r\n"))
    }

    @Test
    fun rejectsMalformedRequestLines() {
        assertEquals(400, rejectedStatus("GET /\r\n\r\n"))
        assertEquals(400, rejectedStatus("GET  / HTTP/1.1\r\n\r\n"))
        assertEquals(400, rejectedStatus("get / HTTP/1.1\r\n\r\n"))
        assertEquals(400, rejectedStatus("GET http://evil.example/ HTTP/1.1\r\n\r\n"))
        assertEquals(400, rejectedStatus("GET * HTTP/1.1\r\n\r\n"))
        assertEquals(400, rejectedStatus("GET /#frag HTTP/1.1\r\n\r\n"))
        assertEquals(505, rejectedStatus("GET / HTTP/2.0\r\n\r\n"))
    }

    @Test
    fun rejectsMalformedHeaders() {
        assertEquals(400, rejectedStatus("GET / HTTP/1.1\r\nHost h\r\n\r\n"))
        assertEquals(400, rejectedStatus("GET / HTTP/1.1\r\nHost: h\r\n folded\r\n\r\n"))
        assertEquals(400, rejectedStatus("GET / HTTP/1.1\r\nHo st: h\r\n\r\n"))
        assertEquals(400, rejectedStatus("GET / HTTP/1.1\r\nHost: a\r\nHost: b\r\n\r\n"))
        assertEquals(400, rejectedStatus("POST / HTTP/1.1\r\nContent-Length: 1\r\nContent-Length: 1\r\n\r\n"))
        assertEquals(400, rejectedStatus("POST / HTTP/1.1\r\nContent-Length: -1\r\n\r\n"))
        assertEquals(400, rejectedStatus("POST / HTTP/1.1\r\nContent-Length: 1x\r\n\r\n"))
    }

    @Test
    fun rejectsChunkedBodies() {
        assertEquals(501, rejectedStatus("POST /signin HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n"))
    }

    @Test
    fun rejectsHeadsLargerThanTheLimit() {
        val big = "GET / HTTP/1.1\r\nX-Big: " + "a".repeat(HttpParser.MAX_HEAD_BYTES) + "\r\n\r\n"
        assertEquals(431, rejectedStatus(big))
    }

    @Test
    fun rejectsBadQueryEncoding() {
        assertEquals(400, rejectedStatus("GET /?path=%zz HTTP/1.1\r\n\r\n"))
        assertEquals(400, rejectedStatus("GET /?path=%2 HTTP/1.1\r\n\r\n"))
        // Overlong UTF-8 for "." must not decode to a dot.
        assertEquals(400, rejectedStatus("GET /?path=%c0%ae%c0%ae HTTP/1.1\r\n\r\n"))
        // Two values for one key are ambiguous.
        assertEquals(400, rejectedStatus("GET /?path=a&path=b HTTP/1.1\r\n\r\n"))
    }

    @Test
    fun bodyStopsAtContentLength() {
        val request = parsed("POST /signin HTTP/1.1\r\nHost: h\r\nContent-Length: 5\r\n\r\npin=1EXTRA")
        assertEquals(5L, request.contentLength)
        assertEquals("pin=1", request.body.readBytes().toString(Charsets.ISO_8859_1))
    }

    @Test
    fun timesOutSlowClients() {
        val result = HttpParser.parse(ByteArrayInputStream("GET / HTTP/1.1\r\n".toByteArray())) { true }
        assertEquals(ParseResult.Rejected(408), result)
    }

    @Test
    fun urlCodingRoundTripsPathsAndRejectsBadBytes() {
        val name = "Books/C++ & más 100%.epub"
        val encoded = UrlCoding.encode(name)
        assertEquals("Books/C%2B%2B%20%26%20m%C3%A1s%20100%25.epub", encoded)
        assertEquals(name, UrlCoding.decode(encoded, plusAsSpace = true))
        assertNull(UrlCoding.decode("%ff", plusAsSpace = true))
        assertNull(UrlCoding.decode("%ed%a0%80", plusAsSpace = true))
        assertEquals("a+b", UrlCoding.decode("a+b", plusAsSpace = false))
    }
}
