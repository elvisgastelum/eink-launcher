package com.elvisgastelum.einklauncher.lan.http

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class MultipartReaderTest {
    private val b = "XyZ-boundary"

    private class Slow(private val bytes: ByteArray, private val random: Random?) : InputStream() {
        private var pos = 0

        override fun read(): Int = if (pos < bytes.size) bytes[pos++].toInt() and 0xFF else -1

        override fun read(buf: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (pos >= bytes.size) return -1
            val n = minOf(len, bytes.size - pos, if (random == null) 1 else 1 + random.nextInt(7))
            System.arraycopy(bytes, pos, buf, off, n)
            pos += n
            return n
        }
    }

    private fun part(name: String, filename: String?, content: ByteArray, type: String? = null): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("--$b\r\n".toByteArray())
        val fn = if (filename != null) "; filename=\"$filename\"" else ""
        out.write("Content-Disposition: form-data; name=\"$name\"$fn\r\n".toByteArray())
        if (type != null) out.write("Content-Type: $type\r\n".toByteArray())
        out.write("\r\n".toByteArray())
        out.write(content)
        out.write("\r\n".toByteArray())
        return out.toByteArray()
    }

    private fun body(vararg parts: ByteArray, tail: String = "--$b--\r\n"): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        out.write(tail.toByteArray())
        return out.toByteArray()
    }

    private data class Got(val name: String, val filename: String?, val type: String?, val bytes: ByteArray)

    private fun readAll(input: InputStream): List<Got> {
        val reader = MultipartReader(input, b)
        val result = mutableListOf<Got>()
        while (true) {
            val p = reader.nextPart() ?: break
            result += Got(p.name, p.filename, p.contentType, p.body.readBytes())
        }
        return result
    }

    private fun variants(bytes: ByteArray): List<InputStream> =
        listOf(ByteArrayInputStream(bytes), Slow(bytes, null), Slow(bytes, Random(7)), Slow(bytes, Random(99)))

    @Test
    fun boundaryOfAcceptsTokenQuotedAndCaseVariants() {
        assertEquals("abc", MultipartReader.boundaryOf("multipart/form-data; boundary=abc"))
        assertEquals("abc", MultipartReader.boundaryOf("Multipart/Form-Data;Boundary=abc"))
        assertEquals("a b:c", MultipartReader.boundaryOf("multipart/form-data;  boundary=\"a b:c\""))
        assertEquals("abc", MultipartReader.boundaryOf("multipart/form-data; charset=x; boundary=abc"))
        assertEquals("x".repeat(70), MultipartReader.boundaryOf("multipart/form-data; boundary=" + "x".repeat(70)))
    }

    @Test
    fun boundaryOfRefusesOtherInput() {
        assertNull(MultipartReader.boundaryOf(null))
        assertNull(MultipartReader.boundaryOf(""))
        assertNull(MultipartReader.boundaryOf("text/plain; boundary=abc"))
        assertNull(MultipartReader.boundaryOf("multipart/form-data"))
        assertNull(MultipartReader.boundaryOf("multipart/form-data; boundary="))
        assertNull(MultipartReader.boundaryOf("multipart/form-data; boundary=\"\""))
        assertNull(MultipartReader.boundaryOf("multipart/form-data; boundary=" + "x".repeat(71)))
        assertNull(MultipartReader.boundaryOf("multipart/form-data; boundary=a\"b"))
        assertNull(MultipartReader.boundaryOf("multipart/form-data; boundary=\"ab \""))
        assertNull(MultipartReader.boundaryOf("multipart/form-data; boundary=\"aéb\""))
        assertNull(MultipartReader.boundaryOf("multipart/form-data; boundary=\"a<b\""))
    }

    @Test
    fun readsOneFilePart() {
        val data = "spice".toByteArray()
        for (input in variants(body(part("file", "Dune.epub", data, "application/epub+zip")))) {
            val got = readAll(input)
            assertEquals(1, got.size)
            assertEquals("file", got[0].name)
            assertEquals("Dune.epub", got[0].filename)
            assertEquals("application/epub+zip", got[0].type)
            assertArrayEquals(data, got[0].bytes)
        }
    }

    @Test
    fun readsSeveralFilesAndAPlainField() {
        val bytes = body(
            part("path", null, "Books/Sci".toByteArray()),
            part("file", "a.txt", "one".toByteArray(), "text/plain"),
            part("file", "b.txt", "two".toByteArray()),
        )
        for (input in variants(bytes)) {
            val got = readAll(input)
            assertEquals(listOf("path", "file", "file"), got.map { it.name })
            assertEquals(listOf(null, "a.txt", "b.txt"), got.map { it.filename })
            assertEquals(listOf(null, "text/plain", null), got.map { it.type })
            assertEquals(listOf("Books/Sci", "one", "two"), got.map { String(it.bytes) })
        }
    }

    @Test
    fun readsEmptyFiles() {
        val bytes = body(part("file", "", ByteArray(0)), part("file", "a.txt", ByteArray(0)))
        for (input in variants(bytes)) {
            val got = readAll(input)
            assertEquals(listOf("", "a.txt"), got.map { it.filename })
            assertEquals(listOf(0, 0), got.map { it.bytes.size })
        }
    }

    @Test
    fun keepsBinaryContentThatLooksLikeFraming() {
        val tricky = ByteArrayOutputStream().apply {
            write("a\rb\nc--d\r\n--e\r\n".toByteArray())
            write("\r\n--XyZ-boundar".toByteArray()) // partial boundary right before the real one
            write(byteArrayOf(0, -1, -2, 13, 10, 45, 45))
            write("\r\n--".toByteArray())
        }.toByteArray()
        val big = ByteArray(300_000) { (it % 251).toByte() }
        val bytes = body(part("f", "t.bin", tricky), part("g", "big.bin", big))
        for (input in variants(bytes)) {
            val got = readAll(input)
            assertArrayEquals(tricky, got[0].bytes)
            assertArrayEquals(big, got[1].bytes)
        }
    }

    @Test
    fun decodesFileNames() {
        val bytes = body(
            part("f", "Café ñ.epub", "1".toByteArray()),
            part("f", "say %22hi%22.txt", "2".toByteArray()),
            part("f", "a;b\\c.txt", "3".toByteArray()),
            part("f", "x%0Ay.txt", "4".toByteArray()),
        )
        val got = readAll(ByteArrayInputStream(bytes))
        assertEquals(
            listOf("Café ñ.epub", "say \"hi\".txt", "a;b\\c.txt", "x%0Ay.txt"),
            got.map { it.filename },
        )
    }

    @Test
    fun skippingAPartDrainsItsBody() {
        val bytes = body(part("a", "a.bin", ByteArray(200_000) { 5 }), part("b", null, "kept".toByteArray()))
        val reader = MultipartReader(ByteArrayInputStream(bytes), b)
        assertEquals("a", reader.nextPart()!!.name)
        val second = reader.nextPart()!!
        assertEquals("kept", String(second.body.readBytes()))
        assertNull(reader.nextPart())
    }

    @Test
    fun readsByteAtATimeAndIgnoresTheEpilogue() {
        val bytes = body(part("a", null, "xy".toByteArray()), tail = "--$b--\r\njunk that is never read")
        val reader = MultipartReader(ByteArrayInputStream(bytes), b)
        val p = reader.nextPart()!!
        assertEquals('x'.code, p.body.read())
        assertEquals('y'.code, p.body.read())
        assertEquals(-1, p.body.read())
        assertEquals(-1, p.body.read())
        assertNull(reader.nextPart())
    }

    @Test
    fun failsWithoutAnOpeningBoundary() {
        val bytes = "preamble\r\n".toByteArray() + body(part("a", null, "x".toByteArray()))
        assertThrows(MultipartException::class.java) { MultipartReader(ByteArrayInputStream(bytes), b).nextPart() }
        assertThrows(MultipartException::class.java) { MultipartReader(ByteArrayInputStream(ByteArray(0)), b).nextPart() }
    }

    @Test
    fun failsWhenTheBodyEndsInsideAPart() {
        val bytes = "--$b\r\nContent-Disposition: form-data; name=\"a\"\r\n\r\nhalf".toByteArray()
        for (input in variants(bytes)) {
            val p = MultipartReader(input, b).nextPart()!!
            assertThrows(MultipartException::class.java) { p.body.readBytes() }
        }
    }

    @Test
    fun failsWhenThereIsNoClosingDelimiter() {
        val bytes = part("a", null, "x".toByteArray())
        val reader = MultipartReader(ByteArrayInputStream(bytes), b)
        assertNotNull(reader.nextPart())
        assertThrows(MultipartException::class.java) { reader.nextPart() }
    }

    @Test
    fun failsOnOversizedHeaders() {
        val bytes = "--$b\r\nContent-Disposition: form-data; name=\"a\"\r\nX-Big: ${"v".repeat(9000)}\r\n\r\nx\r\n--$b--"
        assertThrows(MultipartException::class.java) {
            MultipartReader(ByteArrayInputStream(bytes.toByteArray()), b).nextPart()
        }
        val many = "--$b\r\nContent-Disposition: form-data; name=\"a\"\r\n" + "X: 1\r\n".repeat(25) + "\r\nx\r\n--$b--"
        assertThrows(MultipartException::class.java) {
            MultipartReader(ByteArrayInputStream(many.toByteArray()), b).nextPart()
        }
    }

    @Test
    fun failsOnBadContentDisposition() {
        val none = "--$b\r\nContent-Type: text/plain\r\n\r\nx\r\n--$b--"
        assertThrows(MultipartException::class.java) { MultipartReader(ByteArrayInputStream(none.toByteArray()), b).nextPart() }
        val attachment = "--$b\r\nContent-Disposition: attachment; name=\"a\"\r\n\r\nx\r\n--$b--"
        assertThrows(MultipartException::class.java) { MultipartReader(ByteArrayInputStream(attachment.toByteArray()), b).nextPart() }
        val noName = "--$b\r\nContent-Disposition: form-data\r\n\r\nx\r\n--$b--"
        assertThrows(MultipartException::class.java) { MultipartReader(ByteArrayInputStream(noName.toByteArray()), b).nextPart() }
    }

    @Test
    fun failsOnMoreThan1000Parts() {
        val one = part("a", null, "x".toByteArray())
        val out = ByteArrayOutputStream()
        repeat(1001) { out.write(one) }
        out.write("--$b--".toByteArray())
        val reader = MultipartReader(ByteArrayInputStream(out.toByteArray()), b)
        repeat(1000) { assertNotNull(reader.nextPart()) }
        assertThrows(MultipartException::class.java) { reader.nextPart() }
    }
}
