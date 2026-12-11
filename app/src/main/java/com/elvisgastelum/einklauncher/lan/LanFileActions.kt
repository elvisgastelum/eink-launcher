package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.http.HttpRequest
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.MultipartException
import com.elvisgastelum.einklauncher.lan.http.MultipartReader
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale

/**
 * The routes that change shared storage: New folder, Rename, Move and Delete (each a GET dialog and a POST)
 * and Upload (a POST). [LanRouter] checks the session first, and for every POST the method and the same
 * origin through its `writeAction`.
 *
 * Every POST names its folder with `?path=` and its items as names in that folder. The folder goes through
 * [SharedStorage.folder] and each item through [SharedStorage.item], the one path check, and new names
 * through [SharedStorage.nameProblem], so no change reaches outside shared storage; a move's destination is
 * checked the same way. A POST that works answers 303 back to the folder. A refused try shows its dialog
 * again with the reason and what was typed. Outcomes worth reading, such as files an upload skipped, go in
 * a one-shot [Notice]. Repeating a POST that already worked (a double click, Back) is harmless.
 *
 * Move and Delete take several items, ready for MVP-78's selection bar.
 */
internal class LanFileActions(
    private val storage: SharedStorage,
    private val pages: LanPages,
    private val notices: LanNotices,
) {
    /** A folder inside shared storage: [segments] from the root, [file] canonical. */
    private class Place(val segments: List<String>, val file: File) {
        val name: String get() = segments.lastOrNull() ?: ROOT_NAME
        val href: String get() = LanPages.folderHref(segments)

        fun pathTo(item: String) = (segments + item).joinToString("/")
    }

    /** How much one upload may hold: the phone's free space less a reserve, so Android keeps room to work. */
    fun freeBytes(folder: File): Long = maxOf(0L, folder.usableSpace - UPLOAD_RESERVE_BYTES)

    fun newFolderPage(request: HttpRequest): HttpResponse {
        val place = place(request.query["path"].orEmpty()) ?: return missingFolder(request.query["path"].orEmpty())
        return dialogPage(place, Dialog.NewFolder())
    }

    fun createFolder(request: HttpRequest): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        val form = readForm(request) ?: return badForm()
        val name = form.single("name").orEmpty().trim()
        return when (val result = storage.createFolder(place.file, name)) {
            WriteResult.Done -> HttpResponse.redirect(place.href)
            WriteResult.Missing -> missingFolder(path)
            else -> dialogPage(place, Dialog.NewFolder(name, problemText(result, place, name)), statusOf(result))
        }
    }

    fun renamePage(request: HttpRequest): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        val name = request.query["item"]?.takeIf(::isItemName) ?: return badItem()
        storage.item(place.pathTo(name)) ?: return gone(place, name)
        return dialogPage(place, Dialog.Rename(name))
    }

    fun rename(request: HttpRequest): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        val form = readForm(request) ?: return badForm()
        val itemName = form.single("item")?.takeIf(::isItemName) ?: return badItem()
        val item = storage.item(place.pathTo(itemName)) ?: return gone(place, itemName)
        val newName = form.single("name").orEmpty().trim()
        return when (val result = storage.rename(item, newName)) {
            WriteResult.Done -> HttpResponse.redirect(place.href)
            WriteResult.Missing -> gone(place, itemName)
            else -> dialogPage(place, Dialog.Rename(itemName, newName, problemText(result, place, newName)), statusOf(result))
        }
    }

    /** The Move dialog: `?path=` is the folder it browses, `from` the folder the item is in. */
    fun movePage(request: HttpRequest): HttpResponse {
        val fromPath = request.query["from"].orEmpty()
        val place = place(fromPath) ?: return missingFolder(fromPath)
        val itemName = request.query["item"]?.takeIf(::isItemName) ?: return badItem()
        val item = storage.item(place.pathTo(itemName)) ?: return gone(place, itemName)
        val browsePath = request.query["path"].orEmpty()
        if (!SharedStorage.isValidRelativePath(browsePath)) return badAddress()
        val browse = place(browsePath)
        return if (browse != null) {
            dialogPage(place, moveDialog(place, item, browse, error = null))
        } else {
            dialogPage(place, moveDialog(place, item, nearestPlace(browsePath), chooseAnother(browsePath)))
        }
    }

    fun move(request: HttpRequest): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        val form = readForm(request) ?: return badForm()
        val names = form.all("item")
        if (names.isEmpty() || !names.all(::isItemName)) return badItem()
        val toPath = form.single("to") ?: return badForm()
        if (!SharedStorage.isValidRelativePath(toPath)) return badAddress()
        val items = names.mapNotNull { storage.item(place.pathTo(it)) }
        // Nothing left to move: a repeated POST after it worked, or someone else moved it.
        if (items.isEmpty()) return gone(place, names.first())
        val destination = place(toPath)
        if (names.size == 1) {
            val item = items.single()
            if (destination == null) {
                return dialogPage(place, moveDialog(place, item, nearestPlace(toPath), chooseAnother(toPath)), 409)
            }
            return when (val result = storage.move(item, destination.file)) {
                WriteResult.Done -> HttpResponse.redirect(place.href)
                WriteResult.Missing -> if (exists(item)) {
                    dialogPage(place, moveDialog(place, item, nearestPlace(toPath), chooseAnother(toPath)), 409)
                } else {
                    gone(place, item.name)
                }
                else -> dialogPage(place, moveDialog(place, item, destination, moveProblem(result, destination, item.name, alone = true)), statusOf(result))
            }
        }
        if (destination == null) return notices.redirect(place.href, Notice("${lastName(toPath)} is no longer there. Nothing was moved."))
        val problems = names.filter { name -> items.none { it.name == name } }.map { "$it: no longer in ${place.name}." } +
            items.mapNotNull { item ->
                val result = storage.move(item, destination.file)
                if (result == WriteResult.Done) null else "${item.name}: ${moveProblem(result, destination, item.name, alone = false)}"
            }
        if (problems.isEmpty()) return HttpResponse.redirect(place.href)
        val moved = names.size - problems.size
        return notices.redirect(place.href, Notice("Moved $moved of ${names.size} items to ${destination.name}.", problems))
    }

    fun deletePage(request: HttpRequest, keepAlive: () -> Unit = {}): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        val name = request.query["item"]?.takeIf(::isItemName) ?: return badItem()
        val item = storage.item(place.pathTo(name)) ?: return gone(place, name)
        return dialogPage(place, deleteDialog(listOf(item), keepAlive = keepAlive))
    }

    /**
     * Deletes the items once the form confirms how many files go. When a folder holds more files than the
     * person saw, nothing is deleted and the dialog asks again with the new count.
     */
    fun delete(request: HttpRequest, keepAlive: () -> Unit): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        val form = readForm(request) ?: return badForm()
        val names = form.all("item")
        if (names.isEmpty() || !names.all(::isItemName)) return badItem()
        val items = names.mapNotNull { storage.item(place.pathTo(it)) }
        // Already gone, for example a second click: the folder is as the person wanted.
        if (items.isEmpty()) return HttpResponse.redirect(place.href)
        val confirmed = form.single("files")?.toIntOrNull()
        val files = items.sumOf { storage.countFiles(it, onProgress = keepAlive) }
        if (confirmed == null || files > confirmed) {
            val now = if (items.size == 1) "${items.single().name} now has ${countText(files)}." else "These items now hold ${countText(files)}."
            return dialogPage(place, deleteDialog(items, error = now, keepAlive = keepAlive), 409)
        }
        var deleted = 0
        var left = 0
        val kept = mutableListOf<StorageItem>()
        for (item in items) {
            try {
                val outcome = storage.delete(item, keepAlive)
                deleted += outcome.filesDeleted
                left += outcome.filesLeft
                if (!outcome.isGone) kept += item
            } catch (e: IOException) {
                left += 1
                kept += item
            }
        }
        if (left == 0 && kept.isEmpty()) return HttpResponse.redirect(place.href)
        val single = items.singleOrNull()
        val text = when {
            single != null && !single.isFolder -> "Android didn't allow deleting ${single.name}."
            single != null && left > 0 -> "Deleted $deleted of ${deleted + left} files in ${single.name}. Android didn't allow the other $left."
            // Every file went, but Android keeps the folder itself, such as a protected one.
            single != null && deleted == 0 -> "Android didn't allow deleting ${single.name}."
            single != null -> "Deleted ${exactFiles(deleted)} in ${single.name}, but Android didn't allow deleting the folder."
            left > 0 -> "Deleted $deleted of ${deleted + left} files. Android didn't allow the other $left."
            deleted == 0 -> "Android didn't allow deleting ${joinNames(kept.map { it.name })}."
            else -> "Deleted ${exactFiles(deleted)}, but Android didn't allow deleting ${joinNames(kept.map { it.name })}."
        }
        return notices.redirect(place.href, Notice(text))
    }

    /**
     * Saves every file of a multipart upload into the folder. Each file is written to a hidden temporary
     * file and renamed into place when complete; a name that is taken is skipped, never overwritten. The
     * answer is always a 303 back to the folder (a refresh never sends the files again), with a notice
     * when any file was not saved.
     */
    fun upload(request: HttpRequest, keepAlive: () -> Unit = {}): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path)
            ?: return if (SharedStorage.isValidRelativePath(path)) {
                notices.redirect(nearestPlace(path).href, Notice("${lastName(path)} is no longer there. Nothing was uploaded."))
            } else {
                missingFolder(path)
            }
        val boundary = MultipartReader.boundaryOf(request.header("content-type"))
            ?: return HttpResponse.text(415, "Send the upload form.")
        val free = freeBytes(place.file)
        if (request.contentLength > free) {
            val need = LanPages.formatSize(request.contentLength)
            return notices.redirect(place.href, Notice("Nothing was uploaded. These files need $need; the phone has ${LanPages.formatSize(free)} free."))
        }
        val reader = MultipartReader(request.body, boundary)
        var saved = 0
        val problems = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        try {
            while (true) {
                val part = reader.nextPart() ?: break
                val name = part.filename
                // Folders the page skipped in a drop: plain fields named `skipped`, listed in the notice.
                if (part.name == SKIPPED_FIELD && name == null) {
                    if (skipped.size < MAX_SKIPPED) skipped += String(part.body.readNBytes(MAX_SKIPPED_BYTES), Charsets.UTF_8)
                    continue
                }
                // Other fields, and an empty file input, carry no file.
                if (part.name != UPLOAD_FIELD || name.isNullOrEmpty()) continue
                when (val result = storage.saveUpload(place.file, name, part.body, keepAlive)) {
                    WriteResult.Done -> saved++
                    else -> problems += "$name: ${uploadProblem(result, place, name)}"
                }
            }
        } catch (e: MultipartException) {
            // The body broke off or is not what a browser sends; files that arrived whole are kept.
            val kept = if (saved == 0) "Nothing was uploaded." else "Files that arrived in full were kept."
            return notices.redirect(place.href, Notice("The upload was cut off. $kept", problems + skippedLines(skipped)))
        }
        if (problems.isEmpty() && skipped.isEmpty()) return HttpResponse.redirect(place.href)
        val total = saved + problems.size
        val text = if (saved == 0) "No files were uploaded to ${place.name}." else "Uploaded $saved of $total files to ${place.name}."
        return notices.redirect(place.href, Notice(text, problems + skippedLines(skipped)))
    }

    private fun place(path: String): Place? {
        if (!SharedStorage.isValidRelativePath(path)) return null
        val file = storage.folder(path) ?: return null
        return Place(if (path.isEmpty()) emptyList() else path.split('/'), file)
    }

    /** The folder at [path], or the nearest folder above it that still exists (at worst the root). */
    private fun nearestPlace(path: String): Place {
        val segments = if (path.isEmpty()) emptyList() else path.split('/')
        for (size in segments.size downTo 0) {
            place(segments.take(size).joinToString("/"))?.let { return it }
        }
        return Place(emptyList(), storage.root)
    }

    private fun dialogPage(place: Place, dialog: Dialog, status: Int = 200): HttpResponse = HttpResponse.html(
        status,
        pages.filesPage(place.segments, storage.list(place.file), freeBytes(place.file), notice = null, dialog = dialog),
    )

    private fun moveDialog(place: Place, item: StorageItem, browse: Place, error: String?): Dialog.Move {
        val folders = storage.list(browse.file)?.filter { it.isFolder }?.map { entry ->
            val inside = File(browse.file, entry.name)
            val enterable = SharedStorage.isValidRelativePath(entry.name) && !isSameOrInside(inside, item)
            Dialog.MoveFolder(entry.name, enterable)
        }
        val blocked = when {
            isSameOrInside(browse.file, item) -> "A folder can't be moved into itself."
            browse.file == item.file.parentFile -> "${item.name} is already in ${place.name}."
            else -> null
        }
        return Dialog.Move(item.name, browse.segments, folders, blocked, error)
    }

    private fun deleteDialog(items: List<StorageItem>, error: String? = null, keepAlive: () -> Unit = {}): Dialog.Delete {
        val files = items.sumOf { storage.countFiles(it, onProgress = keepAlive) }
        val single = items.singleOrNull()
        val message = when {
            single != null && !single.isFolder -> "${single.name} will be deleted from the phone."
            single != null && files == 0 -> "${single.name} will be deleted from the phone."
            single != null && files == 1 -> "${single.name} and the file inside it will be deleted from the phone."
            single != null -> "${single.name} and the ${countText(files)} inside it will be deleted from the phone."
            else -> "${joinNames(items.map { it.name })} will be deleted from the phone."
        }
        return Dialog.Delete(items.map { it.name }, message, files, error = error)
    }

    /** True when [folder] is [item] itself or inside it; only a real folder can contain anything. */
    private fun isSameOrInside(folder: File, item: StorageItem): Boolean {
        if (!item.isFolder) return false
        return try {
            val itself = item.file.canonicalPath
            val path = folder.canonicalPath
            path == itself || path.startsWith(itself + File.separator)
        } catch (e: IOException) {
            true
        }
    }

    private fun exists(item: StorageItem) = storage.item(item.segments.joinToString("/")) != null

    /** The answer when the folder `?path=` names is not there: back to the nearest folder that is. */
    private fun missingFolder(path: String): HttpResponse {
        if (!SharedStorage.isValidRelativePath(path)) return badAddress()
        return notices.redirect(nearestPlace(path).href, Notice(noLongerThere(path)))
    }

    /** The item is gone, perhaps renamed, moved or deleted from another tab: back to its folder, saying so. */
    private fun gone(place: Place, name: String): HttpResponse =
        notices.redirect(place.href, Notice("$name is no longer in ${place.name}. It may have been renamed, moved or deleted."))

    private fun badItem(): HttpResponse =
        HttpResponse.html(400, pages.messagePage("This address isn't a file or folder on the phone.", "Open Storage", "/"))

    private fun badAddress(): HttpResponse =
        HttpResponse.html(400, pages.messagePage("This address isn't a folder on the phone.", "Open Storage", "/"))

    private fun badForm(): HttpResponse = HttpResponse.text(400, "The form could not be read.")

    private fun problemText(result: WriteResult, place: Place, name: String): String = when (result) {
        WriteResult.AlreadyExists -> "${place.name} already has a ${kindOf(File(place.file, name))} named $name."
        is WriteResult.BadName -> nameText(result.problem)
        WriteResult.NoSpace -> "The phone is out of space."
        WriteResult.Missing -> noLongerThere(place.segments.joinToString("/"))
        WriteResult.IntoItself -> "A folder can't be moved into itself."
        WriteResult.SameFolder -> "$name is already in ${place.name}."
        WriteResult.Failed, WriteResult.Done -> "Android didn't allow this change."
    }

    private fun moveProblem(result: WriteResult, destination: Place, name: String, alone: Boolean): String = when (result) {
        WriteResult.AlreadyExists -> if (alone) {
            "${destination.name} already has a ${kindOf(File(destination.file, name))} named $name. Nothing was moved."
        } else {
            "${destination.name} already has a ${kindOf(File(destination.file, name))} with this name."
        }
        WriteResult.SameFolder -> "$name is already in ${destination.name}."
        else -> problemText(result, destination, name)
    }

    private fun uploadProblem(result: WriteResult, place: Place, name: String): String = when (result) {
        WriteResult.AlreadyExists -> "${place.name} already has a ${kindOf(File(place.file, name))} with this name."
        WriteResult.NoSpace -> "The phone ran out of space."
        WriteResult.Failed -> "Android didn't allow saving it."
        else -> problemText(result, place, name)
    }

    private fun statusOf(result: WriteResult): Int = when (result) {
        WriteResult.AlreadyExists, WriteResult.IntoItself, WriteResult.SameFolder -> 409
        is WriteResult.BadName -> 400
        WriteResult.Missing -> 404
        WriteResult.NoSpace -> 507
        WriteResult.Failed, WriteResult.Done -> 403
    }

    companion object {
        private const val ROOT_NAME = "Storage"
        private const val UPLOAD_FIELD = "files"
        private const val SKIPPED_FIELD = "skipped"
        private const val MAX_SKIPPED = 100
        private const val MAX_SKIPPED_BYTES = 1024

        private fun skippedLines(names: List<String>): List<String> = names.map { "$it: folders can't be uploaded." }
        private const val FORM_TYPE = "application/x-www-form-urlencoded"

        /** Room for a few hundred names, so Move and Delete can take a whole selection later. */
        private const val MAX_FORM_BYTES = 64 * 1024L

        /** Space left free after an upload, so the phone keeps room to work. */
        private const val UPLOAD_RESERVE_BYTES = 16L * 1024 * 1024

        /** One name in a folder: a single part the path check accepts. */
        private fun isItemName(name: String): Boolean =
            name.isNotEmpty() && !name.contains('/') && SharedStorage.isValidRelativePath(name)

        private fun nameText(problem: NameProblem): String = when (problem) {
            NameProblem.Empty -> "Enter a name."
            NameProblem.BadCharacter -> "Names can't contain / or \\."
            NameProblem.NotAllowed -> "This name isn't allowed."
            NameProblem.TooLong -> "This name is too long for the phone."
        }

        private fun noLongerThere(path: String): String = "${lastName(path)} is no longer there."

        private fun chooseAnother(path: String): String = "${lastName(path)} is no longer there. Choose another folder."

        private fun lastName(path: String): String = path.substringAfterLast('/').ifEmpty { ROOT_NAME }

        private fun kindOf(file: File): String = if (file.isDirectory) "folder" else "file"

        /** A count that was not capped, such as the files a delete removed. */
        private fun exactFiles(files: Int): String =
            if (files == 1) "1 file" else String.format(Locale.ROOT, "%,d files", files)

        private fun countText(files: Int): String {
            val number = String.format(Locale.ROOT, "%,d", files)
            return when {
                files >= SharedStorage.MAX_COUNTED_FILES -> "more than $number files"
                files == 1 -> "1 file"
                else -> "$number files"
            }
        }

        /** "Dune.epub, Notes.pdf and The Hobbit.epub", as screen 27c names what goes. */
        private fun joinNames(names: List<String>): String =
            if (names.size <= 1) names.joinToString() else names.dropLast(1).joinToString(", ") + " and " + names.last()

        /** A url-encoded form of at most [MAX_FORM_BYTES], keeping repeated names (several items). */
        private fun readForm(request: HttpRequest): Form? {
            val contentType = request.header("content-type")?.substringBefore(';')?.trim()
            if (!contentType.equals(FORM_TYPE, ignoreCase = true) || request.contentLength > MAX_FORM_BYTES) return null
            val bytes = request.body.readNBytes(request.contentLength.toInt())
            if (bytes.size.toLong() != request.contentLength) return null
            return UrlCoding.parseFormPairs(String(bytes, Charsets.ISO_8859_1))?.let(::Form)
        }
    }

    private class Form(private val pairs: List<Pair<String, String>>) {
        /** The one value of [key]; null when it is missing or repeated. */
        fun single(key: String): String? = pairs.filter { it.first == key }.singleOrNull()?.second

        fun all(key: String): List<String> = pairs.filter { it.first == key }.map { it.second }
    }
}

/**
 * One-shot notices for the files page. The text stays on the phone; the browser only carries a random id
 * in the notice cookie, so no other page or link can make the files page say anything. A notice is shown
 * once, and only the most recent few are kept.
 */
internal class LanNotices(private val random: SecureRandom) {
    private val stored = object : LinkedHashMap<String, Notice>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Notice>?): Boolean = size > MAX_KEPT
    }

    /** A 303 to [location] that shows [notice] there once. */
    fun redirect(location: String, notice: Notice): HttpResponse {
        val id = ByteArray(ID_BYTES).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        synchronized(stored) { stored[id] = notice }
        return HttpResponse.redirect(
            location,
            "Set-Cookie" to "${LanRouter.NOTICE_COOKIE}=$PREFIX$id; Path=/; HttpOnly; SameSite=Strict",
        )
    }

    /** The notice one of the cookie [values] names, removed so it shows only once. */
    fun take(values: List<String>): Notice? = synchronized(stored) {
        values.firstNotNullOfOrNull { value -> if (value.startsWith(PREFIX)) stored.remove(value.removePrefix(PREFIX)) else null }
    }

    private companion object {
        const val PREFIX = "m."
        const val ID_BYTES = 16
        const val MAX_KEPT = 32
    }
}
