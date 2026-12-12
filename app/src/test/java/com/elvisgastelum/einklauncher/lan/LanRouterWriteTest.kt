package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.http.HttpParser
import com.elvisgastelum.einklauncher.lan.http.HttpRequest
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.HttpWriter
import com.elvisgastelum.einklauncher.lan.http.ParseResult
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import java.util.zip.ZipInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** New folder, rename, move, delete, upload and folder downloads through the router, as a browser uses them. */
class LanRouterWriteTest {
    @get:Rule
    val temp = TemporaryFolder()

    private var now = 0L
    private lateinit var root: File
    private lateinit var outside: File
    private lateinit var router: LanRouter
    private lateinit var session: String

    @Before
    fun setUp() {
        root = temp.newFolder("storage")
        outside = temp.newFolder("outside")
        File(outside, "secret.txt").writeText("TOP-SECRET")
        File(root, "Books/Calibre/Old").mkdirs()
        File(root, "Books/Dune.epub").writeText("spice")
        File(root, "Books/Calibre/Emma.epub").writeText("emma")
        File(root, "Books/Calibre/Old/Persuasion.epub").writeText("persuasion")
        File(root, "Documents/Papers").mkdirs()
        val auth = LanAuth(SequenceRandom(482913, 105726), nanoTime = { now }, sleep = { now += it })
        val clock = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC)
        router = LanRouter(SharedStorage(root), auth, LanPages("E-Ink Launcher", clock)) { it == HOST }
        session = signIn()
    }

    private fun signIn(): String {
        val response = router.handle(
            rawRequest(
                "POST",
                "/signin",
                HOST,
                listOf("Content-Type" to FORM, "Origin" to ORIGIN),
                "pin=482913&next=%2F",
            ),
        )
        return response.headerValues("Set-Cookie").first { it.startsWith(LanRouter.SESSION_COOKIE) }.substringBefore(';')
    }

    private fun get(target: String, cookie: String? = session): HttpResponse =
        router.handle(rawRequest("GET", target, HOST, listOfNotNull(cookie?.let { "Cookie" to it })))

    private fun post(
        target: String,
        vararg fields: Pair<String, String>,
        cookie: String? = session,
        origin: String? = ORIGIN,
    ): HttpResponse {
        val body = fields.joinToString("&") { (k, v) -> "$k=${UrlCoding.encode(v, keepSlash = false)}" }
        val headers = listOfNotNull("Content-Type" to FORM, origin?.let { "Origin" to it }, cookie?.let { "Cookie" to it })
        return router.handle(rawRequest("POST", target, HOST, headers, body))
    }

    private fun upload(
        target: String,
        vararg files: Pair<String, ByteArray>,
        origin: String? = ORIGIN,
        skipped: List<String> = emptyList(),
        keepAlive: () -> Unit = {},
    ): HttpResponse {
        val boundary = "----formdata7Hq"
        val body = ByteArrayOutputStream()
        for (folder in skipped) {
            body.write("--$boundary\r\nContent-Disposition: form-data; name=\"skipped\"\r\n\r\n$folder\r\n".toByteArray())
        }
        for ((name, bytes) in files) {
            body.write("--$boundary\r\nContent-Disposition: form-data; name=\"files\"; filename=\"$name\"\r\n".toByteArray())
            body.write("Content-Type: application/octet-stream\r\n\r\n".toByteArray())
            body.write(bytes)
            body.write("\r\n".toByteArray())
        }
        body.write("--$boundary--\r\n".toByteArray())
        val headers = listOfNotNull(
            "Content-Type" to "multipart/form-data; boundary=$boundary",
            origin?.let { "Origin" to it },
            "Cookie" to session,
        )
        return router.handle(rawBytesRequest("POST", target, headers, body.toByteArray()), keepAlive)
    }

    /** Like [rawRequest], for a binary body. */
    private fun rawBytesRequest(method: String, target: String, headers: List<Pair<String, String>>, body: ByteArray): HttpRequest {
        val head = StringBuilder("$method $target HTTP/1.1\r\nHost: $HOST\r\n")
        headers.forEach { (name, value) -> head.append(name).append(": ").append(value).append("\r\n") }
        head.append("Content-Length: ").append(body.size).append("\r\n\r\n")
        val parsed = HttpParser.parse(ByteArrayInputStream(head.toString().toByteArray(Charsets.UTF_8) + body))
        check(parsed is ParseResult.Parsed) { "Request did not parse: $parsed" }
        return parsed.request
    }

    /** Follows a 303 the way a browser does: GET the Location with the session and any notice cookie. */
    private fun follow(response: HttpResponse): HttpResponse {
        assertEquals(response.bodyText(), 303, response.status)
        val notice = response.headerValues("Set-Cookie").firstOrNull { it.startsWith(LanRouter.NOTICE_COOKIE) }?.substringBefore(';')
        return get(response.header("Location")!!, cookie = listOfNotNull(session, notice).joinToString("; "))
    }

    private fun assertRedirectsTo(location: String, response: HttpResponse) {
        assertEquals(response.bodyText(), 303, response.status)
        assertEquals(location, response.header("Location"))
    }

    private fun names(path: String): Set<String> = File(root, path).list().orEmpty().toSet()

    // The files page

    @Test
    fun theFilesPageHasNewFolderUploadAndAMenuOnEveryRow() {
        val html = get("/files?path=Books").bodyText()
        assertTrue(html, html.contains("""<a class="btn plain" id="new-folder" href="/new-folder?path=Books">New folder</a>"""))
        assertTrue(html, html.contains("""<form id="upload" method="post" action="/upload?path=Books" enctype="multipart/form-data""""))
        assertTrue(html, html.contains("""<input class="vh" id="upload-files" type="file" name="files" multiple>"""))
        assertTrue(html, html.contains("""<summary aria-label="Actions for Dune.epub">"""))
        assertTrue(html, html.contains("""<a href="/rename?path=Books&amp;item=Dune.epub">Rename</a>"""))
        assertTrue(html, html.contains("""<a href="/move?path=Books&amp;from=Books&amp;item=Dune.epub">Move</a>"""))
        assertTrue(html, html.contains("""<a href="/delete?path=Books&amp;item=Dune.epub">Delete</a>"""))
        assertTrue(html, html.contains("""<a class="dl" href="/download?path=Books/Dune.epub" aria-label="Download Dune.epub" download>Download</a>"""))
        // A folder has no Download link of its own; its menu offers the .zip.
        assertTrue(html, html.contains("""<a href="/download?path=Books/Calibre" download>Download .zip</a>"""))
        assertFalse(html, html.contains("""aria-label="Download Calibre""""))
    }

    @Test
    fun theFilesScriptIsAllowedByTheContentSecurityPolicy() {
        val response = get("/files?path=Books")
        val script = Regex("<script>(.*?)</script>", RegexOption.DOT_MATCHES_ALL).find(response.bodyText())!!.groupValues[1]
        val hash = "'sha256-" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(script.toByteArray())) + "'"
        val csp = response.header("Content-Security-Policy")!!
        assertTrue(csp, Regex("script-src [^;]*\\Q$hash\\E").containsMatchIn(csp))
        assertFalse(csp, csp.contains("connect-src"))
    }

    // New folder

    @Test
    fun newFolderOpensADialogOverTheDimmedFolder() {
        val response = get("/new-folder?path=Books")
        val html = response.bodyText()
        assertEquals(200, response.status)
        assertTrue(html, html.contains("""<main class="files-page dim" id="files" inert>"""))
        assertTrue(html, html.contains("""role="dialog" aria-modal="true""""))
        assertTrue(html, html.contains("""<form method="post" action="/new-folder?path=Books" data-once>"""))
        assertTrue(html, html.contains("""name="name" type="text" value="""""))
        assertTrue(html, html.contains("""<a class="btn plain" href="/files?path=Books" data-cancel>Cancel</a>"""))
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun newFolderMakesTheFolderAndGoesBack() {
        assertRedirectsTo("/files?path=Books", post("/new-folder?path=Books", "name" to "  Papers  "))
        assertTrue(File(root, "Books/Papers").isDirectory)
        assertRedirectsTo("/files", post("/new-folder?path=", "name" to "Music"))
        assertTrue(File(root, "Music").isDirectory)
    }

    @Test
    fun aTakenNameIsRefusedWithAClearMessageAndTheTypedName() {
        val folder = post("/new-folder?path=Books", "name" to "Calibre")
        assertEquals(409, folder.status)
        assertTrue(folder.bodyText().contains("Books already has a folder named Calibre."))
        assertTrue(folder.bodyText().contains("""value="Calibre""""))
        assertTrue(folder.bodyText().contains("""aria-invalid="true""""))
        val file = post("/new-folder?path=Books", "name" to "Dune.epub")
        assertTrue(file.bodyText().contains("Books already has a file named Dune.epub."))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
    }

    @Test
    fun badNamesAreRefusedAndNothingIsMade() {
        mapOf(
            "" to "Enter a name.",
            "   " to "Enter a name.",
            "../evil" to "Names can&#39;t contain / or \\.",
            "a\\b" to "Names can&#39;t contain / or \\.",
            ".." to "This name isn&#39;t allowed.",
            "x".repeat(256) to "This name is too long for the phone.",
        ).forEach { (name, message) ->
            val response = post("/new-folder?path=Books", "name" to name)
            assertEquals(name, 400, response.status)
            assertTrue("'$name': ${response.bodyText()}", response.bodyText().contains(message))
        }
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
        assertEquals(setOf("Books", "Documents"), names(""))
    }

    // Rename

    @Test
    fun renameShowsTheCurrentNameAndRenames() {
        val dialog = get("/rename?path=Books&item=Dune.epub").bodyText()
        assertTrue(dialog, dialog.contains("""<input type="hidden" name="item" value="Dune.epub">"""))
        assertTrue(dialog, dialog.contains("""value="Dune.epub" autocomplete="off""""))
        assertTrue(dialog, dialog.contains("data-select-base"))

        assertRedirectsTo("/files?path=Books", post("/rename?path=Books", "item" to "Dune.epub", "name" to "Dune Messiah.epub"))
        assertEquals(setOf("Calibre", "Dune Messiah.epub"), names("Books"))
        assertEquals("spice", File(root, "Books/Dune Messiah.epub").readText())
    }

    @Test
    fun renameNeverReplacesAnotherItem() {
        File(root, "Books/Emma.epub").writeText("other")
        val response = post("/rename?path=Books", "item" to "Dune.epub", "name" to "Emma.epub")
        assertEquals(409, response.status)
        assertTrue(response.bodyText().contains("Books already has a file named Emma.epub."))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
        assertEquals("other", File(root, "Books/Emma.epub").readText())
    }

    @Test
    fun aGoneItemSendsTheBrowserBackToItsFolderSayingSoOnce() {
        File(root, "Books/Dune.epub").delete()
        val fromDialog = get("/rename?path=Books&item=Dune.epub")
        assertRedirectsTo("/files?path=Books", fromDialog)
        val page = follow(fromDialog).bodyText()
        assertTrue(page, page.contains("Dune.epub is no longer in Books. It may have been renamed, moved or deleted."))
        assertFalse(get("/files?path=Books").bodyText().contains("no longer in"))

        val fromPost = post("/rename?path=Books", "item" to "Dune.epub", "name" to "Other.epub")
        assertTrue(follow(fromPost).bodyText().contains("Dune.epub is no longer in Books."))
        assertFalse(File(root, "Books/Other.epub").exists())
    }

    // Move

    @Test
    fun moveBrowsesFoldersWithPathAndStartsWhereTheItemIs() {
        val here = get("/move?path=Books&from=Books&item=Dune.epub").bodyText()
        assertTrue(here, here.contains("""<h2 id="dialog-title" tabindex="-1" autofocus>Move Dune.epub</h2>"""))
        assertTrue(here, here.contains("""<a href="/move?path=&amp;from=Books&amp;item=Dune.epub">Storage</a>"""))
        assertTrue(here, here.contains("""<a href="/move?path=Books/Calibre&amp;from=Books&amp;item=Dune.epub">"""))
        assertTrue(here, here.contains("Dune.epub is already in Books."))
        assertTrue(here, here.contains("""<button class="btn filled" type="submit" data-busy="Moving…" disabled aria-describedby="move-hint">Move here</button>"""))

        val documents = get("/move?path=Documents&from=Books&item=Dune.epub").bodyText()
        assertTrue(documents, documents.contains("""<a href="/move?path=Documents/Papers&amp;from=Books&amp;item=Dune.epub">"""))
        assertTrue(documents, documents.contains("""<input type="hidden" name="to" value="Documents">"""))
        assertTrue(documents, documents.contains("""<form method="post" action="/move?path=Books" data-once>"""))
        assertTrue(documents, documents.contains("""<button class="btn filled" type="submit" data-busy="Moving…">Move here</button>"""))
    }

    @Test
    fun moveMovesTheItemAndGoesBackToWhereItWas() {
        assertRedirectsTo("/files?path=Books", post("/move?path=Books", "item" to "Dune.epub", "to" to "Documents/Papers"))
        assertEquals("spice", File(root, "Documents/Papers/Dune.epub").readText())
        assertRedirectsTo("/files?path=Books", post("/move?path=Books", "item" to "Calibre", "to" to ""))
        assertEquals("persuasion", File(root, "Calibre/Old/Persuasion.epub").readText())
        assertEquals(setOf<String>(), names("Books"))
    }

    @Test
    fun aFolderCannotBeMovedIntoItself() {
        val dialog = get("/move?path=Books&from=Books&item=Calibre").bodyText()
        assertTrue("the folder itself is not a way in", dialog.contains("""<li><span class="off">"""))
        val inside = get("/move?path=Books/Calibre/Old&from=Books&item=Calibre").bodyText()
        assertTrue(inside, inside.contains("A folder can&#39;t be moved into itself."))
        assertTrue(inside, inside.contains("disabled aria-describedby=\"move-hint\">Move here"))

        val response = post("/move?path=Books", "item" to "Calibre", "to" to "Books/Calibre/Old")
        assertEquals(409, response.status)
        assertTrue(response.bodyText().contains("A folder can&#39;t be moved into itself."))
        assertTrue(File(root, "Books/Calibre/Old/Persuasion.epub").exists())
    }

    @Test
    fun moveNeverReplacesWhatIsAlreadyThere() {
        File(root, "Documents/Dune.epub").writeText("other")
        val response = post("/move?path=Books", "item" to "Dune.epub", "to" to "Documents")
        assertEquals(409, response.status)
        assertTrue(response.bodyText().contains("Documents already has a file named Dune.epub. Nothing was moved."))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
        assertEquals("other", File(root, "Documents/Dune.epub").readText())
    }

    @Test
    fun aDestinationThatIsGoneShowsTheNearestFolderToChooseAgain() {
        val response = post("/move?path=Books", "item" to "Dune.epub", "to" to "Documents/Gone")
        assertEquals(409, response.status)
        val html = response.bodyText()
        assertTrue(html, html.contains("Gone is no longer there. Choose another folder."))
        assertTrue(html, html.contains("""<input type="hidden" name="to" value="Documents">"""))
        assertTrue(File(root, "Books/Dune.epub").exists())
    }

    @Test
    fun moveTakesSeveralItemsInOneForm() {
        File(root, "Books/Notes.pdf").writeText("notes")
        File(root, "Documents/Notes.pdf").writeText("taken")
        val response = post("/move?path=Books", "item" to "Dune.epub", "item" to "Notes.pdf", "item" to "Calibre", "to" to "Documents")
        val page = follow(response).bodyText()
        assertTrue(page, page.contains("Moved 2 of 3 items to Documents."))
        assertTrue(page, page.contains("Notes.pdf: Documents already has a file with this name."))
        assertEquals(setOf("Notes.pdf"), names("Books"))
        assertEquals(setOf("Calibre", "Dune.epub", "Notes.pdf", "Papers"), names("Documents"))
        assertEquals("taken", File(root, "Documents/Notes.pdf").readText())
    }

    // Delete

    @Test
    fun deleteAsksFirstAndNamesWhatGoes() {
        val file = get("/delete?path=Books&item=Dune.epub")
        assertEquals(200, file.status)
        val html = file.bodyText()
        assertTrue(html, html.contains("""<h2 id="dialog-title">Delete Dune.epub?</h2>"""))
        assertTrue(html, html.contains("Dune.epub will be deleted from the phone. This cannot be undone."))
        assertTrue(html, html.contains("""<form method="post" action="/delete?path=Books" data-once>"""))
        assertTrue(html, html.contains("""<input type="hidden" name="files" value="1">"""))
        assertTrue(html, html.contains("""data-cancel autofocus>Cancel</a>"""))
        assertTrue("the GET deleted nothing", File(root, "Books/Dune.epub").exists())

        val folder = get("/delete?path=Books&item=Calibre").bodyText()
        assertTrue(folder, folder.contains("Calibre and the 2 files inside it will be deleted from the phone. This cannot be undone."))
        val empty = get("/delete?path=Documents&item=Papers").bodyText()
        assertTrue(empty, empty.contains("Papers will be deleted from the phone."))
    }

    @Test
    fun deleteRemovesAFileOrAFolderWithEverythingInIt() {
        assertRedirectsTo("/files?path=Books", post("/delete?path=Books", "item" to "Dune.epub", "files" to "1"))
        assertRedirectsTo("/files?path=Books", post("/delete?path=Books", "item" to "Calibre", "files" to "2"))
        assertEquals(setOf<String>(), names("Books"))
        // A second click is harmless.
        assertRedirectsTo("/files?path=Books", post("/delete?path=Books", "item" to "Dune.epub", "files" to "1"))
    }

    @Test
    fun deleteAsksAgainWhenTheFolderGrewSinceItWasConfirmed() {
        File(root, "Books/Calibre/New.epub").writeText("new")
        val response = post("/delete?path=Books", "item" to "Calibre", "files" to "2")
        assertEquals(409, response.status)
        assertTrue(response.bodyText().contains("Calibre now has 3 files."))
        assertTrue(response.bodyText().contains("""<input type="hidden" name="files" value="3">"""))
        assertTrue(File(root, "Books/Calibre/New.epub").exists())
        assertEquals(409, post("/delete?path=Books", "item" to "Calibre").status)
        assertTrue(File(root, "Books/Calibre").exists())
    }

    @Test
    fun deletingAFolderNeverReachesThroughALink() {
        java.nio.file.Files.createSymbolicLink(File(root, "Books/Calibre/Leak").toPath(), outside.toPath())
        assertRedirectsTo("/files?path=Books", post("/delete?path=Books", "item" to "Calibre", "files" to "3"))
        assertFalse(File(root, "Books/Calibre").exists())
        assertEquals("TOP-SECRET", File(outside, "secret.txt").readText())
    }

    // Upload

    @Test
    fun uploadSavesEveryFileInTheFolderAndGoesBack() {
        val epub = ByteArray(300_000) { (it % 253).toByte() }
        val response = upload("/upload?path=Books", "Emma.epub" to epub, "Café ñ.txt" to "hola".toByteArray())
        assertRedirectsTo("/files?path=Books", response)
        assertNull(response.headerValues("Set-Cookie").firstOrNull { it.startsWith("${LanRouter.NOTICE_COOKIE}=m.") })
        assertArrayEquals(epub, File(root, "Books/Emma.epub").readBytes())
        assertEquals("hola", File(root, "Books/Café ñ.txt").readText())
        assertEquals(setOf("Calibre", "Café ñ.txt", "Dune.epub", "Emma.epub"), names("Books"))
    }

    @Test
    fun uploadNeverOverwritesAndSaysWhichFilesWereSkipped() {
        val response = upload("/upload?path=Books", "Dune.epub" to "new".toByteArray(), "Emma.epub" to "emma".toByteArray())
        assertRedirectsTo("/files?path=Books", response)
        val page = follow(response).bodyText()
        assertTrue(page, page.contains("Uploaded 1 of 2 files to Books."))
        assertTrue(page, page.contains("<li>Dune.epub: Books already has a file with this name.</li>"))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
        assertEquals("emma", File(root, "Books/Emma.epub").readText())
        // The notice shows once; a refresh is a plain GET that uploads nothing.
        assertFalse(get("/files?path=Books").bodyText().contains("Uploaded"))
    }

    @Test
    fun uploadListsTheFoldersADropSkippedEscapedEvenWhenEveryFileWasSaved() {
        val response = upload("/upload?path=Books", "Emma.epub" to "emma".toByteArray(), skipped = listOf("Old <b>stuff</b>", "Maps"))
        val page = follow(response).bodyText()
        assertTrue(page, page.contains("Uploaded 1 of 1 files to Books."))
        assertTrue(page, page.contains("<li>Old &lt;b&gt;stuff&lt;/b&gt;: folders can&#39;t be uploaded.</li>"))
        assertTrue(page, page.contains("<li>Maps: folders can&#39;t be uploaded.</li>"))
        assertFalse(page, page.contains("<b>stuff</b>"))
        assertEquals("emma", File(root, "Books/Emma.epub").readText())
    }

    @Test
    fun uploadIgnoresSkippedFoldersBeyondTheHundredth() {
        val names = (1..101).map { "dir$it" }
        val page = follow(upload("/upload?path=Books", "Emma.epub" to "e".toByteArray(), skipped = names)).bodyText()
        assertTrue(page, page.contains("<li>dir100: folders can&#39;t be uploaded.</li>"))
        assertFalse(page, page.contains("dir101"))
    }

    @Test
    fun uploadIntoAFolderThatIsGoneSaysNothingWasUploaded() {
        val page = follow(upload("/upload?path=Books/Vanished", "Emma.epub" to "e".toByteArray())).bodyText()
        assertTrue(page, page.contains("Vanished is no longer there. Nothing was uploaded."))
        assertFalse(File(root, "Books/Emma.epub").exists())
    }

    @Test
    fun dialogsDescribeThemselvesWithIdsThatExist() {
        val pages = listOf(
            get("/new-folder?path=Books").bodyText(),
            get("/rename?path=Books&item=Dune.epub").bodyText(),
            get("/move?path=Books&from=Books&item=Dune.epub").bodyText(),
            get("/delete?path=Books&item=Dune.epub").bodyText(),
            post("/new-folder?path=Books", "name" to "Calibre").bodyText(),
        )
        for (page in pages) {
            val ids = Regex("""<div class="dialog"[^>]* aria-describedby="([^"]+)"""").find(page)!!.groupValues[1].split(' ')
            assertTrue(page, ids.isNotEmpty())
            for (id in ids) assertTrue("$id in $page", page.contains("id=\"$id\""))
        }
        assertTrue(pages.last().contains("aria-describedby=\"dialog-message dialog-msg\""))
    }

    @Test
    fun theMoveDialogStartsOnItsHeadingAndTheDisabledButtonSaysWhy() {
        val page = get("/move?path=Books&from=Books&item=Dune.epub").bodyText()
        assertTrue(page, page.contains("""<h2 id="dialog-title" tabindex="-1" autofocus>"""))
        assertTrue(page, Regex("""<button[^>]*type="submit"[^>]* disabled aria-describedby="move-hint"""").containsMatchIn(page))
        assertTrue(page, page.contains("id=\"move-hint\""))
        val delete = get("/delete?path=Books&item=Dune.epub").bodyText()
        assertFalse(delete, delete.contains("tabindex=\"-1\""))
        assertTrue(delete, delete.contains("data-cancel autofocus"))
        assertTrue(delete, delete.contains("data-busy=\"Deleting…\""))
    }

    @Test
    fun uploadNamesThatLeaveTheFolderAreRefused() {
        val response = upload("/upload?path=Books", "../evil.txt" to "x".toByteArray(), "..\\evil.txt" to "x".toByteArray())
        val page = follow(response).bodyText()
        assertTrue(page, page.contains("No files were uploaded to Books."))
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
        assertEquals(setOf("Books", "Documents"), names(""))
        assertEquals(setOf("secret.txt"), outside.list()!!.toSet())
    }

    @Test
    fun uploadIntoAFolderOutsideStorageIsRefused() {
        assertEquals(400, upload("/upload?path=../outside", "evil.txt" to "x".toByteArray()).status)
        assertEquals(setOf("secret.txt"), outside.list()!!.toSet())
    }

    @Test
    fun anUploadWithNoFileChosenChangesNothing() {
        assertRedirectsTo("/files?path=Books", upload("/upload?path=Books", "" to ByteArray(0)))
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun uploadNeedsTheMultipartForm() {
        assertEquals(415, post("/upload?path=Books", "files" to "x").status)
    }

    // Every write

    @Test
    fun everyWriteNeedsAPostFromThisSite() {
        listOf(
            post("/new-folder?path=Books", "name" to "Papers", origin = "http://evil.example"),
            post("/rename?path=Books", "item" to "Dune.epub", "name" to "X.epub", origin = "http://evil.example"),
            post("/move?path=Books", "item" to "Dune.epub", "to" to "Documents", origin = "http://evil.example"),
            post("/delete?path=Books", "item" to "Dune.epub", "files" to "1", origin = "http://evil.example"),
            upload("/upload?path=Books", "Emma.epub" to "x".toByteArray(), origin = "http://evil.example"),
        ).forEach { assertEquals(it.bodyText(), 403, it.status) }
        assertEquals(405, get("/upload?path=Books").status)
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
        assertEquals(setOf("Papers"), names("Documents"))
    }

    @Test
    fun noWriteReachesOutsideStorage() {
        assertEquals(400, post("/new-folder?path=../outside", "name" to "x").status)
        assertEquals(400, post("/rename?path=Books", "item" to "../../outside/secret.txt", "name" to "x").status)
        assertEquals(400, post("/move?path=Books", "item" to "Dune.epub", "to" to "../outside").status)
        assertEquals(400, post("/move?path=../outside", "item" to "secret.txt", "to" to "Books").status)
        assertEquals(400, post("/delete?path=Books", "item" to "../../outside/secret.txt", "files" to "1").status)
        assertEquals(400, get("/delete?path=Books&item=..").status)
        assertEquals(setOf("secret.txt"), outside.list()!!.toSet())
        assertEquals("spice", File(root, "Books/Dune.epub").readText())

        java.nio.file.Files.createSymbolicLink(File(root, "Books/Leak").toPath(), outside.toPath())
        val response = post("/move?path=Books", "item" to "Dune.epub", "to" to "Books/Leak")
        assertEquals(409, response.status)
        assertTrue(File(root, "Books/Dune.epub").exists())
        assertRedirectsTo("/files?path=Books", post("/delete?path=Books/Leak", "item" to "secret.txt", "files" to "1"))
        assertEquals("TOP-SECRET", File(outside, "secret.txt").readText())
    }

    // Signed out

    @Test
    fun aDialogOpenedSignedOutShowsThePinAndReturnsToIt() {
        val pin = get("/move?path=Documents&from=Books&item=Dune.epub", cookie = null).bodyText()
        assertTrue(pin, pin.contains("""name="next" value="/move?path=Documents&amp;from=Books&amp;item=Dune.epub""""))
        val signIn = router.handle(
            rawRequest(
                "POST",
                "/signin",
                HOST,
                listOf("Content-Type" to FORM, "Origin" to ORIGIN),
                "pin=482913&next=" + UrlCoding.encode("/move?path=Documents&from=Books&item=Dune.epub", keepSlash = false),
            ),
        )
        assertRedirectsTo("/move?path=Documents&from=Books&item=Dune.epub", signIn)
    }

    @Test
    fun aChangeSentSignedOutChangesNothingAndSaysSo() {
        val response = post("/delete?path=Books", "item" to "Dune.epub", "files" to "1", cookie = null)
        assertRedirectsTo("/files?path=Books", response)
        val notice = response.headerValues("Set-Cookie").first { it.startsWith(LanRouter.NOTICE_COOKIE) }.substringBefore(';')
        val page = get("/files?path=Books", cookie = notice).bodyText()
        assertTrue(page, page.contains("You were signed out, so nothing changed. Enter the PIN shown on the phone."))
        assertTrue(File(root, "Books/Dune.epub").exists())
    }

    // Folder download

    @Test
    fun downloadingAFolderStreamsAZipOfIt() {
        val response = get("/download?path=Books/Calibre")
        assertEquals(200, response.status)
        assertEquals("application/zip", response.header("Content-Type"))
        assertEquals("attachment; filename=\"Calibre.zip\"; filename*=UTF-8''Calibre.zip", response.header("Content-Disposition"))
        assertTrue(response.body is HttpResponse.Body.Stream)
        val entries = unzip(dechunk(written(response)))
        assertEquals(
            mapOf("Calibre/" to "", "Calibre/Emma.epub" to "emma", "Calibre/Old/" to "", "Calibre/Old/Persuasion.epub" to "persuasion"),
            entries,
        )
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

    @Test
    fun deleteSaysSoWhenAndroidKeepsAFolder() {
        File(root, "Books/Empty").mkdirs()
        val books = File(root, "Books")
        assertTrue(books.setWritable(false))
        try {
            // Like Android/ on a phone: the folder's own entry can't be removed, whatever is inside it.
            assumeFalse("Needs a user that folder permissions apply to", Files.isWritable(books.toPath()))
            val emptied = follow(post("/delete?path=Books", "item" to "Calibre", "files" to "2")).bodyText()
            assertTrue(emptied, emptied.contains("Deleted 2 files in Calibre, but Android didn&#39;t allow deleting the folder."))
            val both = follow(post("/delete?path=Books", "item" to "Calibre", "item" to "Empty", "files" to "0", "files" to "0")).bodyText()
            assertTrue(both, both.contains("Android didn&#39;t allow deleting Calibre and Empty."))
            assertEquals(setOf("Calibre", "Dune.epub", "Empty"), names("Books"))
        } finally {
            books.setWritable(true)
        }
    }

    @Test
    fun countingABigFolderForTheDeleteDialogKeepsTheConnectionAlive() {
        val big = File(root, "Books/Big").apply { mkdirs() }
        repeat(600) { File(big, "f$it.txt").writeText("x") }
        var steps = 0
        val response = router.handle(rawRequest("GET", "/delete?path=Books&item=Big", HOST, listOf("Cookie" to session))) { steps++ }
        assertEquals(200, response.status)
        assertTrue("keepAlive ran $steps times", steps >= 2)
    }

    @Test
    fun anUploadKeepsTheConnectionAliveWhileTheFileIsSyncedToStorage() {
        var steps = 0
        assertRedirectsTo("/files?path=Books", upload("/upload?path=Books", "Notes.txt" to "n".toByteArray()) { steps++ })
        assertTrue("keepAlive ran $steps times", steps >= 1)
    }

}
