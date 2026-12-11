package com.elvisgastelum.einklauncher.lan

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.zip.ZipInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Every change to shared storage: new folder, rename, move, delete, upload and a folder's .zip. */
class SharedStorageWriteTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var root: File
    private lateinit var outside: File
    private lateinit var storage: SharedStorage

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
        storage = SharedStorage(root)
    }

    private fun item(path: String): StorageItem = storage.item(path) ?: throw AssertionError("No item at '$path'")

    private fun folder(path: String): File = storage.folder(path) ?: throw AssertionError("No folder at '$path'")

    private fun names(path: String): Set<String> = File(root, path).list().orEmpty().toSet()

    private fun exists(file: File) = Files.exists(file.toPath(), LinkOption.NOFOLLOW_LINKS)

    // Looking items up

    @Test
    fun anItemIsTheEntryItselfInItsRealFolder() {
        val dune = item("Books/Dune.epub")
        assertEquals(File(storage.root, "Books/Dune.epub"), dune.file)
        assertEquals("Dune.epub", dune.name)
        assertFalse(dune.isFolder)
        assertTrue(item("Books/Calibre").isFolder)
    }

    @Test
    fun theRootMissingInvalidAndOutsidePathsAreNoItems() {
        Files.createSymbolicLink(File(root, "Books/Leak").toPath(), outside.toPath())
        listOf("", "Books/Nope.epub", "../outside/secret.txt", "Books/../Books/Dune.epub", "Books/Leak", "Books/Leak/secret.txt")
            .forEach { assertNull("'$it'", storage.item(it)) }
    }

    @Test
    fun aLinkInsideIsTheLinkNotItsTarget() {
        Files.createSymbolicLink(File(root, "Books/Shortcut").toPath(), File(root, "Documents").toPath())
        val link = item("Books/Shortcut")
        assertEquals(File(storage.root, "Books/Shortcut"), link.file)
        assertFalse("A link is changed as a link, never as the folder it points to", link.isFolder)
    }

    @Test
    fun foldersAreOnlyExistingFoldersInside() {
        assertEquals(File(storage.root, "Books/Calibre"), storage.folder("Books/Calibre"))
        assertEquals(storage.root, storage.folder(""))
        assertNull(storage.folder("Books/Dune.epub"))
        assertNull(storage.folder("Books/Nope"))
        assertNull(storage.folder("../outside"))
    }

    // Names

    @Test
    fun namesArePlainSinglePartsOfAtMost255Bytes() {
        assertNull(SharedStorage.nameProblem("Papers"))
        assertNull(SharedStorage.nameProblem("Café ñ.epub"))
        assertNull(SharedStorage.nameProblem(".hidden"))
        assertNull(SharedStorage.nameProblem("x".repeat(255)))
        assertEquals(NameProblem.Empty, SharedStorage.nameProblem(""))
        listOf("a/b", "/a", "a\\b", "a\u0000b", "a\nb", "a\u007Fb").forEach {
            assertEquals("'$it'", NameProblem.BadCharacter, SharedStorage.nameProblem(it))
        }
        listOf(".", "..", ".lan-upload-1234.part").forEach {
            assertEquals("'$it'", NameProblem.NotAllowed, SharedStorage.nameProblem(it))
        }
        assertEquals(NameProblem.TooLong, SharedStorage.nameProblem("x".repeat(256)))
        // 128 two-byte letters are 256 bytes.
        assertEquals(NameProblem.TooLong, SharedStorage.nameProblem("é".repeat(128)))
    }

    // New folder

    @Test
    fun aNewFolderIsMadeInTheFolder() {
        assertEquals(WriteResult.Done, storage.createFolder(folder("Books"), "Papers"))
        assertTrue(File(root, "Books/Papers").isDirectory)
    }

    @Test
    fun aNewFolderNeverReplacesAFileOrFolder() {
        assertEquals(WriteResult.AlreadyExists, storage.createFolder(folder("Books"), "Dune.epub"))
        assertEquals(WriteResult.AlreadyExists, storage.createFolder(folder("Books"), "Calibre"))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
        assertTrue(File(root, "Books/Calibre/Emma.epub").exists())
    }

    @Test
    fun aNewFolderWithABadNameIsRefused() {
        assertEquals(WriteResult.BadName(NameProblem.BadCharacter), storage.createFolder(folder("Books"), "../x"))
        assertEquals(WriteResult.BadName(NameProblem.NotAllowed), storage.createFolder(folder("Books"), ".."))
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
        assertFalse(File(root, "x").exists())
    }

    @Test
    fun aNewFolderInAFolderThatIsGoneIsRefused() {
        val books = folder("Books")
        File(root, "Books").deleteRecursively()
        assertEquals(WriteResult.Missing, storage.createFolder(books, "Papers"))
        assertFalse(File(root, "Books").exists())
    }

    // Rename

    @Test
    fun renameChangesTheNameOfAFileOrFolder() {
        assertEquals(WriteResult.Done, storage.rename(item("Books/Dune.epub"), "Dune Messiah.epub"))
        assertEquals(WriteResult.Done, storage.rename(item("Books/Calibre"), "Library"))
        assertEquals(setOf("Dune Messiah.epub", "Library"), names("Books"))
        assertEquals("spice", File(root, "Books/Dune Messiah.epub").readText())
        assertEquals("emma", File(root, "Books/Library/Emma.epub").readText())
    }

    @Test
    fun renameToAnExistingNameChangesNothing() {
        File(root, "Books/Emma.epub").writeText("other")
        assertEquals(WriteResult.AlreadyExists, storage.rename(item("Books/Dune.epub"), "Emma.epub"))
        assertEquals(WriteResult.AlreadyExists, storage.rename(item("Books/Dune.epub"), "Calibre"))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
        assertEquals("other", File(root, "Books/Emma.epub").readText())
    }

    @Test
    fun renameToTheSameNameIsDoneWithoutChange() {
        assertEquals(WriteResult.Done, storage.rename(item("Books/Dune.epub"), "Dune.epub"))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
    }

    @Test
    fun renameCanChangeOnlyTheCase() {
        // Works on case-sensitive and case-insensitive file systems alike.
        assertEquals(WriteResult.Done, storage.rename(item("Books/Dune.epub"), "DUNE.epub"))
        assertEquals(setOf("Calibre", "DUNE.epub"), names("Books"))
        assertEquals("spice", File(root, "Books/DUNE.epub").readText())
    }

    @Test
    fun renameWithABadNameOrAGoneItemIsRefused() {
        assertEquals(WriteResult.BadName(NameProblem.BadCharacter), storage.rename(item("Books/Dune.epub"), "../Dune.epub"))
        assertEquals(WriteResult.BadName(NameProblem.Empty), storage.rename(item("Books/Dune.epub"), ""))
        val dune = item("Books/Dune.epub")
        File(root, "Books/Dune.epub").delete()
        assertEquals(WriteResult.Missing, storage.rename(dune, "Other.epub"))
        assertFalse(File(root, "Books/Other.epub").exists())
    }

    // Move

    @Test
    fun moveTakesAFileOrAFolderWithEverythingInIt() {
        assertEquals(WriteResult.Done, storage.move(item("Books/Dune.epub"), folder("Documents")))
        assertEquals(WriteResult.Done, storage.move(item("Books/Calibre"), folder("Documents/Papers")))
        assertEquals(setOf<String>(), names("Books"))
        assertEquals("spice", File(root, "Documents/Dune.epub").readText())
        assertEquals("persuasion", File(root, "Documents/Papers/Calibre/Old/Persuasion.epub").readText())
    }

    @Test
    fun moveNeverReplacesWhatIsAlreadyThere() {
        File(root, "Documents/Dune.epub").writeText("other")
        File(root, "Documents/Calibre").mkdirs()
        assertEquals(WriteResult.AlreadyExists, storage.move(item("Books/Dune.epub"), folder("Documents")))
        assertEquals(WriteResult.AlreadyExists, storage.move(item("Books/Calibre"), folder("Documents")))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
        assertEquals("other", File(root, "Documents/Dune.epub").readText())
        assertTrue(File(root, "Books/Calibre/Emma.epub").exists())
    }

    @Test
    fun aFolderCannotMoveIntoItselfOrAFolderInsideIt() {
        assertEquals(WriteResult.IntoItself, storage.move(item("Books/Calibre"), folder("Books/Calibre")))
        assertEquals(WriteResult.IntoItself, storage.move(item("Books/Calibre"), folder("Books/Calibre/Old")))
        assertEquals(WriteResult.IntoItself, storage.move(item("Books"), folder("Books/Calibre/Old")))
        assertTrue(File(root, "Books/Calibre/Old/Persuasion.epub").exists())
    }

    @Test
    fun moveIntoTheFolderItIsAlreadyInIsSaid() {
        assertEquals(WriteResult.SameFolder, storage.move(item("Books/Dune.epub"), folder("Books")))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
    }

    @Test
    fun moveOfAGoneItemOrIntoAGoneFolderIsRefused() {
        val dune = item("Books/Dune.epub")
        val papers = folder("Documents/Papers")
        File(root, "Documents/Papers").delete()
        assertEquals(WriteResult.Missing, storage.move(dune, papers))
        assertTrue(File(root, "Books/Dune.epub").exists())
        File(root, "Books/Dune.epub").delete()
        assertEquals(WriteResult.Missing, storage.move(dune, folder("Documents")))
    }

    @Test
    fun moveOfALinkMovesTheLinkAndLeavesItsTarget() {
        Files.createSymbolicLink(File(root, "Books/Shortcut").toPath(), File(root, "Documents/Papers").toPath())
        assertEquals(WriteResult.Done, storage.move(item("Books/Shortcut"), folder("Documents")))
        assertTrue(Files.isSymbolicLink(File(root, "Documents/Shortcut").toPath()))
        assertTrue(File(root, "Documents/Papers").isDirectory)
    }

    // Delete

    @Test
    fun deleteRemovesAFile() {
        val outcome = storage.delete(item("Books/Dune.epub"))
        assertEquals(DeleteOutcome(filesDeleted = 1, filesLeft = 0, isGone = true), outcome)
        assertFalse(File(root, "Books/Dune.epub").exists())
    }

    @Test
    fun deleteRemovesAFolderAndEverythingInItAndReportsProgress() {
        var steps = 0
        val outcome = storage.delete(item("Books/Calibre")) { steps++ }
        assertEquals(DeleteOutcome(filesDeleted = 2, filesLeft = 0, isGone = true), outcome)
        assertFalse(File(root, "Books/Calibre").exists())
        assertTrue(File(root, "Books/Dune.epub").exists())
        assertTrue("progress was never reported", steps >= 2)
    }

    @Test
    fun deletingAFolderNeverFollowsALinkOutOfIt() {
        Files.createSymbolicLink(File(root, "Books/Calibre/Leak").toPath(), outside.toPath())
        Files.createSymbolicLink(File(root, "Books/Calibre/Docs").toPath(), File(root, "Documents").toPath())
        val outcome = storage.delete(item("Books/Calibre"))
        assertTrue(outcome.isGone)
        assertEquals("TOP-SECRET", File(outside, "secret.txt").readText())
        assertTrue(File(root, "Documents/Papers").isDirectory)
    }

    @Test
    fun deletingALinkRemovesOnlyTheLink() {
        Files.createSymbolicLink(File(root, "Books/Shortcut").toPath(), File(root, "Documents").toPath())
        assertTrue(storage.delete(item("Books/Shortcut")).isGone)
        assertFalse(exists(File(root, "Books/Shortcut")))
        assertTrue(File(root, "Documents/Papers").isDirectory)
    }

    @Test
    fun deletingAnItemThatIsAlreadyGoneIsHarmless() {
        val dune = item("Books/Dune.epub")
        File(root, "Books/Dune.epub").delete()
        assertEquals(DeleteOutcome(filesDeleted = 0, filesLeft = 0, isGone = true), storage.delete(dune))
    }

    @Test
    fun filesInsideAreCountedWithACap() {
        assertEquals(2, storage.countFiles(item("Books/Calibre")))
        assertEquals(3, storage.countFiles(item("Books")))
        assertEquals(1, storage.countFiles(item("Books/Dune.epub")))
        assertEquals(0, storage.countFiles(item("Documents")))
        assertEquals(2, storage.countFiles(item("Books"), limit = 2))
    }

    // Upload

    @Test
    fun anUploadIsSavedUnderItsName() {
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        assertEquals(WriteResult.Done, storage.saveUpload(folder("Books"), "Emma.epub", ByteArrayInputStream(bytes)))
        assertArrayEquals(bytes, File(root, "Books/Emma.epub").readBytes())
        assertEquals(setOf("Calibre", "Dune.epub", "Emma.epub"), names("Books"))
    }

    @Test
    fun anUploadNeverReplacesAFileOrFolder() {
        assertEquals(WriteResult.AlreadyExists, storage.saveUpload(folder("Books"), "Dune.epub", ByteArrayInputStream(byteArrayOf(1))))
        assertEquals(WriteResult.AlreadyExists, storage.saveUpload(folder("Books"), "Calibre", ByteArrayInputStream(byteArrayOf(1))))
        assertEquals("spice", File(root, "Books/Dune.epub").readText())
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun aNameTakenWhileTheUploadRanIsNotReplaced() {
        val content = object : InputStream() {
            private var sent = false

            override fun read(): Int = throw UnsupportedOperationException()

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (sent) return -1
                sent = true
                // Another browser saves the same name while this upload is still arriving.
                File(root, "Books/Emma.epub").writeText("first")
                b[off] = 9
                return 1
            }
        }
        assertEquals(WriteResult.AlreadyExists, storage.saveUpload(folder("Books"), "Emma.epub", content))
        assertEquals("first", File(root, "Books/Emma.epub").readText())
        assertEquals(setOf("Calibre", "Dune.epub", "Emma.epub"), names("Books"))
    }

    @Test
    fun anUploadInProgressIsHiddenAndNeverUnderItsRealName() {
        val content = object : InputStream() {
            private var calls = 0

            override fun read(): Int = throw UnsupportedOperationException()

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (calls++ == 1) {
                    assertFalse("partial file under the real name", File(root, "Books/Emma.epub").exists())
                    assertEquals(listOf("Calibre", "Dune.epub"), storage.list(folder("Books"))!!.map { it.name })
                    assertEquals(1, names("Books").count { it.startsWith(".lan-upload-") })
                }
                if (calls > 3) return -1
                b[off] = calls.toByte()
                return 1
            }
        }
        assertEquals(WriteResult.Done, storage.saveUpload(folder("Books"), "Emma.epub", content))
        assertEquals(setOf("Calibre", "Dune.epub", "Emma.epub"), names("Books"))
    }

    @Test
    fun aDroppedUploadLeavesNothingBehind() {
        val content = object : InputStream() {
            private var calls = 0

            override fun read(): Int = throw UnsupportedOperationException()

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (calls++ > 2) throw IOException("Connection reset")
                b[off] = 1
                return 1
            }
        }
        assertThrows(IOException::class.java) { storage.saveUpload(folder("Books"), "Emma.epub", content) }
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun anUploadWithABadNameOrIntoAGoneFolderIsRefused() {
        assertEquals(
            WriteResult.BadName(NameProblem.BadCharacter),
            storage.saveUpload(folder("Books"), "..\\evil.txt", ByteArrayInputStream(byteArrayOf(1))),
        )
        assertEquals(
            WriteResult.BadName(NameProblem.NotAllowed),
            storage.saveUpload(folder("Books"), "..", ByteArrayInputStream(byteArrayOf(1))),
        )
        val papers = folder("Documents/Papers")
        File(root, "Documents/Papers").delete()
        assertEquals(WriteResult.Missing, storage.saveUpload(papers, "a.txt", ByteArrayInputStream(byteArrayOf(1))))
        assertFalse(File(root, "Documents/Papers").exists())
        assertEquals(setOf("Calibre", "Dune.epub"), names("Books"))
    }

    @Test
    fun staleUploadLeftoversAreSweptButLookalikesAreKept() {
        val stale = File(root, "Books/.lan-upload-0123456789abcdef.part").apply {
            writeText("half")
            setLastModified(System.currentTimeMillis() - 2 * 60 * 60 * 1000L)
        }
        val lookalike = File(root, "Books/.lan-upload-notes.txt").apply { writeText("mine") }
        assertEquals(WriteResult.Done, storage.saveUpload(folder("Books"), "Emma.epub", ByteArrayInputStream(byteArrayOf(1))))
        assertFalse(stale.exists())
        assertEquals("mine", lookalike.readText())
    }

    // Folder .zip

    @Test
    fun aFolderZipHoldsEveryFileAndFolderUnderTheFoldersName() {
        File(root, "Books/Calibre/Empty").mkdirs()
        val entries = zipOf("Books/Calibre")
        assertEquals(
            mapOf(
                "Calibre/" to "",
                "Calibre/Emma.epub" to "emma",
                "Calibre/Empty/" to "",
                "Calibre/Old/" to "",
                "Calibre/Old/Persuasion.epub" to "persuasion",
            ),
            entries,
        )
    }

    @Test
    fun aFolderZipLeavesOutLinksAndNamesThePathCheckRefuses() {
        Files.createSymbolicLink(File(root, "Books/Calibre/Leak").toPath(), outside.toPath())
        Files.createSymbolicLink(File(root, "Books/Calibre/secret.txt").toPath(), File(outside, "secret.txt").toPath())
        File(root, "Books/Calibre/back\\slash.txt").writeText("odd")
        val entries = zipOf("Books/Calibre")
        assertEquals(setOf("Calibre/", "Calibre/Emma.epub", "Calibre/Old/", "Calibre/Old/Persuasion.epub"), entries.keys)
        assertFalse(entries.values.any { it.contains("TOP-SECRET") })
    }

    private fun zipOf(path: String): Map<String, String> {
        val out = ByteArrayOutputStream()
        var steps = 0
        storage.writeZip(folder(path), out) { steps++ }
        assertTrue("progress was never reported", steps > 0)
        val entries = sortedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return entries
    }

    @Test
    fun aCaseOnlyRenameNeverPutsALinkInPlaceOfTheFileItPointsTo() {
        val real = File(root, "Books/B.txt").apply { writeText("real") }
        Files.createSymbolicLink(File(root, "Books/a.txt").toPath(), real.toPath())
        assumeTrue("Needs a file system that ignores case", File(root, "Books/b.txt").exists())

        assertEquals(WriteResult.AlreadyExists, storage.rename(item("Books/a.txt"), "b.txt"))

        assertFalse(Files.isSymbolicLink(real.toPath()))
        assertEquals("real", real.readText())
        assertTrue(Files.isSymbolicLink(File(root, "Books/a.txt").toPath()))
    }


    @Test
    fun aZipCutOffByItsReaderSendsNothingMore() {
        File(root, "Books/Calibre/big.bin").writeBytes(java.util.Random(7).let { r -> ByteArray(256 * 1024).also(r::nextBytes) })
        var failed = false
        var writesAfterFailure = 0
        val out = object : java.io.OutputStream() {
            var written = 0
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                if (failed) writesAfterFailure++
                written += len
                if (written > 4_096) {
                    failed = true
                    throw IOException("The browser went away")
                }
            }
        }

        assertThrows(IOException::class.java) { storage.writeZip(folder("Books/Calibre"), out) }

        assertEquals(0, writesAfterFailure)
    }


    @Test
    fun aFreshTempFileOfAnotherUploadIsNeverSwept() {
        // Another upload into Books that has just made its temp file.
        val arriving = File(root, "Books/.lan-upload-0123456789abcdef.part").apply { writeText("arriving") }
        assertEquals(WriteResult.Done, storage.saveUpload(folder("Books"), "Notes.txt", ByteArrayInputStream(byteArrayOf(1))))
        assertEquals("arriving", arriving.readText())
    }

    @Test
    fun twoUploadsIntoTheSameFolderAtOnceBothLand() {
        val firstArriving = java.util.concurrent.CountDownLatch(1)
        val secondSaved = java.util.concurrent.CountDownLatch(1)
        val slow = object : InputStream() {
            private var sent = false

            override fun read(): Int = throw UnsupportedOperationException()

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (sent) return -1
                firstArriving.countDown()
                secondSaved.await(5, java.util.concurrent.TimeUnit.SECONDS)
                sent = true
                b[off] = 'a'.code.toByte()
                return 1
            }
        }
        var first: WriteResult? = null
        val thread = Thread { first = storage.saveUpload(folder("Books"), "a.txt", slow) }.apply { start() }
        assertTrue(firstArriving.await(5, java.util.concurrent.TimeUnit.SECONDS))

        val second = storage.saveUpload(folder("Books"), "b.txt", ByteArrayInputStream("b".toByteArray()))
        secondSaved.countDown()
        thread.join(5_000)

        assertEquals(WriteResult.Done, second)
        assertEquals(WriteResult.Done, first)
        assertEquals("a", File(root, "Books/a.txt").readText())
        assertEquals("b", File(root, "Books/b.txt").readText())
        assertEquals(0, names("Books").count { it.startsWith(".lan-upload-") })
    }


    @Test
    fun deleteCountsAFolderAndroidKeeps() {
        val books = File(root, "Books")
        assertTrue(books.setWritable(false))
        try {
            assumeFalse("Needs a user that folder permissions apply to", Files.isWritable(books.toPath()))
            assertEquals(
                DeleteOutcome(filesDeleted = 2, filesLeft = 0, isGone = false, foldersLeft = 1),
                storage.delete(item("Books/Calibre")),
            )
            // Everything inside went; only the folder itself is kept.
            assertEquals(emptySet<String>(), names("Books/Calibre"))
            assertTrue(File(root, "Books/Calibre").isDirectory)
        } finally {
            books.setWritable(true)
        }
    }

    @Test
    fun countingABigFolderReportsProgress() {
        val big = File(root, "Books/Big").apply { mkdirs() }
        repeat(600) { File(big, "f$it.txt").writeText("x") }
        var steps = 0
        assertEquals(600, storage.countFiles(item("Books/Big")) { steps++ })
        assertEquals(2, steps)
    }

    @Test
    fun anUploadReportsProgressAroundWritingThroughToStorage() {
        var steps = 0
        val result = storage.saveUpload(folder("Books"), "Notes.txt", ByteArrayInputStream("n".toByteArray())) { steps++ }
        assertEquals(WriteResult.Done, result)
        assertEquals(2, steps)
        assertEquals("n", File(root, "Books/Notes.txt").readText())
    }

    // A selection as one .zip

    @Test
    fun aSelectionZipHoldsEachItemUnderItsOwnNameAndLeavesOutLinks() {
        // Links that lead outside are never items at all; these lead inside, and are still left out.
        Files.createSymbolicLink(File(root, "Books/Shortcut").toPath(), File(root, "Documents").toPath())
        Files.createSymbolicLink(File(root, "Books/alias.epub").toPath(), File(root, "Books/Dune.epub").toPath())
        Files.createSymbolicLink(File(root, "Books/Calibre/inner.txt").toPath(), File(outside, "secret.txt").toPath())
        val out = ByteArrayOutputStream()
        var steps = 0

        storage.writeZip(listOf(item("Books/Dune.epub"), item("Books/Calibre"), item("Books/Shortcut"), item("Books/alias.epub")), out) { steps++ }

        val entries = sortedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        assertEquals(
            mapOf(
                "Calibre/" to "",
                "Calibre/Emma.epub" to "emma",
                "Calibre/Old/" to "",
                "Calibre/Old/Persuasion.epub" to "persuasion",
                "Dune.epub" to "spice",
            ),
            entries,
        )
        assertFalse(entries.values.any { it.contains("TOP-SECRET") })
        assertTrue("progress was never reported", steps > 0)
    }

    @Test
    fun aSelectionZipCutOffByItsReaderSendsNothingMore() {
        File(root, "Books/big.bin").writeBytes(java.util.Random(7).let { r -> ByteArray(256 * 1024).also(r::nextBytes) })
        var failed = false
        var writesAfterFailure = 0
        val out = object : java.io.OutputStream() {
            var written = 0
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                if (failed) writesAfterFailure++
                written += len
                if (written > 4_096) {
                    failed = true
                    throw IOException("The browser went away")
                }
            }
        }

        assertThrows(IOException::class.java) { storage.writeZip(listOf(item("Books/big.bin"), item("Books/Dune.epub")), out) }

        assertEquals(0, writesAfterFailure)
    }
}
