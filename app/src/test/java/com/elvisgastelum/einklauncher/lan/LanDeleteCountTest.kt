package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.io.File
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * How the Delete dialog and its confirm count files once counting reaches the cap, with a cap of 3 instead
 * of [SharedStorage.MAX_COUNTED_FILES], so a test needs only a few files.
 */
class LanDeleteCountTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var root: File
    private lateinit var selections: LanSelections
    private lateinit var actions: LanFileActions

    @Before
    fun setUp() {
        root = temp.newFolder("storage")
        File(root, "Books").mkdirs()
        val random = SecureRandom()
        selections = LanSelections(random)
        val pages = LanPages("HiBreak storage", Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC))
        actions = LanFileActions(SharedStorage(root), pages, LanNotices(random), selections, maxCountedFiles = 3)
    }

    @Test
    fun aFolderCountedToTheCapShowsMoreThanAndItsDeleteGoesAheadHoweverMuchItHolds() {
        files("Books/Big", 5)
        val dialog = actions.deletePage(rawRequest("GET", "/delete?path=Books&item=Big")).bodyText()
        assertTrue(dialog, dialog.contains("Big and the more than 3 files inside it will be deleted from the phone."))
        assertTrue(dialog, dialog.contains("""<input type="hidden" name="item" value="Big"><input type="hidden" name="files" value="3+">"""))
        // The person confirmed "more than 3": asking again could never end, as the count never gets past the cap.
        files("Books/Big/More", 5)
        val done = delete("item" to "Big", "files" to "3+")
        assertEquals(done.bodyText(), 303, done.status)
        assertFalse(File(root, "Books/Big").exists())
    }

    @Test
    fun anItemShownWithAnExactCountButNowCountedToTheCapAsksAgain() {
        files("Books/A", 1)
        files("Books/B", 1)
        val sel = selections.put("Books", listOf("A", "B"))
        val dialog = actions.deletePage(rawRequest("GET", "/delete?path=Books&sel=$sel")).bodyText()
        assertTrue(dialog, dialog.contains("A and B will be deleted from the phone, with the 2 files inside the 2 folders."))
        assertTrue(dialog, dialog.contains("""<input type="hidden" name="item" value="A"><input type="hidden" name="files" value="1">"""))
        assertTrue(dialog, dialog.contains("""<input type="hidden" name="item" value="B"><input type="hidden" name="files" value="1">"""))

        // A grows past the cap, so neither A nor B, counted after it, has a known count any more.
        files("Books/A/More", 4)
        val again = delete("item" to "A", "item" to "B", "files" to "1", "files" to "1")
        assertEquals(409, again.status)
        val html = again.bodyText()
        assertTrue(html, html.contains("These items now hold more than 3 files."))
        assertTrue(html, html.contains("A and B will be deleted from the phone, with more than 3 files inside the 2 folders."))
        assertTrue(html, html.contains("""<input type="hidden" name="item" value="A"><input type="hidden" name="files" value="3+">"""))
        assertTrue(html, html.contains("""<input type="hidden" name="item" value="B"><input type="hidden" name="files" value="0+">"""))
        assertTrue("nothing was deleted", File(root, "Books/A/More").exists())
        assertTrue("nothing was deleted", File(root, "Books/B/1.txt").exists())

        val done = delete("item" to "A", "item" to "B", "files" to "3+", "files" to "0+")
        assertEquals(done.bodyText(), 303, done.status)
        assertEquals(emptySet<String>(), File(root, "Books").list().orEmpty().toSet())
    }

    @Test
    fun aFileUsesNoneOfTheCap() {
        files("Books/Calibre", 3)
        File(root, "Books/Dune.epub").writeText("spice")
        val sel = selections.put("Books", listOf("Dune.epub", "Calibre"))
        val dialog = actions.deletePage(rawRequest("GET", "/delete?path=Books&sel=$sel")).bodyText()
        assertTrue(dialog, dialog.contains("""<input type="hidden" name="item" value="Dune.epub"><input type="hidden" name="files" value="1">"""))
        assertTrue(dialog, dialog.contains("""<input type="hidden" name="item" value="Calibre"><input type="hidden" name="files" value="3+">"""))
    }

    /** Puts [count] files named 1.txt, 2.txt… in [path]. */
    private fun files(path: String, count: Int) {
        val folder = File(root, path).apply { mkdirs() }
        (1..count).forEach { File(folder, "$it.txt").writeText("x") }
    }

    private fun delete(vararg fields: Pair<String, String>): HttpResponse {
        val body = fields.joinToString("&") { (k, v) -> "$k=${UrlCoding.encode(v, keepSlash = false)}" }
        val headers = listOf("Content-Type" to "application/x-www-form-urlencoded")
        return actions.delete(rawRequest("POST", "/delete?path=Books", headers = headers, body = body)) {}
    }
}
