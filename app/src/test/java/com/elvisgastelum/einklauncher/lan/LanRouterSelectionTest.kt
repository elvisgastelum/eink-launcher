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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Several items selected on the files page (screens 27a, 27b and 27c): the checkboxes and selection bar,
 * and Download .zip, Move and Delete for the whole selection, as a browser uses them.
 */
class LanRouterSelectionTest {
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
        session = router.handle(
            rawRequest("POST", "/signin", HOST, listOf("Content-Type" to FORM, "Origin" to ORIGIN), "pin=482913&next=%2F"),
        ).headerValues("Set-Cookie").first { it.startsWith(LanRouter.SESSION_COOKIE) }.substringBefore(';')
    }

    // The files page

    @Test
    fun everyRowHasACheckboxForTheSelectionAndTheHeaderHasOneForAll() {
        File(root, "Books/back\\slash.txt").writeText("odd")
        val html = get("/files?path=Books").bodyText()
        assertTrue(html, html.contains("""<form id="selection" method="post" action="/selection?path=Books"></form>"""))
        assertTrue(
            html,
            html.contains(
                """<td class="c"><input class="cb" type="checkbox" form="selection" name="item" value="Dune.epub" aria-label="Select Dune.epub"></td>""",
            ),
        )
        assertTrue(html, html.contains("""name="item" value="Calibre" aria-label="Select Calibre">"""))
        assertFalse("a name the path check refuses can't be selected", html.contains("""value="back\slash.txt""""))
        assertTrue(html, html.contains("""<input class="cb" type="checkbox" id="select-all" aria-label="Select everything in Books" hidden>"""))
        assertTrue("the script fills in the number", html.contains("""<span id="sel-count" aria-live="polite">Selected</span>"""))
        assertTrue(html, html.contains("""form="selection" name="do" value="zip">Download .zip</button>"""))
        assertTrue(html, html.contains("""form="selection" name="do" value="move">Move</button>"""))
        assertTrue(html, html.contains("""form="selection" name="do" value="delete">Delete</button>"""))
        assertTrue(html, html.contains("""<a class="btn" id="sel-clear" href="/files?path=Books">Clear</a>"""))
        assertTrue("nothing is selected yet", html.contains("""<main class="files-page" id="files">"""))
    }

    @Test
    fun anEmptyFolderHasNoSelection() {
        val html = get("/files?path=Documents/Papers").bodyText()
        assertFalse(html, html.contains("""id="selection""""))
        assertFalse(html, html.contains("""id="selbar""""))
    }

    @Test
    fun theSelectionRouteTakesOnlyPost() {
        assertEquals(405, get("/selection?path=Books").status)
    }

    // Download .zip

    @Test
    fun downloadZipStreamsOneArchiveOfTheSelection() {
        var steps = 0
        val response = post("/selection?path=Books", "item" to "Dune.epub", "item" to "Calibre", "do" to "zip", keepAlive = { steps++ })
        assertEquals(200, response.status)
        assertEquals("application/zip", response.header("Content-Type"))
        assertEquals(
            "attachment; filename=\"Books (2 items).zip\"; filename*=UTF-8''Books%20%282%20items%29.zip",
            response.header("Content-Disposition"),
        )
        assertTrue(response.body is HttpResponse.Body.Stream)
        assertEquals(
            mapOf(
                "Calibre/" to "",
                "Calibre/Emma.epub" to "emma",
                "Calibre/Old/" to "",
                "Calibre/Old/Persuasion.epub" to "persuasion",
                "Dune.epub" to "spice",
            ),
            unzip(dechunk(written(response))),
        )
        assertTrue("keepAlive ran $steps times", steps > 0)
        assertTrue("the zip changed nothing", File(root, "Books/Dune.epub").exists())
    }

    @Test
    fun aZipOfTheRootIsNamedAfterStorage() {
        val response = post("/selection", "item" to "Documents", "do" to "zip")
        assertEquals(
            "attachment; filename=\"Storage (1 item).zip\"; filename*=UTF-8''Storage%20%281%20item%29.zip",
            response.header("Content-Disposition"),
        )
        assertEquals(mapOf("Documents/" to "", "Documents/Papers/" to ""), unzip(dechunk(written(response))))
    }

    @Test
    fun aZipLeavesOutItemsThatAreGoneAndSaysWhichOnTheNextPage() {
        val response = post("/selection?path=Books", "item" to "Dune.epub", "item" to "Gone.txt", "do" to "zip")
        assertEquals(200, response.status)
        assertEquals(mapOf("Dune.epub" to "spice"), unzip(dechunk(written(response))))
        val notice = response.headerValues("Set-Cookie").first { it.startsWith(LanRouter.NOTICE_COOKIE) }.substringBefore(';')
        val page = get("/files?path=Books", cookie = "$session; $notice").bodyText()
        assertTrue(page, page.contains("Downloaded 1 of 2 items as a .zip."))
        assertTrue(page, page.contains("<li>Gone.txt: no longer in Books.</li>"))
    }

    @Test
    fun aSelectedLinkIsNotZippedAndTheNextPageSaysSo() {
        Files.createSymbolicLink(File(root, "Books/alias.epub").toPath(), File(root, "Books/Dune.epub").toPath())
        val response = post("/selection?path=Books", "item" to "Dune.epub", "item" to "alias.epub", "do" to "zip")
        assertEquals(
            "attachment; filename=\"Books (1 item).zip\"; filename*=UTF-8''Books%20%281%20item%29.zip",
            response.header("Content-Disposition"),
        )
        assertEquals(mapOf("Dune.epub" to "spice"), unzip(dechunk(written(response))))
        val notice = response.headerValues("Set-Cookie").first { it.startsWith(LanRouter.NOTICE_COOKIE) }.substringBefore(';')
        val page = get("/files?path=Books", cookie = "$session; $notice").bodyText()
        assertTrue(page, page.contains("Downloaded 1 of 2 items as a .zip."))
        assertTrue(page, page.contains("<li>alias.epub: only files and folders can be downloaded.</li>"))

        val links = follow(post("/selection?path=Books", "item" to "alias.epub", "do" to "zip")).bodyText()
        assertTrue(links, links.contains("Nothing was downloaded."))
        assertTrue(links, links.contains("<li>alias.epub: only files and folders can be downloaded.</li>"))
    }

    @Test
    fun aZipOfItemsThatAreAllGoneSendsNothingAndSaysSo() {
        val response = post("/selection?path=Books", "item" to "Gone.txt", "do" to "zip")
        val page = follow(response).bodyText()
        assertTrue(page, page.contains("Nothing was downloaded. The selected items are no longer in Books."))
    }

    @Test
    fun aNameSentTwiceIsZippedOnce() {
        val response = post("/selection?path=Books", "item" to "Dune.epub", "item" to "Dune.epub", "do" to "zip")
        assertEquals(mapOf("Dune.epub" to "spice"), unzip(dechunk(written(response))))
    }

    // Move

    @Test
    fun moveOpensTheMoveDialogForTheWholeSelectionAndMovesEveryItem() {
        File(root, "Books/Notes.pdf").writeText("notes")
        val open = post("/selection?path=Books", "item" to "Dune.epub", "item" to "Notes.pdf", "do" to "move")
        val location = open.header("Location")!!
        assertEquals(303, open.status)
        assertTrue(location, location.startsWith("/move?path=Books&from=Books&sel="))
        val sel = location.substringAfter("sel=")

        val here = get(location)
        assertEquals(200, here.status)
        val books = here.bodyText()
        assertTrue(books, books.contains(""">Move 2 items</h2>"""))
        assertTrue(books, books.contains("These items are already in Books."))
        assertTrue(books, books.contains("""<a href="/move?path=Books/Calibre&amp;from=Books&amp;sel=$sel">"""))

        val documents = get("/move?path=Documents&from=Books&sel=$sel").bodyText()
        assertTrue(documents, documents.contains("""<a href="/move?path=Documents/Papers&amp;from=Books&amp;sel=$sel">"""))
        assertTrue(documents, documents.contains("""<input type="hidden" name="item" value="Dune.epub"><input type="hidden" name="item" value="Notes.pdf">"""))
        assertTrue(documents, documents.contains("""<input type="hidden" name="to" value="Documents">"""))
        assertFalse(documents, documents.contains("are already in"))
        // The page behind keeps the selection, and Cancel goes back to it.
        assertTrue(documents, documents.contains("""value="Dune.epub" aria-label="Select Dune.epub" checked>"""))
        assertTrue(documents, documents.contains("""<span id="sel-count" aria-live="polite">2 selected</span>"""))
        assertTrue(documents, documents.contains("""<a class="btn plain" href="/files?path=Books&amp;sel=$sel" data-cancel>Cancel</a>"""))
        assertTrue("the dialog moved nothing", File(root, "Books/Dune.epub").exists())

        val moved = post("/move?path=Books", "item" to "Dune.epub", "item" to "Notes.pdf", "to" to "Documents")
        assertRedirectsTo("/files?path=Books", moved)
        assertEquals(setOf("Calibre"), names("Books"))
        assertEquals(setOf("Dune.epub", "Notes.pdf", "Papers"), names("Documents"))
    }

    @Test
    fun cancelGoesBackToTheFolderWithTheSameItemsTicked() {
        File(root, "Books/Notes.pdf").writeText("notes")
        val sel = selectionOf(post("/selection?path=Books", "item" to "Dune.epub", "item" to "Notes.pdf", "do" to "delete"))
        val html = get("/files?path=Books&sel=$sel").bodyText()
        // The ticked boxes bring up the bar; nothing else keeps it up once they are unticked.
        assertTrue(html, html.contains("""<main class="files-page" id="files">"""))
        assertTrue(html, html.contains("""value="Dune.epub" aria-label="Select Dune.epub" checked>"""))
        assertTrue(html, html.contains("""value="Notes.pdf" aria-label="Select Notes.pdf" checked>"""))
        assertTrue(html, html.contains("""value="Calibre" aria-label="Select Calibre">"""))
        assertTrue(html, html.contains("""<span id="sel-count" aria-live="polite">2 selected</span>"""))
        // Another folder's page never shows this selection.
        assertFalse(get("/files?path=Documents&sel=$sel").bodyText().contains(" checked>"))
    }

    @Test
    fun aSelectedFolderCantBeEnteredOrMovedIntoItself() {
        val sel = selectionOf(post("/selection?path=Books", "item" to "Calibre", "item" to "Dune.epub", "do" to "move"))
        val books = get("/move?path=Books&from=Books&sel=$sel").bodyText()
        assertTrue(books, books.contains("""<li><span class="off"><span class="ico" aria-hidden="true">📁</span>Calibre</span></li>"""))
        val inside = get("/move?path=Books/Calibre/Old&from=Books&sel=$sel").bodyText()
        assertTrue(inside, inside.contains("A folder can&#39;t be moved into itself."))
        assertTrue(inside, inside.contains("""disabled aria-describedby="move-hint">Move here</button>"""))
    }

    @Test
    fun aBulkMoveKeepsTheConnectionAliveAfterEachItem() {
        File(root, "Books/Notes.pdf").writeText("notes")
        var steps = 0
        val response = post("/move?path=Books", "item" to "Dune.epub", "item" to "Notes.pdf", "item" to "Calibre", "to" to "Documents", keepAlive = { steps++ })
        assertRedirectsTo("/files?path=Books", response)
        assertTrue("keepAlive ran $steps times", steps >= 3)
    }

    @Test
    fun theMoveDialogKeepsTheConnectionAliveWhileItListsABigFolder() {
        val big = File(root, "Documents/Big").apply { mkdirs() }
        repeat(600) { File(big, "d$it").mkdirs() }
        val sel = selectionOf(post("/selection?path=Books", "item" to "Dune.epub", "item" to "Calibre", "do" to "move"))
        var steps = 0
        val response = router.handle(rawRequest("GET", "/move?path=Documents/Big&from=Books&sel=$sel", HOST, listOf("Cookie" to session))) { steps++ }
        assertEquals(200, response.status)
        assertTrue("keepAlive ran $steps times", steps >= 2)
    }

    @Test
    fun aMoveThatPartlyFailsSaysWhichItemsStayedAndMovesTheRest() {
        File(root, "Books/Notes.pdf").writeText("notes")
        File(root, "Documents/Notes.pdf").writeText("taken")
        val page = follow(post("/move?path=Books", "item" to "Dune.epub", "item" to "Notes.pdf", "to" to "Documents")).bodyText()
        assertTrue(page, page.contains("Moved 1 of 2 items to Documents."))
        assertTrue(page, page.contains("<li>Notes.pdf: Documents already has a file with this name.</li>"))
        assertEquals(setOf("Calibre", "Notes.pdf"), names("Books"))
        assertEquals("taken", File(root, "Documents/Notes.pdf").readText())
    }

    @Test
    fun aSelectionThatIsNoLongerThereSendsBackToTheFolder() {
        val unknown = get("/move?path=Books&from=Books&sel=AAAAAAAAAAAAAAAAAAAAAA")
        assertRedirectsTo("/files?path=Books", unknown)
        assertTrue(follow(unknown).bodyText().contains("The selection is no longer there. Select the items again."))
        // A selection is tied to its folder: it never names items in another one.
        val sel = selectionOf(post("/selection?path=Books", "item" to "Dune.epub", "do" to "delete"))
        assertRedirectsTo("/files?path=Documents", get("/delete?path=Documents&sel=$sel"))
        assertRedirectsTo("/files?path=Documents", get("/move?path=Documents&from=Documents&sel=$sel"))
    }

    @Test
    fun aDialogForASelectionWhoseItemsAreAllGoneSaysSo() {
        File(root, "Books/Notes.pdf").writeText("notes")
        val sel = selectionOf(post("/selection?path=Books", "item" to "Dune.epub", "item" to "Notes.pdf", "do" to "delete"))
        File(root, "Books/Dune.epub").delete()
        val one = get("/delete?path=Books&sel=$sel").bodyText()
        assertTrue("the dialog shows what is still there", one.contains("""<h2 id="dialog-title">Delete Notes.pdf?</h2>"""))
        File(root, "Books/Notes.pdf").delete()
        val none = follow(get("/delete?path=Books&sel=$sel")).bodyText()
        assertTrue(none, none.contains("The selected items are no longer in Books. They may have been renamed, moved or deleted."))
    }

    // Delete

    @Test
    fun deleteAsksOnceForTheWholeSelectionAndNamesWhatGoes() {
        File(root, "Books/Notes on reading.pdf").writeText("notes")
        File(root, "Books/The Hobbit.epub").writeText("hobbit")
        val open = post(
            "/selection?path=Books",
            "item" to "Dune.epub",
            "item" to "Notes on reading.pdf",
            "item" to "The Hobbit.epub",
            "do" to "delete",
        )
        val location = open.header("Location")!!
        assertTrue(location, location.startsWith("/delete?path=Books&sel="))
        val dialog = get(location)
        assertEquals(200, dialog.status)
        val html = dialog.bodyText()
        assertTrue(html, html.contains("""<h2 id="dialog-title">Delete 3 items?</h2>"""))
        assertTrue(
            html,
            html.contains("Dune.epub, Notes on reading.pdf and The Hobbit.epub will be deleted from the phone. This cannot be undone."),
        )
        // One count per item, in the same order, so the delete can tell which item changed.
        assertTrue(html, html.contains("""<input type="hidden" name="item" value="Dune.epub"><input type="hidden" name="files" value="1">"""))
        assertEquals(3, Regex("""<input type="hidden" name="files" value="1">""").findAll(html).count())
        assertTrue(html, html.contains("""<input type="hidden" name="sel" value="${location.substringAfter("sel=")}">"""))
        assertTrue(html, html.contains("""<span id="sel-count" aria-live="polite">3 selected</span>"""))
        assertTrue("the dialog deleted nothing", File(root, "Books/Dune.epub").exists())

        val done = post(
            "/delete?path=Books",
            "item" to "Dune.epub",
            "item" to "Notes on reading.pdf",
            "item" to "The Hobbit.epub",
            "files" to "1",
            "files" to "1",
            "files" to "1",
        )
        assertRedirectsTo("/files?path=Books", done)
        assertEquals(setOf("Calibre"), names("Books"))
    }

    @Test
    fun aDeleteOfFoldersSaysHowManyFilesAreInside() {
        File(root, "Books/Comics").mkdirs()
        File(root, "Books/Comics/Tintin.cbz").writeText("t")
        val one = get(selectionLocation("Calibre", "Dune.epub")).bodyText()
        assertTrue(one, one.contains("Calibre and Dune.epub will be deleted from the phone, with the 2 files inside Calibre. This cannot be undone."))
        assertTrue(one, one.contains("""<input type="hidden" name="item" value="Calibre"><input type="hidden" name="files" value="2">"""))
        assertTrue(one, one.contains("""<input type="hidden" name="item" value="Dune.epub"><input type="hidden" name="files" value="1">"""))
        val two = get(selectionLocation("Calibre", "Comics")).bodyText()
        assertTrue(two, two.contains("Calibre and Comics will be deleted from the phone, with the 3 files inside the 2 folders."))
        val single = get(selectionLocation("Comics", "Dune.epub")).bodyText()
        assertTrue(single, single.contains("Comics and Dune.epub will be deleted from the phone, with the file inside Comics."))
    }

    @Test
    fun aLongSelectionNamesTheFirstFewAndCountsTheRest() {
        val many = (1..7).map { "f$it.txt" }
        many.forEach { File(root, "Books/$it").writeText("x") }
        val html = get(selectionLocation(*many.toTypedArray())).bodyText()
        assertTrue(html, html.contains("""<h2 id="dialog-title">Delete 7 items?</h2>"""))
        assertTrue(html, html.contains("f1.txt, f2.txt, f3.txt, f4.txt and 3 more items will be deleted from the phone."))
        assertEquals(7, Regex("""<input type="hidden" name="item" """).findAll(html).count())
    }

    @Test
    fun aDeleteThatPartlyFailsSaysWhichItemsAndLeavesTheRestDone() {
        val old = File(root, "Books/Calibre/Old")
        assertTrue(old.setWritable(false))
        try {
            assumeFalse("Needs a user that folder permissions apply to", Files.isWritable(old.toPath()))
            val page = follow(post("/delete?path=Books", "item" to "Calibre", "item" to "Dune.epub", "files" to "2", "files" to "1")).bodyText()
            assertTrue(page, page.contains("Deleted 2 of 3 files. Android didn&#39;t allow the other 1."))
            assertTrue(page, page.contains("<li>Calibre: Android didn&#39;t allow deleting 1 file inside it.</li>"))
            assertFalse("the item that could go went", File(root, "Books/Dune.epub").exists())
            assertTrue(File(root, "Books/Calibre/Old/Persuasion.epub").exists())
        } finally {
            old.setWritable(true)
        }
    }

    @Test
    fun aDeleteAskedAgainBecauseFilesWereAddedKeepsTheSelection() {
        val sel = selectionOf(post("/selection?path=Books", "item" to "Calibre", "item" to "Dune.epub", "do" to "delete"))
        File(root, "Books/Calibre/New.epub").writeText("new")
        val again = post("/delete?path=Books", "item" to "Calibre", "item" to "Dune.epub", "files" to "2", "files" to "1", "sel" to sel)
        assertEquals(409, again.status)
        val html = again.bodyText()
        assertTrue(html, html.contains("Calibre now has 3 files."))
        assertTrue(html, html.contains("""<input type="hidden" name="item" value="Calibre"><input type="hidden" name="files" value="3">"""))
        assertTrue(html, html.contains("""<a class="btn plain" href="/files?path=Books&amp;sel=$sel" data-cancel autofocus>Cancel</a>"""))
        assertTrue(html, html.contains("""value="Dune.epub" aria-label="Select Dune.epub" checked>"""))
        assertTrue(html, html.contains("""<input type="hidden" name="sel" value="$sel">"""))
        assertTrue("nothing was deleted", File(root, "Books/Dune.epub").exists())
        // An id that is not a selection of this folder is ignored, never shown.
        val other = post("/delete?path=Books", "item" to "Calibre", "files" to "1", "sel" to "<script>").bodyText()
        assertTrue(other, other.contains("""href="/files?path=Books" data-cancel autofocus>Cancel</a>"""))
        assertFalse(other, other.contains("<script>\""))
    }

    @Test
    fun aDeleteAsksAgainWhenOneItemShrankAndAnotherGrew() {
        File(root, "Books/Comics").mkdirs()
        File(root, "Books/Comics/Tintin.cbz").writeText("t")
        File(root, "Books/Comics/Asterix.cbz").writeText("a")
        val dialog = get(selectionLocation("Calibre", "Comics")).bodyText()
        assertTrue(dialog, dialog.contains("with the 4 files inside the 2 folders."))
        assertTrue(dialog, dialog.contains("""<input type="hidden" name="item" value="Calibre"><input type="hidden" name="files" value="2">"""))
        assertTrue(dialog, dialog.contains("""<input type="hidden" name="item" value="Comics"><input type="hidden" name="files" value="2">"""))
        // Elsewhere, Comics loses a file and Calibre gains one: still 4 in all, but Calibre now holds one nobody saw.
        assertTrue(File(root, "Books/Comics/Asterix.cbz").delete())
        File(root, "Books/Calibre/New.epub").writeText("new")
        val again = post("/delete?path=Books", "item" to "Calibre", "item" to "Comics", "files" to "2", "files" to "2")
        assertEquals(409, again.status)
        val html = again.bodyText()
        assertTrue(html, html.contains("Calibre now has 3 files."))
        assertTrue(html, html.contains("""<input type="hidden" name="item" value="Calibre"><input type="hidden" name="files" value="3">"""))
        assertTrue(html, html.contains("""<input type="hidden" name="item" value="Comics"><input type="hidden" name="files" value="1">"""))
        assertTrue("nothing was deleted", File(root, "Books/Calibre/New.epub").exists())
        assertTrue("nothing was deleted", File(root, "Books/Comics/Tintin.cbz").exists())

        assertRedirectsTo("/files?path=Books", post("/delete?path=Books", "item" to "Calibre", "item" to "Comics", "files" to "3", "files" to "1"))
        assertEquals(setOf("Dune.epub"), names("Books"))
    }

    @Test
    fun aDeleteWhoseCountsDontMatchItsItemsAsksAgain() {
        // Such as a dialog opened before an update, which sent one count for the whole selection.
        for (files in listOf(listOf("3"), listOf("2", "1", "1"), listOf("2", "lots"), emptyList())) {
            val fields = listOf("item" to "Calibre", "item" to "Dune.epub") + files.map { "files" to it }
            val again = post("/delete?path=Books", *fields.toTypedArray())
            assertEquals(files.toString(), 409, again.status)
            assertTrue(again.bodyText(), again.bodyText().contains("""<input type="hidden" name="item" value="Calibre"><input type="hidden" name="files" value="2">"""))
        }
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun aNameSentTwiceIsDeletedOnce() {
        assertRedirectsTo("/files?path=Books", post("/delete?path=Books", "item" to "Dune.epub", "item" to "Dune.epub", "files" to "1", "files" to "1"))
        assertEquals(setOf("Calibre"), names("Books"))
    }

    // Limits and refusals

    @Test
    fun aSelectionWithNothingTickedSaysSo() {
        val page = follow(post("/selection?path=Books", "do" to "delete")).bodyText()
        assertTrue(page, page.contains("Nothing was selected."))
    }

    @Test
    fun anUnknownSelectionActionIsRefused() {
        assertEquals(400, post("/selection?path=Books", "item" to "Dune.epub", "do" to "rename").status)
        assertEquals(400, post("/selection?path=Books", "item" to "Dune.epub").status)
    }

    @Test
    fun moreThanAThousandItemsAreRefusedAndNothingChanges() {
        val items = (listOf("Dune.epub") + (1..1000).map { "f$it.txt" }).map { "item" to it }
        val opened = follow(post("/selection?path=Books", *(items + ("do" to "delete")).toTypedArray())).bodyText()
        assertTrue(opened, opened.contains("Too many items selected. Select up to 1,000 at a time. Nothing changed."))
        val deleted = follow(post("/delete?path=Books", *(items + ("files" to "1001")).toTypedArray())).bodyText()
        assertTrue(deleted, deleted.contains("Too many items selected. Select up to 1,000 at a time. Nothing changed."))
        val moved = follow(post("/move?path=Books", *(items + ("to" to "Documents")).toTypedArray())).bodyText()
        assertTrue(moved, moved.contains("Too many items selected. Select up to 1,000 at a time. Nothing changed."))
        assertTrue(File(root, "Books/Dune.epub").exists())
    }

    @Test
    fun aSelectionToDeleteLeavesRoomForTheCountsItsConfirmSends() {
        // Names that fill the form near its limit. The Delete confirm sends them again with one count each.
        val all = (1..640).map { "${"n".repeat(196)}${"%03d".format(it)}.txt" }
        all.forEach { File(root, "Books/$it").writeText("x") }
        fun open(count: Int) = post("/selection?path=Books", *(all.take(count).map { "item" to it } + ("do" to "delete")).toTypedArray())
        val opens = { count: Int -> open(count).header("Location")!!.startsWith("/delete?") }
        assertTrue(opens(1))
        assertFalse("640 names are over the limit", opens(640))
        // The most names that still open the dialog.
        var low = 1
        var high = 640
        while (high - low > 1) {
            val middle = (low + high) / 2
            if (opens(middle)) low = middle else high = middle
        }
        val refused = follow(open(low + 1)).bodyText()
        assertTrue(refused, refused.contains("The selected names are too long to send at once. Select fewer items. Nothing changed."))

        // That dialog's confirm, as a browser sends it from the hidden fields, still fits and deletes.
        val dialog = get(open(low).header("Location")!!).bodyText()
        val fields = Regex("""<input type="hidden" name="(item|files|sel)" value="([^"]*)">""").findAll(dialog)
            .map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertEquals(low, fields.count { it.first == "files" })
        assertRedirectsTo("/files?path=Books", post("/delete?path=Books", *fields.toTypedArray()))
        assertEquals(all.drop(low).toSet() + setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun aSelectionFormOverTheSizeLimitIsRefusedAndNothingChanges() {
        // 400 names of 40 Chinese characters: well under 1,000 items, but each name is about 360 bytes once encoded.
        val long = (1..400).map { "item" to "${"書".repeat(40)} $it.epub" }
        val huge = listOf("item" to "x".repeat(130 * 1024))
        for (names in listOf(long, huge)) {
            for (route in listOf("/selection?path=Books", "/delete?path=Books", "/move?path=Books")) {
                val fields = listOf("item" to "Dune.epub") + names + listOf("files" to "1", "to" to "Documents", "do" to "delete")
                val response = post(route, *fields.toTypedArray())
                assertRedirectsTo("/files?path=Books", response)
                val page = follow(response).bodyText()
                assertTrue(page, page.contains("The selected names are too long to send at once. Select fewer items. Nothing changed."))
                assertFalse(page, page.contains("Too many items selected."))
            }
        }
        assertTrue(File(root, "Books/Dune.epub").exists())
    }

    @Test
    fun aNameThatIsNotOneNameInTheFolderChangesNothing() {
        File(root, "Books/a").mkdirs()
        File(root, "Books/a/b").writeText("deep")
        for (bad in listOf("..", ".", "", "a/b", "../Documents", "a\\b", "Dune.epub\u0000", "\u0000")) {
            for (action in listOf("zip", "move", "delete")) {
                val response = post("/selection?path=Books", "item" to "Dune.epub", "item" to bad, "do" to action)
                assertEquals("$action with '$bad'", 400, response.status)
                assertFalse(response.body is HttpResponse.Body.Stream)
            }
            assertEquals(400, post("/delete?path=Books", "item" to "Dune.epub", "item" to bad, "files" to "9").status)
            assertEquals(400, post("/move?path=Books", "item" to "Dune.epub", "item" to bad, "to" to "Documents").status)
        }
        assertEquals(setOf("Calibre", "Dune.epub", "a"), names("Books"))
        assertEquals("deep", File(root, "Books/a/b").readText())
        assertEquals(setOf("Books", "Documents"), names(""))
        assertEquals("TOP-SECRET", File(outside, "secret.txt").readText())
    }

    @Test
    fun aCrossSitePostOfASelectionChangesAndSendsNothing() {
        val evil = "http://evil.example"
        for (action in listOf("zip", "move", "delete")) {
            val response = post("/selection?path=Books", "item" to "Dune.epub", "item" to "Calibre", "do" to action, origin = evil)
            assertEquals(403, response.status)
            assertFalse(response.body is HttpResponse.Body.Stream)
            assertNull(response.header("Location"))
        }
        assertEquals(403, post("/delete?path=Books", "item" to "Dune.epub", "item" to "Calibre", "files" to "3", origin = evil).status)
        assertEquals(403, post("/move?path=Books", "item" to "Dune.epub", "item" to "Calibre", "to" to "Documents", origin = evil).status)
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun aSelectionSentSignedOutChangesAndSendsNothing() {
        for (action in listOf("zip", "move", "delete")) {
            val response = post("/selection?path=Books", "item" to "Dune.epub", "item" to "Calibre", "do" to action, cookie = null)
            assertRedirectsTo("/files?path=Books", response)
            val notice = response.headerValues("Set-Cookie").first { it.startsWith(LanRouter.NOTICE_COOKIE) }.substringBefore(';')
            val page = get("/files?path=Books", cookie = notice).bodyText()
            assertTrue(page, page.contains("You were signed out, so nothing changed. Enter the PIN shown on the phone."))
        }
        assertRedirectsTo("/files?path=Books", post("/delete?path=Books", "item" to "Dune.epub", "item" to "Calibre", "files" to "3", cookie = null))
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun aSelectionDialogOpenedSignedOutShowsThePinAndReturnsToIt() {
        val sel = selectionOf(post("/selection?path=Books", "item" to "Dune.epub", "do" to "delete"))
        val pin = get("/delete?path=Books&sel=$sel", cookie = null).bodyText()
        assertTrue(pin, pin.contains("""name="next" value="/delete?path=Books&amp;sel=$sel""""))
        assertTrue(File(root, "Books/Dune.epub").exists())
    }

    // Helpers

    private fun get(target: String, cookie: String? = session): HttpResponse =
        router.handle(rawRequest("GET", target, HOST, listOfNotNull(cookie?.let { "Cookie" to it })))

    private fun post(
        target: String,
        vararg fields: Pair<String, String>,
        cookie: String? = session,
        origin: String? = ORIGIN,
        keepAlive: () -> Unit = {},
    ): HttpResponse {
        val body = fields.joinToString("&") { (k, v) -> "$k=${UrlCoding.encode(v, keepSlash = false)}" }
        val headers = listOfNotNull("Content-Type" to FORM, origin?.let { "Origin" to it }, cookie?.let { "Cookie" to it })
        return router.handle(rawRequest("POST", target, HOST, headers, body), keepAlive)
    }

    /** The Delete dialog's address for a selection of [items] in Books. */
    private fun selectionLocation(vararg items: String): String =
        post("/selection?path=Books", *(items.map { "item" to it } + ("do" to "delete")).toTypedArray()).header("Location")!!

    private fun selectionOf(response: HttpResponse): String {
        assertEquals(response.bodyText(), 303, response.status)
        return response.header("Location")!!.substringAfter("sel=")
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
