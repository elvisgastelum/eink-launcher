package com.elvisgastelum.einklauncher.lan

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SharedStorageTest {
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
        File(root, "Books/Calibre").mkdirs()
        File(root, "Books/Dune.epub").writeText("spice")
        storage = SharedStorage(root)
    }

    private fun inside(path: String): StoragePath.Inside {
        val resolved = storage.resolve(path)
        assertTrue("'$path' should resolve inside, got $resolved", resolved is StoragePath.Inside)
        return resolved as StoragePath.Inside
    }

    @Test
    fun emptyPathIsTheRoot() {
        val root = inside("")
        assertEquals(storage.root, root.file)
        assertEquals(emptyList<String>(), root.segments)
    }

    @Test
    fun relativePathsResolveUnderTheRoot() {
        assertEquals(File(storage.root, "Books/Calibre"), inside("Books/Calibre").file)
        assertEquals(listOf("Books", "Calibre"), inside("Books/Calibre").segments)
        assertEquals(File(storage.root, "Books/Dune.epub"), inside("Books/Dune.epub").file)
    }

    @Test
    fun dotSegmentsAbsolutePathsAndOddCharactersAreRefused() {
        listOf(
            "..",
            "../outside/secret.txt",
            "Books/../..",
            "Books/../../outside",
            ".",
            "./Books",
            "/etc/passwd",
            "/",
            "Books//Calibre",
            "Books/",
            "Books\\..\\..\\outside",
            "Books\u0000.epub",
            "Books\n",
        ).forEach { assertEquals("'$it'", StoragePath.Invalid, storage.resolve(it)) }
    }

    @Test
    fun aStillEncodedPathIsJustANameAndCannotLeave() {
        // A double-encoded "../" reaches this layer as literal percent signs, never as a parent step.
        val resolved = inside("%2e%2e%2f..%2foutside%2fsecret.txt")
        assertTrue(resolved.file.path.startsWith(storage.root.path))
        assertTrue(!resolved.file.exists())
    }

    @Test
    fun linksLeadingOutsideAreRefused() {
        Files.createSymbolicLink(File(root, "escape").toPath(), outside.toPath())
        Files.createSymbolicLink(File(root, "secret-link.txt").toPath(), File(outside, "secret.txt").toPath())
        assertEquals(StoragePath.Outside, storage.resolve("escape"))
        assertEquals(StoragePath.Outside, storage.resolve("escape/secret.txt"))
        assertEquals(StoragePath.Outside, storage.resolve("secret-link.txt"))
    }

    @Test
    fun linksThatStayInsideAreFollowed() {
        Files.createSymbolicLink(File(root, "Library").toPath(), File(root, "Books").toPath())
        val resolved = inside("Library/Dune.epub")
        assertEquals(File(storage.root, "Books/Dune.epub"), resolved.file)
        assertEquals(listOf("Library", "Dune.epub"), resolved.segments)
    }

    @Test
    fun listingPutsFoldersFirstThenNamesIgnoringCase() {
        File(root, "Books/apple.pdf").writeText("a")
        File(root, "Books/Zebra").mkdirs()
        File(root, "Books/banana.txt").writeText("bb")
        val names = storage.list(inside("Books").file)!!.map { it.name }
        assertEquals(listOf("Calibre", "Zebra", "apple.pdf", "banana.txt", "Dune.epub"), names)
    }

    @Test
    fun listingGivesSizeAndDateAndHidesLinksLeadingOutside() {
        Files.createSymbolicLink(File(root, "Books/escape").toPath(), outside.toPath())
        Files.createSymbolicLink(File(root, "Books/gone").toPath(), File(root, "missing").toPath())
        val dune = File(root, "Books/Dune.epub").apply { setLastModified(1_765_000_000_000) }
        val entries = storage.list(inside("Books").file)!!
        assertEquals(listOf("Calibre", "Dune.epub"), entries.map { it.name })
        val entry = entries.single { it.name == "Dune.epub" }
        assertEquals(false, entry.isFolder)
        assertEquals(5L, entry.size)
        assertEquals(dune.lastModified(), entry.modifiedMillis)
        assertTrue(entries.single { it.name == "Calibre" }.isFolder)
    }

    @Test
    fun listingAFileGivesNull() {
        assertNull(storage.list(inside("Books/Dune.epub").file))
    }

    @Test
    fun syntaxCheckNeedsNoDisk() {
        assertTrue(SharedStorage.isValidRelativePath("Books/Not there yet"))
        assertTrue(SharedStorage.isValidRelativePath(""))
        assertTrue(!SharedStorage.isValidRelativePath("../x"))
    }
}
