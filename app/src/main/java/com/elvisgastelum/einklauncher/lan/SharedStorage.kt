package com.elvisgastelum.einklauncher.lan

import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Where a `?path=` value leads. */
sealed interface StoragePath {
    /**
     * A place inside shared storage. [file] is canonical (links resolved, still inside the root);
     * [segments] are the names as the browser asked for them, for the trail.
     */
    data class Inside(val file: File, val segments: List<String>) : StoragePath

    /** The value is not a plain relative path: `..`, `.`, absolute, empty parts or odd characters. */
    data object Invalid : StoragePath

    /** The value is well formed but a link takes it outside shared storage. */
    data object Outside : StoragePath
}

/** One row of a folder listing. [size] is 0 for folders. */
data class StorageEntry(val name: String, val isFolder: Boolean, val size: Long, val modifiedMillis: Long)

/**
 * An existing file or folder to change. [file] is the entry itself in its real (canonical) folder: when the
 * entry is a link, it is the link, never what the link points to, so deleting or moving a link changes only
 * the link. [isFolder] is true only for a real folder, not for a link to one.
 */
data class StorageItem(val file: File, val segments: List<String>, val isFolder: Boolean) {
    val name: String get() = segments.last()
}

/** Why a name cannot be used for a new or renamed file or folder. */
enum class NameProblem {
    Empty,

    /** `/`, `\` or a control character. */
    BadCharacter,

    /** `.`, `..` or a name kept for unfinished uploads. */
    NotAllowed,

    /** More than [SharedStorage.MAX_NAME_BYTES] bytes in UTF-8, more than the phone's file system takes. */
    TooLong,
}

/** The result of a change to shared storage. Only [Done] changed anything. */
sealed interface WriteResult {
    data object Done : WriteResult

    /** The name is taken (by a file or a folder, in any letter case the file system ignores). */
    data object AlreadyExists : WriteResult

    /** The item, or the folder to put something in, is no longer there. */
    data object Missing : WriteResult

    /** A folder cannot go into itself or a folder inside it. */
    data object IntoItself : WriteResult

    /** The item is already in that folder. */
    data object SameFolder : WriteResult

    /** The phone ran out of space. */
    data object NoSpace : WriteResult

    /** Android refused the change, for example for lack of permission. */
    data object Failed : WriteResult

    data class BadName(val problem: NameProblem) : WriteResult
}

/**
 * What a delete did. [filesLeft] counts files (and folders that could not be read) Android refused to
 * delete; [foldersLeft] counts folders still there after their delete, such as a protected one;
 * [isGone] is true when the item no longer exists.
 */
data class DeleteOutcome(val filesDeleted: Int, val filesLeft: Int, val isGone: Boolean, val foldersLeft: Int = 0)

/**
 * The phone's shared storage as the LAN page sees it. Every path is checked twice: by its text (no `..`,
 * `.`, leading `/`, empty parts, backslashes or control characters) and by where it really leads after
 * links are resolved, which must be the root or below it.
 *
 * Changes go through the same check: [item] and [folder] are built on [resolve], and new names must pass
 * [nameProblem], so every write lands inside shared storage. Nothing is ever overwritten: each change
 * checks that its target name is free and makes the change under one lock, and moves never replace. A
 * folder is deleted or zipped without following links, so neither ever reaches outside.
 *
 * `Android/data` and `Android/obb` ([isHidden]) are never listed or zipped: Android keeps apps' own files
 * there and does not let this app read or write them.
 */
class SharedStorage(root: File, private val random: SecureRandom = SecureRandom()) {
    val root: File = root.canonicalFile
    private val rootPrefix = this.root.path.let { if (it.endsWith(File.separator)) it else it + File.separator }

    /** Held while a change checks that a name is free and takes it, so two browsers cannot both take it. */
    private val writeLock = Any()

    /** Temporary files of uploads still arriving; the sweep of stale leftovers never touches them. */
    private val activeUploads: MutableSet<File> = ConcurrentHashMap.newKeySet()

