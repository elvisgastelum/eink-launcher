package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.HttpWriter
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Android/data and Android/obb stay off the web portal: not listed, not offered in the Move dialog, not in any .zip,
 * and opening one by address shows the notice with nothing to create or upload.
 */
class LanHiddenFoldersTest {
    @get:Rule
    val temp = TemporaryFolder()

    private var now = 0L
    private lateinit var root: File
    private lateinit var router: LanRouter
    private lateinit var session: String

    @Before
    fun setUp() {
        root = temp.newFolder("storage")
        File(root, "Android/media").mkdirs()
        File(root, "Android/media/song.txt").writeText("tune")
        File(root, "Android/data/com.example").mkdirs()
        File(root, "Android/data/com.example/secret.txt").writeText("data")
        File(root, "Android/obb/com.example").mkdirs()
        File(root, "Android/obb/com.example/main.obb").writeText("obb")
        File(root, "Books").mkdirs()
        File(root, "Books/Dune.epub").writeText("dune")
        val auth = LanAuth(SequenceRandom(482913, 105726), nanoTime = { now }, sleep = { now += it })
        val clock = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC)
        router = LanRouter(SharedStorage(root), auth, LanPages("E-Ink Launcher", clock)) { it == HOST }
        session = router.handle(
            rawRequest("POST", "/signin", HOST, listOf("Content-Type" to FORM, "Origin" to ORIGIN), "pin=482913&next=%2F"),
        ).headerValues("Set-Cookie").first { it.startsWith(LanRouter.SESSION_COOKIE) }.substringBefore(';')
    }

    @Test
    fun androidListsMediaButNotDataOrObb() {
        val html = get("/files?path=Android").bodyText()
        assertTrue(html, html.contains("""href="/files?path=Android/media""""))
        val lower = html.lowercase()
        assertFalse(html, lower.contains("?path=android/data"))
        assertFalse(html, lower.contains("?path=android/obb"))
        assertFalse(html, lower.contains("""value="data""""))
        assertFalse(html, lower.contains("""value="obb""""))
        assertFalse(html, lower.contains(">data<"))
        assertFalse(html, lower.contains(">obb<"))
    }

    @Test
    fun dataAndObbOpenedByAddressShowTheNoticeWithoutNewFolderOrUpload() {
        listOf("Android/data", "Android/obb").forEach { path ->
            val response = get("/files?path=$path")
            assertEquals(path, 200, response.status)
            assertNoticeOnly(path, response.bodyText(), "com.example")
        }
    }

    @Test
    fun anotherSpellingIsHiddenToo() {
        // Only this spelling is on disk, so a case-insensitive file system (macOS) cannot fold it into Android/data.
        File(root, "Android").deleteRecursively()
        File(root, "android/DATA/com.other").mkdirs()
        File(root, "android/DATA/com.other/x.txt").writeText("x")
        val android = get("/files?path=android").bodyText()
        assertFalse(android, android.lowercase().contains("?path=android/data"))
        val spelled = get("/files?path=android/DATA")
        assertEquals(200, spelled.status)
        assertNoticeOnly("android/DATA", spelled.bodyText(), "com.other")
    }

    @Test
    fun aLinkThatLeadsThereIsHiddenToo() {
        Files.createSymbolicLink(File(root, "Shortcut").toPath(), File(root, "Android/data").toPath())
        val top = get("/files").bodyText()
        assertFalse(top, top.contains("?path=Shortcut"))
        val opened = get("/files?path=Shortcut")
        assertEquals(200, opened.status)
        assertNoticeOnly("Shortcut", opened.bodyText(), "com.example")
    }

    @Test
    fun theMoveDialogDoesNotListDataOrObb() {
        val html = get("/move?path=Android&from=Books&item=Dune.epub").bodyText()
        assertTrue(html, html.contains("""<a href="/move?path=Android/media&amp;from=Books&amp;item=Dune.epub">"""))
        val lower = html.lowercase()
        assertFalse(html, lower.contains("move?path=android/data"))
        assertFalse(html, lower.contains("move?path=android/obb"))
    }

    @Test
    fun aZipOfAndroidLeavesOutDataAndObb() {
        val response = get("/download?path=Android")
        assertEquals(200, response.status)
        val entries = unzip(dechunk(written(response)))
        assertEquals("tune", entries["Android/media/song.txt"])
        assertNoHiddenEntries(entries)
    }

    @Test
    fun aZipOfTheRootLeavesOutDataAndObb() {
        val response = post("/selection", "item" to "Android", "item" to "Books", "do" to "zip")
        assertEquals(200, response.status)
        val entries = unzip(dechunk(written(response)))
        assertEquals("tune", entries["Android/media/song.txt"])
        assertEquals("dune", entries["Books/Dune.epub"])
        assertNoHiddenEntries(entries)
    }

    @Test
    fun aZipOfAFileSelectedInsideDataLeavesItOut() {
        val response = post("/selection?path=Android/data/com.example", "item" to "secret.txt", "do" to "zip")
        assertEquals(200, response.status)
        val entries = unzip(dechunk(written(response)))
        assertTrue("entries: ${entries.keys}", entries.isEmpty())
    }

    private fun assertNoticeOnly(path: String, html: String, hiddenName: String) {
        assertTrue("$path: $html", html.contains("Android doesn't let apps read this folder."))
        assertFalse("$path has New folder", html.contains("""id="new-folder""""))
        assertFalse("$path has Upload files", html.contains("""id="upload""""))
        assertFalse("$path has a drop zone", html.contains("""id="drop""""))
        assertFalse("$path lists $hiddenName", html.contains(hiddenName))
    }

    private fun assertNoHiddenEntries(entries: Map<String, String>) {
        val bad = entries.keys.filter { it.lowercase().startsWith("android/data") || it.lowercase().startsWith("android/obb") }
        assertTrue("hidden entries in the zip: $bad", bad.isEmpty())
    }

    // Helpers

    private fun get(target: String, cookie: String? = session): HttpResponse =
        router.handle(rawRequest("GET", target, HOST, listOfNotNull(cookie?.let { "Cookie" to it })))

    private fun post(target: String, vararg fields: Pair<String, String>, cookie: String? = session): HttpResponse {
        val body = fields.joinToString("&") { (k, v) -> "$k=${UrlCoding.encode(v, keepSlash = false)}" }
        val headers = listOfNotNull("Content-Type" to FORM, "Origin" to ORIGIN, cookie?.let { "Cookie" to it })
        return router.handle(rawRequest("POST", target, HOST, headers, body))
    }

    private fun written(response: HttpResponse): ByteArray = ByteArrayOutputStream().also { HttpWriter.write(response, it) }.toByteArray()

    /** The body of a chunked response. */
    private fun dechunk(raw: ByteArray): ByteArray {
        val text = String(raw, Charsets.ISO_8859_1)
        var at = text.indexOf("\r\n\r\n") + 4
        assertTrue(text.substring(0, at).contains("Transfer-Encoding: chunked\r\n"))
        val body = ByteArrayOutputStream()
        while (true) {
            val lineEnd = text.indexOf("\r\n", at)
            val size = text.substring(at, lineEnd).toInt(16)
            at = lineEnd + 2
            if (size == 0) break
            body.write(raw, at, size)
            at += size + 2
        }
        return body.toByteArray()
    }

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val entries = sortedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return entries
    }

    private companion object {
        const val HOST = "192.168.1.5:8080"
        const val ORIGIN = "http://$HOST"
        const val FORM = "application/x-www-form-urlencoded"
    }
}
