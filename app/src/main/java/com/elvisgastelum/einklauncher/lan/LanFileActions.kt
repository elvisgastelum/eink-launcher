package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.lan.http.HttpRequest
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.MultipartException
import com.elvisgastelum.einklauncher.lan.http.MultipartReader
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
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
 * Several items (screens 27a to 27c): the selection bar POSTs the ticked names to [selection], which streams
 * them as one .zip or keeps them in [LanSelections] behind a Move or Delete dialog. Move and Delete then POST
 * the names again. Every list of names is checked whole before anything changes: at most
 * [MAX_SELECTED_ITEMS] names in a form of at most [MAX_FORM_BYTES], each one name in the folder, each
 * counted once. One item that fails never stops the others, and the notice says which ones failed.
 *
 * [maxCountedFiles] caps how many files the Delete dialog counts for a whole list, so a big selection never
 * walks more than one big folder would.
 */
internal class LanFileActions(
    private val storage: SharedStorage,
    private val pages: LanPages,
    private val notices: LanNotices,
    private val selections: LanSelections,
    private val maxCountedFiles: Int = SharedStorage.MAX_COUNTED_FILES,
) {
    init {
        require(maxCountedFiles > 0) { "maxCountedFiles must be positive" }
    }

    /** A folder inside shared storage: [segments] from the root, [file] canonical. */
    private class Place(val segments: List<String>, val file: File) {
        val name: String get() = segments.lastOrNull() ?: ROOT_NAME
        val href: String get() = LanPages.folderHref(segments)

        /** The folder as a `?path=` value. */
        val path: String get() = segments.joinToString("/")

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

    /**
     * The Move dialog: `?path=` is the folder it browses, `from` the folder the item is in. The item is
     * `item`, one name, or `sel`, a selection kept by [selection].
     */
    fun movePage(request: HttpRequest, keepAlive: () -> Unit = {}): HttpResponse {
        val fromPath = request.query["from"].orEmpty()
        val place = place(fromPath) ?: return missingFolder(fromPath)
        val picked = when (val found = picked(request, place)) {
            is Picked.Response -> return found.response
            is Picked.Items -> found
        }
        val browsePath = request.query["path"].orEmpty()
        if (!SharedStorage.isValidRelativePath(browsePath)) return badAddress()
        val browse = place(browsePath)
        val dialog = if (browse != null) {
            moveDialog(place, picked.items, browse, error = null, picked.selection, keepAlive)
        } else {
            moveDialog(place, picked.items, nearestPlace(browsePath), chooseAnother(browsePath), picked.selection, keepAlive)
        }
        return dialogPage(place, dialog, selected = picked.selected)
    }

    /** Moves the items into `to`; [keepAlive] runs after each one, as a big folder can take a while. */
    fun move(request: HttpRequest, keepAlive: () -> Unit = {}): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        if (request.contentLength > MAX_FORM_BYTES) return tooLarge(place)
        val form = readForm(request) ?: return badForm()
        val names = itemNames(form) ?: return badItem()
        if (names.isEmpty()) return badItem()
        if (names.size > MAX_SELECTED_ITEMS) return tooMany(place)
        val toPath = form.single("to") ?: return badForm()
        if (!SharedStorage.isValidRelativePath(toPath)) return badAddress()
        val items = names.mapNotNull { storage.item(place.pathTo(it)) }
        // Nothing left to move: a repeated POST after it worked, or someone else moved it.
        if (items.isEmpty()) return gone(place, names.first())
        val destination = place(toPath)
        if (names.size == 1) {
            val item = items.single()
            if (destination == null) {
                return dialogPage(place, moveDialog(place, listOf(item), nearestPlace(toPath), chooseAnother(toPath)), 409)
            }
            return when (val result = storage.move(item, destination.file).also { keepAlive() }) {
                WriteResult.Done -> HttpResponse.redirect(place.href)
                WriteResult.Missing -> if (exists(item)) {
                    dialogPage(place, moveDialog(place, listOf(item), nearestPlace(toPath), chooseAnother(toPath)), 409)
                } else {
                    gone(place, item.name)
                }
                else -> dialogPage(place, moveDialog(place, listOf(item), destination, moveProblem(result, destination, item.name, alone = true)), statusOf(result))
            }
        }
        if (destination == null) return notices.redirect(place.href, Notice("${lastName(toPath)} is no longer there. Nothing was moved."))
        val problems = names.filter { name -> items.none { it.name == name } }.map { "$it: no longer in ${place.name}." } +
            items.mapNotNull { item ->
                val result = storage.move(item, destination.file)
                keepAlive()
                if (result == WriteResult.Done) null else "${item.name}: ${moveProblem(result, destination, item.name, alone = false)}"
            }
        if (problems.isEmpty()) return HttpResponse.redirect(place.href)
        val moved = names.size - problems.size
        return notices.redirect(place.href, Notice("Moved $moved of ${names.size} items to ${destination.name}.", problems))
    }

    /** The Delete dialog for `item`, one name in the folder, or `sel`, a selection kept by [selection]. */
    fun deletePage(request: HttpRequest, keepAlive: () -> Unit = {}): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        val picked = when (val found = picked(request, place)) {
            is Picked.Response -> return found.response
            is Picked.Items -> found
        }
        val counts = countEach(picked.items, keepAlive)
        return dialogPage(place, deleteDialog(picked.items, counts, selection = picked.selection), selected = picked.selected)
    }

    /**
     * Deletes the items once the form confirms how many files each one holds: one `files` per `item`, in the
     * same order, as the dialog showed them. When any item now holds more files than it showed, or its count
     * is missing, nothing is deleted and the dialog asks again with the new counts.
     */
    fun delete(request: HttpRequest, keepAlive: () -> Unit): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        if (request.contentLength > MAX_FORM_BYTES) return tooLarge(place)
        val form = readForm(request) ?: return badForm()
        val names = itemNames(form) ?: return badItem()
        if (names.isEmpty()) return badItem()
        if (names.size > MAX_SELECTED_ITEMS) return tooMany(place)
        val items = names.mapNotNull { storage.item(place.pathTo(it)) }
        // Already gone, for example a second click: the folder is as the person wanted.
        if (items.isEmpty()) return HttpResponse.redirect(place.href)
        val shown = shownCounts(form)
        val counts = countEach(items, keepAlive)
        // Each item on its own: a total could stay the same while one folder shrinks and another grows.
        val grew = items.indices.filter { !counts[it].isWithin(shown[items[it].name]) }
        if (grew.isNotEmpty()) {
            val now = grew.singleOrNull()?.let { "${items[it].name} now has ${counts[it].text}." }
                ?: "These items now hold ${Count.total(counts).text}."
            // Asked again for a selection: its Cancel still goes back to the same items ticked.
            val selection = form.single("sel")?.takeIf { selections.get(it, place.path) != null }
            val selected = if (selection == null) emptyList() else items.map { it.name }
            return dialogPage(place, deleteDialog(items, counts, error = now, selection = selection), 409, selected)
        }
        var deleted = 0
        var left = 0
        val kept = mutableListOf<StorageItem>()
        // One line per item Android kept, so a selection's notice says which ones stayed.
        val problems = mutableListOf<String>()
        for (item in items) {
            try {
                val outcome = storage.delete(item, keepAlive)
                deleted += outcome.filesDeleted
                left += outcome.filesLeft
                if (!outcome.isGone) {
                    kept += item
                    problems += keptText(item, outcome.filesLeft)
                }
            } catch (e: IOException) {
                left += 1
                kept += item
                problems += keptText(item, filesLeft = 0)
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
        return notices.redirect(place.href, Notice(text, if (single != null) emptyList() else problems))
    }

    /**
     * The selection bar's POST: `item` names in the folder and `do`, which is `zip` (answered with the .zip
     * itself), `move` or `delete` (answered with a 303 to that dialog for the kept selection). Changes nothing.
     */
    fun selection(request: HttpRequest, keepAlive: () -> Unit): HttpResponse {
        val path = request.query["path"].orEmpty()
        val place = place(path) ?: return missingFolder(path)
        if (request.contentLength > MAX_FORM_BYTES) return tooLarge(place)
        val form = readForm(request) ?: return badForm()
        val names = itemNames(form) ?: return badItem()
        if (names.size > MAX_SELECTED_ITEMS) return tooMany(place)
        val action = form.single("do")
        if (action !in SELECTION_ACTIONS) return badForm()
        // The Delete dialog's confirm sends these names again with one count each, and must fit the same limit.
        if (action == "delete" && request.contentLength + names.size * COUNT_FIELD_BYTES + DELETE_FORM_EXTRA_BYTES > MAX_FORM_BYTES) {
            return tooLarge(place)
        }
        if (names.isEmpty()) return notices.redirect(place.href, Notice("Nothing was selected."))
        return when (action) {
            "zip" -> zip(place, names, keepAlive)
            "move" -> HttpResponse.redirect(LanPages.moveSelectionHref(place.segments, place.segments, selections.put(place.path, names)))
            else -> HttpResponse.redirect(LanPages.deleteSelectionHref(place.segments, selections.put(place.path, names)))
        }
    }

    /** The names a selection id keeps for the folder [segments], to show them ticked again; empty for any other id. */
    fun selectedIn(segments: List<String>, selection: String?): List<String> =
        selection?.let { selections.get(it, segments.joinToString("/")) }.orEmpty()

    /**
     * The items of [names] that are still there, as one .zip named after the folder. Items that are gone are
     * left out and named in a notice for the next page; with none left, nothing is sent.
     */
    private fun zip(place: Place, names: List<String>, keepAlive: () -> Unit): HttpResponse {
        val found = names.mapNotNull { storage.item(place.pathTo(it)) }
        // A link (never followed) or another special file would be left out of the archive anyway.
        val (items, special) = found.partition { it.isFolder || Files.isRegularFile(it.file.toPath(), LinkOption.NOFOLLOW_LINKS) }
        val foundNames = found.mapTo(HashSet()) { it.name }
        val problems = names.filter { it !in foundNames }.map { "$it: no longer in ${place.name}." } +
            special.map { "${it.name}: only files and folders can be downloaded." }
        if (items.isEmpty()) {
            val notice = if (special.isEmpty()) {
                Notice("Nothing was downloaded. The selected items are no longer in ${place.name}.")
            } else {
                Notice("Nothing was downloaded.", problems)
            }
            return notices.redirect(place.href, notice)
        }
        val count = if (items.size == 1) "1 item" else "${items.size} items"
        val headers = mutableListOf(
            "Content-Type" to "application/zip",
            "Content-Disposition" to LanRouter.contentDisposition("${place.name} ($count).zip"),
        )
        if (problems.isNotEmpty()) headers += notices.cookie(Notice("Downloaded ${items.size} of ${names.size} items as a .zip.", problems))
        return HttpResponse(200, headers, HttpResponse.Body.Stream { out -> storage.writeZip(items, out, keepAlive) })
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

    /** [selected] are names to show ticked behind the dialog, when it is for a selection. */
    private fun dialogPage(place: Place, dialog: Dialog, status: Int = 200, selected: List<String> = emptyList()): HttpResponse =
        HttpResponse.html(
            status,
            pages.filesPage(place.segments, storage.list(place.file), freeBytes(place.file), notice = null, dialog = dialog, selected = selected),
        )

    /** The items a dialog is for, or the answer when there are none to show it for. */
    private sealed interface Picked {
        /** [selection] is the id when the items come from a kept selection. */
        class Items(val items: List<StorageItem>, val selection: String?) : Picked {
            val selected: List<String> get() = if (selection == null) emptyList() else items.map { it.name }
        }

        class Response(val response: HttpResponse) : Picked
    }

    /**
     * The items a dialog's address names in [place]: `sel`, a selection kept for this folder, whose items that
     * are gone are left out; or else `item`, one name.
     */
    private fun picked(request: HttpRequest, place: Place): Picked {
        val selection = request.query["sel"]
        if (selection != null) {
            val names = selections.get(selection, place.path) ?: return Picked.Response(selectionGone(place))
            val items = names.mapNotNull { storage.item(place.pathTo(it)) }
            if (items.isEmpty()) {
                val text = "The selected items are no longer in ${place.name}. They may have been renamed, moved or deleted."
                return Picked.Response(if (names.size == 1) gone(place, names.single()) else notices.redirect(place.href, Notice(text)))
            }
            return Picked.Items(items, selection)
        }
        val name = request.query["item"]?.takeIf(::isItemName) ?: return Picked.Response(badItem())
        val item = storage.item(place.pathTo(name)) ?: return Picked.Response(gone(place, name))
        return Picked.Items(listOf(item), selection = null)
    }

    /**
     * Moving [items] of [place]: "Move here" is off inside any of them and in [place] itself. [keepAlive]
     * runs while a folder with many folders is listed.
     */
    private fun moveDialog(
        place: Place,
        items: List<StorageItem>,
        browse: Place,
        error: String?,
        selection: String? = null,
        keepAlive: () -> Unit = {},
    ): Dialog.Move {
        val insideItems = insideCheck(items)
        var listed = 0
        val folders = storage.list(browse.file)?.filter { it.isFolder }?.map { entry ->
            if (++listed % PROGRESS_EVERY_FOLDERS == 0) keepAlive()
            val enterable = SharedStorage.isValidRelativePath(entry.name) && !insideItems(File(browse.file, entry.name))
            Dialog.MoveFolder(entry.name, enterable)
        }
        val single = items.singleOrNull()
        val blocked = when {
            insideItems(browse.file) -> "A folder can't be moved into itself."
            browse.file != place.file -> null
            single != null -> "${single.name} is already in ${place.name}."
            else -> "These items are already in ${place.name}."
        }
        return Dialog.Move(items.map { it.name }, browse.segments, folders, blocked, error, selection)
    }

    /**
     * Deleting [items], with [counts] from [countEach]: names what goes and how many files the folders hold.
     * Each item's count goes back with the confirm, so the delete can tell which item changed. A long
     * selection names the first few and counts the rest.
     */
    private fun deleteDialog(
        items: List<StorageItem>,
        counts: List<Count>,
        error: String? = null,
        selection: String? = null,
    ): Dialog.Delete {
        val single = items.singleOrNull()
        val message = if (single != null) {
            val count = counts.single()
            when {
                !single.isFolder || count.files == 0 -> "${single.name} will be deleted from the phone."
                count.complete && count.files == 1 -> "${single.name} and the file inside it will be deleted from the phone."
                else -> "${single.name} and the ${count.text} inside it will be deleted from the phone."
            }
        } else {
            val folders = items.filter { it.isFolder }
            val inFolders = Count.total(items.indices.filter { items[it].isFolder }.map { counts[it] })
            val named = namesText(items.map { it.name })
            val where = if (folders.size == 1) folders.single().name else "the ${folders.size} folders"
            when {
                inFolders.files == 0 -> "$named will be deleted from the phone."
                // Counting stopped at the cap, so the folders' count is only a lower bound.
                !inFolders.complete ->
                    "$named will be deleted from the phone, with more than ${String.format(Locale.ROOT, "%,d", inFolders.files)} files inside $where."
                inFolders.files == 1 -> "$named will be deleted from the phone, with the file inside $where."
                else -> "$named will be deleted from the phone, with the ${inFolders.text} inside $where."
            }
        }
        return Dialog.Delete(items.map { it.name }, message, counts.map { it.token }, error = error, selection = selection)
    }

    /** A selection that is no longer kept (too old, or for another folder): back to the folder to select again. */
    private fun selectionGone(place: Place): HttpResponse =
        notices.redirect(place.href, Notice("The selection is no longer there. Select the items again."))

    private fun tooMany(place: Place): HttpResponse = notices.redirect(
        place.href,
        Notice("Too many items selected. Select up to ${String.format(Locale.ROOT, "%,d", MAX_SELECTED_ITEMS)} at a time. Nothing changed."),
    )

    /** A form over [MAX_FORM_BYTES]: long names, such as ones in Chinese, fill it well before [MAX_SELECTED_ITEMS]. */
    private fun tooLarge(place: Place): HttpResponse = notices.redirect(
        place.href,
        Notice("The selected names are too long to send at once. Select fewer items. Nothing changed."),
    )

    /**
     * A check that a folder is one of the folders in [items] or inside one; only a real folder can contain
     * anything. Each real path is looked up once, as a selection can hold many folders. A path that can't be
     * read counts as inside, so "Move here" is never wrongly on.
     */
    private fun insideCheck(items: List<StorageItem>): (File) -> Boolean {
        val roots = items.filter { it.isFolder }.map { canonicalPath(it.file) }
        if (roots.isEmpty()) return { false }
        return { folder ->
            val path = canonicalPath(folder)
            path == null || roots.any { root -> root == null || path == root || path.startsWith(root + File.separator) }
        }
    }

    private fun canonicalPath(file: File): String? = try {
        file.canonicalPath
    } catch (e: IOException) {
        null
    }

    /**
     * The files in each of [items], as [SharedStorage.countFiles] counts them, with one cap for the whole
     * list: once [maxCountedFiles] are counted, counting stops and the rest are not known, so a big selection
     * never walks more than one big folder would. A file is one file and uses none of the cap. The dialog and
     * the delete count the same way.
     */
    private fun countEach(items: List<StorageItem>, keepAlive: () -> Unit): List<Count> {
        var left = maxCountedFiles
        return items.map { item ->
            when {
                !item.isFolder -> Count(1, complete = true)
                left <= 0 -> Count(0, complete = false)
                else -> {
                    val limit = left
                    val files = storage.countFiles(item, limit = limit, onProgress = keepAlive)
                    left -= files
                    // Counted up to the limit: there may be more.
                    Count(files, complete = files < limit)
                }
            }
        }
    }

    /**
     * The files in one item: [files] counted, and [complete] false when counting stopped at the cap, so
     * [files] is only a lower bound.
     */
    private class Count(val files: Int, val complete: Boolean) {
        /** As the Delete dialog sends it back: the number, with `+` when it is only a lower bound. */
        val token: String get() = if (complete) files.toString() else "$files+"

        /** "3 files", or "more than 100,000 files" when counting stopped at the cap. */
        val text: String get() = if (complete) exactFiles(files) else String.format(Locale.ROOT, "more than %,d files", files)

        /**
         * True when this count, made when the delete is confirmed, is no more than [shown], the token the
         * dialog showed for the item. A count that stopped at the cap is not known, so it is within only a
         * count shown the same way: the person then confirmed "more than", and asking again could never end.
         */
        fun isWithin(shown: String?): Boolean {
            if (shown == null) return false
            if (shown.endsWith("+")) return shown.dropLast(1).toIntOrNull()?.let { it >= 0 } == true
            val confirmed = shown.toIntOrNull() ?: return false
            return complete && files <= confirmed
        }

        companion object {
            fun total(counts: List<Count>) = Count(counts.sumOf { it.files }, counts.all { it.complete })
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
        HttpResponse.html(400, pages.messagePage("This address isn't a file or folder on the phone.", "Open Storage", LanPages.folderHref(emptyList())))

    private fun badAddress(): HttpResponse =
        HttpResponse.html(400, pages.messagePage("This address isn't a folder on the phone.", "Open Storage", LanPages.folderHref(emptyList())))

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

        /**
         * The largest form any route reads: room for [MAX_SELECTED_ITEMS] names of usual length plus a Move's
         * destination. A bigger form is refused before its body is read.
         */
        private const val MAX_FORM_BYTES = 128 * 1024L

        /** The most one `files` field adds to the Delete confirm: `&files=100000%2B`. */
        private val COUNT_FIELD_BYTES = "&files=${SharedStorage.MAX_COUNTED_FILES}%2B".length

        /** Room for the rest the Delete confirm adds to the selection's names, such as `&sel=` and its id. */
        private const val DELETE_FORM_EXTRA_BYTES = 64

        /** The most items one selection, Move or Delete may name. */
        private const val MAX_SELECTED_ITEMS = 1000

        /** What the selection bar's buttons send as `do`. */
        private val SELECTION_ACTIONS = setOf("zip", "move", "delete")

        /** How often the Move dialog says it is still working while it lists folders. */
        private const val PROGRESS_EVERY_FOLDERS = 256

        /** How many names a Delete dialog lists before it counts the rest. */
        private const val MAX_NAMED = 5

        /** Space left free after an upload, so the phone keeps room to work. */
        private const val UPLOAD_RESERVE_BYTES = 16L * 1024 * 1024

        /** One name in a folder: a single part the path check accepts. */
        private fun isItemName(name: String): Boolean =
            name.isNotEmpty() && !name.contains('/') && SharedStorage.isValidRelativePath(name)

        /**
         * The form's `item` values, each once in the order sent, or null when any is not one name in the
         * folder: a single bad name refuses the whole list, so nothing changes.
         */
        private fun itemNames(form: Form): List<String>? {
            val names = form.all("item")
            return if (names.all(::isItemName)) names.distinct() else null
        }

        /**
         * The count the Delete dialog showed for each name: the n-th `files` is for the n-th `item`, the first
         * one for a name sent twice. Empty when there is not one count per name, such as a dialog from before
         * counts were sent per item, so every item is asked about again.
         */
        private fun shownCounts(form: Form): Map<String, String> {
            val names = form.all("item")
            val counts = form.all("files")
            if (names.size != counts.size) return emptyMap()
            val shown = LinkedHashMap<String, String>()
            names.zip(counts).forEach { (name, count) -> shown.putIfAbsent(name, count) }
            return shown
        }

        /** Why Android kept [item], for the line under a selection's delete notice. */
        private fun keptText(item: StorageItem, filesLeft: Int): String = when {
            !item.isFolder -> "${item.name}: Android didn't allow deleting it."
            filesLeft > 0 -> "${item.name}: Android didn't allow deleting ${exactFiles(filesLeft)} inside it."
            else -> "${item.name}: Android didn't allow deleting the folder."
        }

        /** Every name up to [MAX_NAMED]; past that the first few and how many more, never "1 more". */
        private fun namesText(names: List<String>): String {
            if (names.size <= MAX_NAMED) return joinNames(names)
            val shown = MAX_NAMED - 1
            return names.take(shown).joinToString(", ") + " and ${names.size - shown} more items"
        }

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

        /** "Dune.epub, Notes.pdf and The Hobbit.epub", as screen 27c names what goes. */
        private fun joinNames(names: List<String>): String =
            if (names.size <= 1) names.joinToString() else names.dropLast(1).joinToString(", ") + " and " + names.last()

        /** A url-encoded form of at most [MAX_FORM_BYTES], keeping repeated names (several items). The Tasks routes use it too. */
        internal fun readForm(request: HttpRequest): Form? {
            val contentType = request.header("content-type")?.substringBefore(';')?.trim()
            if (!contentType.equals(FORM_TYPE, ignoreCase = true) || request.contentLength > MAX_FORM_BYTES) return null
            val bytes = request.body.readNBytes(request.contentLength.toInt())
            if (bytes.size.toLong() != request.contentLength) return null
            return UrlCoding.parseFormPairs(String(bytes, Charsets.ISO_8859_1))?.let(::Form)
        }
    }

    internal class Form(private val pairs: List<Pair<String, String>>) {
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
    fun redirect(location: String, notice: Notice): HttpResponse = HttpResponse.redirect(location, cookie(notice))

    /** The Set-Cookie header that shows [notice] once on the next files page, for an answer that is not a page. */
    fun cookie(notice: Notice): Pair<String, String> {
        val id = ByteArray(ID_BYTES).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        synchronized(stored) { stored[id] = notice }
        return "Set-Cookie" to "${LanRouter.NOTICE_COOKIE}=$PREFIX$id; Path=/; HttpOnly; SameSite=Strict"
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