    /** Resolves a decoded `?path=` value; "" is the root. */
    fun resolve(relativePath: String): StoragePath {
        if (relativePath.isEmpty()) return StoragePath.Inside(root, emptyList())
        if (!isValidRelativePath(relativePath)) return StoragePath.Invalid
        val canonical = try {
            File(root, relativePath).canonicalFile
        } catch (e: IOException) {
            return StoragePath.Invalid
        }
        return if (isInside(canonical)) StoragePath.Inside(canonical, relativePath.split('/')) else StoragePath.Outside
    }

    /** The existing folder at [relativePath] ("" is the root), canonical; null for anything else. */
    fun folder(relativePath: String): File? =
        (resolve(relativePath) as? StoragePath.Inside)?.file?.takeIf { it.isDirectory }

    /**
     * The existing file or folder at [relativePath] to change, or null when the path is the root, is not
     * valid, leads outside shared storage or does not exist. See [StorageItem] for how links are treated.
     */
    fun item(relativePath: String): StorageItem? {
        if (relativePath.isEmpty() || resolve(relativePath) !is StoragePath.Inside) return null
        val segments = relativePath.split('/')
        val parent = folder(segments.dropLast(1).joinToString("/")) ?: return null
        val file = File(parent, segments.last())
        if (!exists(file)) return null
        return StorageItem(file, segments, Files.isDirectory(file.toPath(), LinkOption.NOFOLLOW_LINKS))
    }

    /**
     * Lists [folder]: folders first, then files, each by name ignoring case. Entries whose links lead
     * outside shared storage, or nowhere, are left out, and so are uploads still arriving and the folders
     * [isHidden] hides. Null when the folder cannot be read, and for a hidden folder, which reads the same.
     */
    fun list(folder: File): List<StorageEntry>? {
        if (isHidden(folder)) return null
        val children = folder.listFiles() ?: return null
        return children.mapNotNull { child ->
            if (isUploadTemp(child.name)) return@mapNotNull null
            val canonical = try {
                child.canonicalFile
            } catch (e: IOException) {
                return@mapNotNull null
            }
            if (!isInside(canonical) || !canonical.exists() || isHiddenPath(canonical.path)) return@mapNotNull null
            val isFolder = canonical.isDirectory
            StorageEntry(
                name = child.name,
                isFolder = isFolder,
                size = if (isFolder) 0L else canonical.length(),
                modifiedMillis = canonical.lastModified(),
            )
        }.sortedWith(
            compareByDescending<StorageEntry> { it.isFolder }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                .thenBy { it.name },
        )
    }

    /**
     * A mark of what [list] shows for the folder at [relativePath]: it changes when an entry is added, removed, renamed,
     * or gets another size or date. It is a hash, so it holds no name. Over [MAX_COMPARED_ENTRIES] entries it compares
     * only their number and the folder's own date, which a change inside a file does not touch.
     */
    fun revision(relativePath: String): String {
        val folder = folder(relativePath) ?: return "gone"
        // Read first: what changes while the folder is listed is then a newer date.
        val modified = folder.lastModified()
        val count = if (isHidden(folder)) null else folder.list()?.size
        if (count == null) return "closed"
        if (count > MAX_COMPARED_ENTRIES) return "$count-$modified"
        val digest = MessageDigest.getInstance("SHA-256")
        for (entry in list(folder) ?: return "closed") {
            // No name holds a slash, so it ends each one.
            digest.update("${entry.name}/${entry.isFolder}/${entry.size}/${entry.modifiedMillis}/".toByteArray(Charsets.UTF_8))
        }
        return digest.digest().take(REVISION_BYTES).joinToString("") { hex(it) }
    }

    /** When the folder at [relativePath] last gained, lost or renamed an entry, in one cheap check; -1 when it is not shown. */
    fun glance(relativePath: String): Long = folder(relativePath)?.takeUnless(::isHidden)?.lastModified() ?: -1

    /** Makes the folder [name] in [folder]. */
    fun createFolder(folder: File, name: String): WriteResult {
        nameProblem(name)?.let { return WriteResult.BadName(it) }
        synchronized(writeLock) {
            if (!folder.isDirectory) return WriteResult.Missing
            val target = File(folder, name)
            if (exists(target)) return WriteResult.AlreadyExists
            return try {
                Files.createDirectory(target.toPath())
                WriteResult.Done
            } catch (e: FileAlreadyExistsException) {
                WriteResult.AlreadyExists
            } catch (e: IOException) {
                failure(folder)
            }
        }
    }

    /**
     * Gives [item] the name [newName] in the same folder. The same name is done without change; a name that
     * differs only in letter case renames even where the file system ignores case.
     */
    fun rename(item: StorageItem, newName: String): WriteResult {
        nameProblem(newName)?.let { return WriteResult.BadName(it) }
        if (newName == item.name) return if (exists(item.file)) WriteResult.Done else WriteResult.Missing
        synchronized(writeLock) {
            if (!exists(item.file)) return WriteResult.Missing
            val target = File(item.file.parentFile, newName)
            if (exists(target)) {
                // On a file system that ignores case, "dune.epub" is "Dune.epub" itself: only the case changes.
                // Files.move would see one file and do nothing, so rename it directly.
                // Compared without following links, so a link renamed to its target's name is refused, never
                // put in the target's place.
                val sameEntry = try {
                    val key = entryKey(item.file)
                    key != null && key == entryKey(target) && item.file.parentFile?.list()?.contains(newName) == false
                } catch (e: IOException) {
                    false
                }
                if (!sameEntry) return WriteResult.AlreadyExists
                return if (item.file.renameTo(target)) WriteResult.Done else WriteResult.Failed
            }
            return moveEntry(item.file, target)
        }
    }

    /** Moves [item] into the folder [destination], keeping its name. */
    fun move(item: StorageItem, destination: File): WriteResult = synchronized(writeLock) {
        if (!exists(item.file) || !destination.isDirectory) return WriteResult.Missing
        val target = destination.canonicalFile
        if (item.isFolder) {
            val itself = item.file.canonicalPath
            if (target.path == itself || target.path.startsWith(itself + File.separator)) return WriteResult.IntoItself
        }
        if (item.file.parentFile == target) return WriteResult.SameFolder
        val moved = File(target, item.name)
        if (exists(moved)) return WriteResult.AlreadyExists
        moveEntry(item.file, moved)
    }

    /**
     * Deletes [item]; a folder with everything in it. Links are deleted as links and never followed. A file
     * Android refuses is skipped and counted, and the rest is still deleted; so is a folder that is still
     * there after its delete. [onProgress] runs after each step, so a long delete is not taken for a
     * stalled connection.
     *
     * Files.delete removes a link itself, never what it points to. The walk checks a folder is a folder
     * before it lists it by path, so another app that swaps it for a link in between could get the link's
     * target listed; Android's shared storage does not let apps make links, so this is left as is.
     */
    fun delete(item: StorageItem, onProgress: () -> Unit = {}): DeleteOutcome {
        val start = item.file.toPath()
        if (!exists(item.file)) return DeleteOutcome(0, 0, isGone = true)
        var deleted = 0
        var left = 0
        var foldersLeft = 0
        Files.walkFileTree(
            start,
            object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    try {
                        Files.delete(file)
                        deleted++
                    } catch (e: IOException) {
                        left++
                    }
                    onProgress()
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                    left++
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    try {
                        Files.delete(dir)
                    } catch (e: NoSuchFileException) {
                        // Already gone, as wanted.
                    } catch (e: IOException) {
                        // Refused: something inside was kept, or Android protects the folder itself.
                        if (exists(dir.toFile())) foldersLeft++
                    }
                    onProgress()
                    return FileVisitResult.CONTINUE
                }
            },
        )
        return DeleteOutcome(deleted, left, isGone = !exists(item.file), foldersLeft = foldersLeft)
    }

    /**
     * The files in [item] (1 for a file), counting at most [limit]; links count as files. [onProgress] runs
     * every [PROGRESS_EVERY_ENTRIES] entries walked, so counting a big folder is not taken for a stalled
     * connection.
     */
    fun countFiles(item: StorageItem, limit: Int = MAX_COUNTED_FILES, onProgress: () -> Unit = {}): Int {
        if (!item.isFolder) return 1
        var count = 0
        var walked = 0
        fun step() {
            walked++
            if (walked % PROGRESS_EVERY_ENTRIES == 0) onProgress()
        }
        try {
            Files.walkFileTree(
                item.file.toPath(),
                object : SimpleFileVisitor<Path>() {
                    override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                        step()
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                        step()
                        count++
                        return if (count >= limit) FileVisitResult.TERMINATE else FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
                },
            )
        } catch (e: IOException) {
            // Counted as far as Android let us.
        }
        return minOf(count, limit)
    }

    /**
     * Saves an uploaded file [name] into [folder] from [content]. It is written to a hidden temporary file
     * in the same folder and renamed into place only once complete, so a dropped connection never leaves a
     * partial file under the real name. A name that is taken, before or during the upload, is refused and
     * nothing is replaced. [onProgress] runs around writing the file through to storage, which can take a
     * while for a big file, so it is not taken for a stalled connection.
     *
     * @throws IOException when reading [content] fails (the browser went away); nothing is left behind.
     */
    fun saveUpload(folder: File, name: String, content: InputStream, onProgress: () -> Unit = {}): WriteResult {
        nameProblem(name)?.let { return WriteResult.BadName(it) }
        if (!folder.isDirectory) return WriteResult.Missing
        if (exists(File(folder, name))) return WriteResult.AlreadyExists
        sweepStaleUploads(folder)
        val (temp, channel) = try {
            newUploadTemp(folder)
        } catch (e: IOException) {
            return failure(folder)
        }
        activeUploads += temp
        var committed = false
        try {
            copyToTemp(content, channel, folder, onProgress)?.let { return it }
            // Closed before the rename, so storage sees a finished file under its real name.
            try {
                channel.close()
            } catch (e: IOException) {
                return failure(folder)
            }
            synchronized(writeLock) {
                if (exists(File(folder, name))) return WriteResult.AlreadyExists
                val result = moveEntry(temp, File(folder, name))
                committed = result == WriteResult.Done
                return result
            }
        } finally {
            closeQuietly(channel)
            activeUploads -= temp
            if (!committed) temp.delete()
        }
    }

    /**
     * Writes [folder] as a .zip to [out] while walking it, so it is never held in memory. Entries are named
     * `<name>/…`; links, files Android does not let us read, names the path check refuses and the folders
     * [isHidden] hides are left out. [onProgress] runs after each entry.
     */
    fun writeZip(folder: File, out: OutputStream, name: String = folder.name, onProgress: () -> Unit = {}) =
        zipTo(out) { zip -> addToZip(zip, folder.toPath(), name, onProgress) }

    /**
     * Writes [items], entries of one folder, as one .zip to [out] the same way: a file is an entry named after
     * it and a folder's entries go under its name. An item that is a link is left out, like a link inside a
     * folder; the walk never follows one.
     */
    fun writeZip(items: List<StorageItem>, out: OutputStream, onProgress: () -> Unit = {}) =
        zipTo(out) { zip -> items.forEach { addToZip(zip, it.file.toPath(), it.name, onProgress) } }

    private inline fun zipTo(out: OutputStream, write: (ZipOutputStream) -> Unit) {
        // Closed even when the browser goes away, so its Deflater's native memory is freed at once. Closing
        // only flushes [out]: the connection stays the caller's.
        val sink = KeepOpenOutputStream(out)
        ZipOutputStream(sink).use { zip ->
            try {
                zip.setLevel(Deflater.BEST_SPEED)
                write(zip)
                zip.finish()
            } catch (e: Throwable) {
                sink.discard = true
                throw e
            }
        }
    }

    /** Adds [start], a file or a folder walked without following links, as entries named `<name>` and `<name>/…`. */
    private fun addToZip(zip: ZipOutputStream, start: Path, name: String, onProgress: () -> Unit) {
        fun entryName(path: Path): String {
            val relative = start.relativize(path).toString().replace(File.separatorChar, '/')
            return if (relative.isEmpty()) name else "$name/$relative"
        }

        Files.walkFileTree(
            start,
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    // Walked paths need no resolving: the walk starts at a canonical folder or one entry of it and
                    // follows no link, and names match ignoring case.
                    if (isHiddenPath(dir.toString())) return FileVisitResult.SKIP_SUBTREE
                    if (dir != start && !isValidRelativePath(dir.fileName.toString())) return FileVisitResult.SKIP_SUBTREE
                    zip.putNextEntry(ZipEntry(entryName(dir) + "/").apply { lastModifiedTime = attrs.lastModifiedTime() })
                    zip.closeEntry()
                    onProgress()
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (!attrs.isRegularFile || !isValidRelativePath(file.fileName.toString())) return FileVisitResult.CONTINUE
                    if (isUploadTemp(file.fileName.toString()) || isHiddenPath(file.toString())) return FileVisitResult.CONTINUE
                    val input = try {
                        // Opened without following a link, in case the file was swapped for one since the walk
                        // saw it. A swap of a folder above it is not caught; Android's shared storage does not
                        // let apps make links.
                        Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)
                    } catch (e: IOException) {
                        return FileVisitResult.CONTINUE
                    }
                    input.use {
                        zip.putNextEntry(ZipEntry(entryName(file)).apply { lastModifiedTime = attrs.lastModifiedTime() })
                        it.copyTo(zip, ZIP_BUFFER_BYTES)
                        zip.closeEntry()
                    }
                    onProgress()
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
            },
        )
    }

    /** The file system's identity of the entry itself, a link as a link, or null where it has none. */
    private fun entryKey(file: File): Any? =
        Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS).fileKey()

    private fun isInside(canonical: File): Boolean = canonical.path == root.path || canonical.path.startsWith(rootPrefix)

    /**
     * True for `Android/data` and `Android/obb` and everything in them, which the LAN pages never list or
     * zip. [file] is matched by where it really leads from [root], ignoring case, so another spelling or a
     * link that leads there is hidden too. This only hides: every request still gets the same checks.
     */
    private fun isHidden(file: File): Boolean {
        val canonical = try {
            file.canonicalFile
        } catch (e: IOException) {
            return false
        }
        return isHiddenPath(canonical.path)
    }

    /**
     * [isHidden] for a [path] that needs no resolving: already canonical, or walked without following links
     * from a canonical folder or one entry of it, whose name may differ only in case.
     */
    private fun isHiddenPath(path: String): Boolean {
        if (!path.startsWith(rootPrefix)) return false
        val parts = path.substring(rootPrefix.length).split(File.separatorChar)
        return parts.size >= 2 && parts[0].equals(ANDROID_FOLDER, ignoreCase = true) &&
            HIDDEN_IN_ANDROID.any { parts[1].equals(it, ignoreCase = true) }
    }

    /** Moves one entry (a link as a link), never replacing; the caller checked [target] is free. */
    private fun moveEntry(source: File, target: File): WriteResult = try {
        Files.move(source.toPath(), target.toPath())
        WriteResult.Done
    } catch (e: FileAlreadyExistsException) {
        WriteResult.AlreadyExists
    } catch (e: IOException) {
        if (exists(source)) failure(target.parentFile ?: source) else WriteResult.Missing
    }

    /** Copies [content] into [out]; null when done, or why writing to the phone failed. */
    private fun copyToTemp(content: InputStream, out: FileChannel, folder: File, onProgress: () -> Unit): WriteResult? {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        val chunk = ByteBuffer.wrap(buffer)
        while (true) {
            // A read failure is the browser's and propagates; a write failure is the phone's.
            val n = content.read(buffer)
            if (n < 0) break
            try {
                chunk.clear()
                chunk.limit(n)
                while (chunk.hasRemaining()) out.write(chunk)
            } catch (e: IOException) {
                return failure(folder)
            }
        }
        try {
            onProgress()
            out.force(true)
            onProgress()
        } catch (e: IOException) {
            return failure(folder)
        }
        return null
    }

    /**
     * A new hidden temporary file in [folder], made and opened in one step (CREATE_NEW), so nothing can put
     * another file or a link in its place between making it and writing to it.
     */
    private fun newUploadTemp(folder: File): Pair<File, FileChannel> {
        while (true) {
            val suffix = ByteArray(UPLOAD_ID_BYTES).also(random::nextBytes).joinToString("") { hex(it) }
            val temp = File(folder, "$UPLOAD_PREFIX$suffix$UPLOAD_SUFFIX")
            try {
                return temp to FileChannel.open(temp.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
            } catch (e: FileAlreadyExistsException) {
                // Another upload drew the same name; draw again.
            }
        }
    }

    /**
     * Deletes leftovers of uploads cut off by a crash: only names this class makes, untouched for over
     * [STALE_UPLOAD_MILLIS]. A file still arriving is written to all the time, so it never looks stale,
     * even in the moment between another upload making it and listing it as its own.
     */
    private fun sweepStaleUploads(folder: File) {
        val staleBefore = System.currentTimeMillis() - STALE_UPLOAD_MILLIS
        folder.listFiles()?.forEach { child ->
            if (UPLOAD_TEMP.matches(child.name) && child !in activeUploads && child.isFile && child.lastModified() < staleBefore) {
                child.delete()
            }
        }
    }

    private fun failure(folder: File): WriteResult =
        if (folder.usableSpace < LOW_SPACE_BYTES) WriteResult.NoSpace else WriteResult.Failed

    /** Lets a [ZipOutputStream] finish without closing the connection under it. */
    private class KeepOpenOutputStream(out: OutputStream) : FilterOutputStream(out) {
        /**
         * Set when writing the zip failed: everything after is dropped, so closing the zip cannot fail again
         * (its Deflater is then always freed) and a cut-off zip never gets the ending that makes it look whole.
         */
        var discard = false

        override fun write(b: Int) {
            if (!discard) out.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (!discard) out.write(b, off, len)
        }

        override fun flush() {
            if (!discard) out.flush()
        }

        override fun close() = flush()
    }

    companion object {
        /** The longest name most Android file systems take, in UTF-8 bytes. */
        const val MAX_NAME_BYTES = 255
        const val MAX_COUNTED_FILES = 100_000

        /** The most entries [revision] compares one by one. */
        const val MAX_COMPARED_ENTRIES = 1_000
        private const val REVISION_BYTES = 12
        private const val UPLOAD_PREFIX = ".lan-upload-"
        private const val UPLOAD_SUFFIX = ".part"
        private const val UPLOAD_ID_BYTES = 8
        private val UPLOAD_TEMP = Regex("""\.lan-upload-[0-9a-f]{16}\.part""")
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val PROGRESS_EVERY_ENTRIES = 256
        private const val STALE_UPLOAD_MILLIS = 60 * 60 * 1000L
        private const val ZIP_BUFFER_BYTES = 64 * 1024
        private const val LOW_SPACE_BYTES = 1024L * 1024
        private const val ANDROID_FOLDER = "Android"

        /** Folders of [ANDROID_FOLDER] that Android keeps to the apps they belong to; see [isHidden]. */
        private val HIDDEN_IN_ANDROID = listOf("data", "obb")

        /** The text check alone, with no disk access: "" (the root) or names joined by single slashes. */
        fun isValidRelativePath(relativePath: String): Boolean {
            if (relativePath.isEmpty()) return true
            if (relativePath.any { it == '\\' || it.code < 0x20 || it.code == 0x7F }) return false
            return relativePath.split('/').none { it.isEmpty() || it == "." || it == ".." }
        }

        /**
         * Why [name] cannot be a new name for a file or folder, or null when it can: one part the path
         * check accepts ([isValidRelativePath]), not kept for uploads, at most [MAX_NAME_BYTES] bytes.
         */
        fun nameProblem(name: String): NameProblem? = when {
            name.isEmpty() -> NameProblem.Empty
            name.any { it == '/' || it == '\\' || it.code < 0x20 || it.code == 0x7F } -> NameProblem.BadCharacter
            name == "." || name == ".." || name.startsWith(UPLOAD_PREFIX) -> NameProblem.NotAllowed
            name.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES -> NameProblem.TooLong
            !isValidRelativePath(name) -> NameProblem.NotAllowed
            else -> null
        }

        private fun hex(byte: Byte): String = Integer.toHexString((byte.toInt() and 0xFF) or 0x100).substring(1)

        private fun isUploadTemp(name: String): Boolean = name.startsWith(UPLOAD_PREFIX) && name.endsWith(UPLOAD_SUFFIX)

        private fun exists(file: File): Boolean = Files.exists(file.toPath(), LinkOption.NOFOLLOW_LINKS)
    }
}

private fun closeQuietly(closeable: java.io.Closeable) {
    try {
        closeable.close()
    } catch (e: IOException) {
        // Nothing more to do.
    }
}
