package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import kotlin.math.roundToLong

/** A message shown once at the top of the files page, such as the outcome of an upload. */
data class Notice(val text: String, val details: List<String> = emptyList())

/** A dialog drawn over the dimmed folder list (screens 27b and 27c). [error] says why a try was refused. */
sealed interface Dialog {
    val error: String?

    /** New folder; [name] is what was typed. */
    data class NewFolder(val name: String = "", override val error: String? = null) : Dialog

    /** Rename [item], a name in the folder; [name] is what was typed (the current name at first). */
    data class Rename(val item: String, val name: String = item, override val error: String? = null) : Dialog

    /**
     * Move [items], names in the folder the page shows, into the folder [browse] (names from the root).
     * [folders] are the folders in [browse], or null when Android does not let the app read it. [blocked]
     * says why "Move here" is off in this folder, if it is. [selection] is the id of a kept selection the
     * items come from, which the dialog's links and Cancel carry; null for one item from its row menu.
     */
    data class Move(
        val items: List<String>,
        val browse: List<String>,
        val folders: List<MoveFolder>?,
        val blocked: String? = null,
        override val error: String? = null,
        val selection: String? = null,
    ) : Dialog

    /** A folder to browse into while moving; [enterable] is false for the item itself. */
    data class MoveFolder(val name: String, val enterable: Boolean)

    /**
     * Delete [items], names in the folder. [message] says what goes, such as "Calibre and the 52 files
     * inside it will be deleted from the phone."; [files] holds one count per item, in the same order, that
     * the delete is confirmed for, such as "52", or "100000+" when counting stopped there. [selection] is the
     * id of a kept selection the items come from, for Cancel.
     */
    data class Delete(
        val items: List<String>,
        val message: String,
        val files: List<String>,
        val title: String? = null,
        override val error: String? = null,
        val selection: String? = null,
    ) : Dialog {
        init {
            require(files.size == items.size) { "One count per item" }
        }
    }
}

/**
 * Every page of the LAN site, as plain HTML and CSS in the black-and-white style of the approved design
 * (screens 26, 27, 27b, 27c and 30 in `docs/design/redesign/`): the PIN page, the hub at `/` that opens
 * Files or Tasks, the file pages at `/files`, and the Tasks pages at `/tasks` ([LanTaskPages]). The file and
 * Tasks pages start with a top line whose [title] links back to the hub.
 * There are three scripts, all inline and
 * named by hash in the Content-Security-Policy: the PIN page's auto-submit, the files page's upload,
 * drop and menu helpers ([LanAssets.FILES_SCRIPT]), and a Development project's drag and drop
 * ([LanAssets.BOARD_SCRIPT]). Every action also works without the files and board scripts.
 *
 * Every name from the phone goes through [escape], and every path in a link through the `…Href` helpers.
 * Dialogs are their own GET pages (`/new-folder`, `/rename`, `/move`, `/delete`) that show the folder
 * dimmed and inert behind a form; the form POSTs to the same address with `?path=` naming the folder.
 *
 * Each row has a checkbox in the `selection` form (screen 27a). Ticking one swaps the toolbar for the
 * selection bar, whose Download .zip, Move and Delete buttons POST the ticked names to `/selection`; CSS
 * does the swap even without the files script, which adds the count, the header's select-all box and Clear
 * without a reload.
 *
 * [clock] gives the phone's time zone and the current year for file dates.
 */
class LanPages(private val title: String, private val clock: Clock) {
    private val taskPages = LanTaskPages(title)

    /**
     * Allows only this module's own style and scripts, by hash; nothing loads from anywhere else. Five styles: every
     * page's, the Tasks pages', which add [LanAssets.TASKS_STYLE] so the other pages stay as they were, and a Habit
     * tracker's and a Development project's, which add [LanAssets.HABITS_STYLE] and [LanAssets.BOARD_STYLE] to the Tasks
     * pages' so they stay as they were too; its Epics and Stats add [LanEpicPages.STYLE] to the board's.
     */
    val contentSecurityPolicy: String =
        "default-src 'none'; style-src ${sha256(PAGE_STYLE)} ${sha256(TASKS_PAGE_STYLE)} ${sha256(HABITS_PAGE_STYLE)} ${sha256(BOARD_PAGE_STYLE)} ${sha256(EPICS_PAGE_STYLE)}; " +
            "script-src ${sha256(PIN_SCRIPT)} ${sha256(LanAssets.FILES_SCRIPT)} ${sha256(LanAssets.BOARD_SCRIPT)}; " +
            "img-src 'none'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"

    /**
     * Screen 26: the PIN form. [next] is where a right PIN leads (already checked to stay on this site);
     * [notice] is the message after a failed try, if any.
     */
    fun pinPage(next: String, notice: String?): String {
        val described = if (notice != null) "pin-msg pin-hint" else "pin-hint"
        val invalid = if (notice != null) """ aria-invalid="true"""" else ""
        val message = notice?.let { """<p class="msg" id="pin-msg" role="alert">${escape(it)}</p>""" }.orEmpty()
        return layout(
            pageTitle = escape(title),
            body = """
<main class="pin">
<h1>${escape(title)}</h1>
<form id="pin-form" method="post" action="/signin">
<label class="sub" for="pin">Enter the PIN shown on the phone.</label>
<input type="hidden" name="next" value="${escape(next)}">
<input class="pinbox" id="pin" name="pin" type="text" inputmode="numeric" autocomplete="off" autocapitalize="off" spellcheck="false" autofocus required aria-describedby="$described"$invalid>
$message
<button class="btn filled" id="pin-open" type="submit">Open</button>
</form>
<p class="hint" id="pin-hint">Opens on its own after the 6th digit.</p>
</main>
<script>$PIN_SCRIPT</script>""",
        )
    }

    /**
     * Screen 30: the hub the PIN opens, with Files and Tasks. [freeBytes] is the free space of shared storage,
     * if known; [tasks] are the phone's open-task counts, the ones home shows, or null when they could not be read.
     */
    fun hubPage(freeBytes: Long?, tasks: TaskCounts?): String {
        val storage = freeBytes?.let { "$ROOT_NAME · ${formatSize(it)} free" } ?: ROOT_NAME
        val tasksLine = tasks?.let(::hubLine)
        return layout(
            pageTitle = escape(title),
            body = """
<main class="hub">
<h1>${escape(title)}</h1>
<p class="sub">Choose what to work on.</p>
<nav class="choices" aria-label="${escape(title)}">
${choice("Files", FILES_PATH, storage)}
${choice("Tasks", TASKS_PATH, tasksLine)}
</nav>
</main>""",
        )
    }

    /**
     * Screens 31 to 31e: one project's tasks as a list that matches the phone ([LanTaskPages]), with [dialog] drawn
     * over it when one is open. A Development project's board takes its script along, except behind a dialog.
     */
    internal fun tasksPage(view: TasksView, dialog: TasksDialog? = null): String {
        val draggable = view.board?.mode == BoardMode.BOARD && dialog == null
        val script = if (draggable) "\n<script>${LanAssets.BOARD_SCRIPT}</script>" else ""
        return layout(
            pageTitle = "Tasks · ${escape(title)}",
            body = taskPages.body(view, dialog) + script,
            style = when (view.board?.mode) {
                null -> TASKS_PAGE_STYLE
                BoardMode.EPICS, BoardMode.STATS -> EPICS_PAGE_STYLE
                else -> BOARD_PAGE_STYLE
            },
        )
    }

    /** A Habit tracker's page: its habits' year, this month or the list ([LanHabitPages]). */
    internal fun habitsPage(view: HabitsView): String =
        layout(pageTitle = "Tasks · ${escape(title)}", body = taskPages.habitsBody(view), style = HABITS_PAGE_STYLE)

    /**
     * Screen 27: one folder. [segments] are the folder's names from the root; [entries] are its rows in
     * order, or null when Android does not let the app read it, such as `Android/data` ([SharedStorage.list]);
     * such a folder offers no New folder or Upload files. [freeBytes] is how much an upload may
     * hold, for the page's own check before sending; [notice] is shown once at the top; [dialog], when set,
     * is drawn over the list, which is then dimmed and inert. [selected] are names shown ticked, such as a
     * selection behind its dialog or after its Cancel.
     */
    fun filesPage(
        segments: List<String>,
        entries: List<StorageEntry>?,
        freeBytes: Long? = null,
        notice: Notice? = null,
        dialog: Dialog? = null,
        selected: Collection<String> = emptyList(),
    ): String {
        val folderName = escape(segments.lastOrNull() ?: ROOT_NAME)
        val selectable = entries.orEmpty().filter { SharedStorage.isValidRelativePath(it.name) }
        val chosen = selected.toSet()
        val ticked = selectable.count { it.name in chosen }
        val content = when {
            entries == null -> """<p class="empty">Android doesn't let apps read this folder.</p>"""
            entries.isEmpty() -> """<p class="empty">This folder is empty.</p>"""
            else -> """<form id="selection" method="post" action="${escape(actionHref("/selection", segments))}"></form>""" +
                "\n<table class=\"files\">\n<thead><tr><th class=\"c\">" +
                """<input class="cb" type="checkbox" id="select-all" aria-label="Select everything in $folderName" hidden>""" +
                """</th><th colspan="4"><span class="vh">Name, size, date and actions</span></th></tr></thead>""" +
                entries.joinToString("\n", prefix = "\n<tbody>\n", postfix = "\n</tbody>\n</table>") { row(segments, it, it.name in chosen) }
        }
        // On a live page the ticked boxes themselves bring up the bar (CSS `:has()`, and the script), so it goes
        // away once they are unticked; only a page behind a dialog is marked by the server.
        val classes = listOfNotNull("files-page", if (dialog != null) "dim" else null, if (dialog != null && ticked > 0) "selecting" else null)
        val inert = if (dialog != null) " inert" else ""
        val bar = if (selectable.isEmpty()) "" else selectionBar(segments, ticked)
        // Android refuses writes where it refuses reads, so a folder it keeps to itself offers nothing to add.
        val tools = if (entries == null) "" else """<div class="tools">${toolbar(segments, freeBytes)}</div>"""
        val drop = if (entries == null) "" else """<div class="drop" id="drop" hidden>Drop files to upload to $folderName</div>"""
        return layout(
            // The tab names the Files page at the root of storage, and the folder below it.
            pageTitle = "${if (segments.isEmpty()) "Files" else folderName} · ${escape(title)}",
            body = """
<main class="${classes.joinToString(" ")}" id="files"$inert>
${topLine("Files")}
<header class="bar">
<nav class="trail" aria-label="Folder">${trail(segments) { folderHref(it) }}</nav>
$tools$bar
</header>
<p class="msg" id="upload-msg" role="status" hidden></p>
${notice?.let(::noticeBlock).orEmpty()}
$content
$drop
</main>
${dialog?.let { dialogBlock(segments, it) }.orEmpty()}
<script>${LanAssets.FILES_SCRIPT}</script>""",
        )
    }

    /**
     * A short page with one message and one way on, such as "Folder not found." with "Open Books", or no way
     * on when there is nowhere left to go (sharing stopped).
     */
    fun messagePage(message: String, linkLabel: String? = null, linkHref: String? = null): String {
        val link = if (linkLabel != null && linkHref != null) {
            """<a class="btn filled" href="${escape(linkHref)}">${escape(linkLabel)}</a>"""
        } else {
            ""
        }
        return layout(
            pageTitle = escape(title),
            body = """
<main class="pin">
<h1>${escape(title)}</h1>
<p class="sub">${escape(message)}</p>
$link
</main>""",
        )
    }

    /** "Dec 9" in the phone's time zone, with the year added when it is not this year. */
    fun formatDate(millis: Long): String {
        val date = Instant.ofEpochMilli(millis).atZone(clock.zone).toLocalDate()
        val format = if (date.year == LocalDate.now(clock).year) SAME_YEAR else OTHER_YEAR
        return date.format(format)
    }

    /** The line the file and Tasks pages start with: the site's name, back to the hub, then [page]. */
    private fun topLine(page: String): String =
        """<nav class="hubline" aria-label="Site">""" +
            """<span><a href="$HUB_PATH">${escape(title)}</a> › ${escape(page)}</span></nav>"""

    /** One of the hub's two choices: its name, and under it a grey [line] when there is one. */
    private fun choice(name: String, href: String, line: String?): String {
        val detail = line?.let { "<span>${escape(it)}</span>" }.orEmpty()
        return """<a class="choice" href="$href"><b>$name</b>$detail</a>"""
    }

    /**
     * "6 open · 2 today": every open task, then the ones due today or overdue, as home counts them (E). Today is
     * left out when nothing is due, as home leaves its count out; "Nothing to do." with no open tasks (D).
     */
    private fun hubTasksLine(counts: TaskCounts): String = when {
        counts.all <= 0 -> "Nothing to do."
        counts.today <= 0 -> "${counts.all} open"
        else -> "${counts.all} open · ${counts.today} today"
    }

    /**
     * [hubTasksLine] with the habits left today after it: "6 open · 2 today · 2 habits left", "6 open · 1 habit left".
     * With no habits left it is exactly [hubTasksLine]; with habits left and no open task only the habits, never
     * "Nothing to do.".
     */
    private fun hubLine(counts: TaskCounts): String {
        val habits = when {
            counts.habitsLeft <= 0 -> return hubTasksLine(counts)
            counts.habitsLeft == 1 -> "1 habit left"
            else -> "${counts.habitsLeft} habits left"
        }
        return if (counts.all <= 0) habits else "${hubTasksLine(counts)} · $habits"
    }

    /** "Storage / Books / Calibre": every parent is a link made by [href], the last name is underlined text. */
    private fun trail(segments: List<String>, href: (List<String>) -> String): String {
        val names = listOf(ROOT_NAME) + segments
        return names.indices.joinToString(" / ") { i ->
            val name = escape(names[i])
            if (i == names.lastIndex) {
                """<span aria-current="page">$name</span>"""
            } else {
                """<a href="${escape(href(segments.take(i)))}">$name</a>"""
            }
        }
    }

    /** New folder and Upload files. The upload form works without script through its Send button. */
    private fun toolbar(segments: List<String>, freeBytes: Long?): String {
        val free = freeBytes?.let { """ data-free="$it"""" }.orEmpty()
        return """<a class="btn plain" id="new-folder" href="${escape(newFolderHref(segments))}">New folder</a>""" +
            """<form id="upload" method="post" action="${escape(actionHref("/upload", segments))}" enctype="multipart/form-data"$free>""" +
            """<label class="btn filled" id="upload-label"><span id="upload-text">Upload files</span>""" +
            """<input class="vh" id="upload-files" type="file" name="files" multiple></label>""" +
            """<noscript><button class="btn plain" type="submit">Send</button></noscript></form>"""
    }

    /**
     * Screen 27a: "N selected", then Download .zip, Move and Delete, which send the `selection` form, and
     * Clear, a plain link back to the folder that the files script turns into unticking in place. With
     * nothing ticked yet the count says only "Selected" until the script fills in the number.
     */
    private fun selectionBar(segments: List<String>, ticked: Int): String {
        val button = { action: String, label: String ->
            """<button class="btn" type="submit" form="selection" name="do" value="$action">$label</button>"""
        }
        return """
<div class="selbar" id="selbar" role="group" aria-label="Selected items">""" +
            """<span id="sel-count" aria-live="polite">${if (ticked > 0) "$ticked selected" else "Selected"}</span>""" +
            button("zip", "Download .zip") + button("move", "Move") + button("delete", "Delete") +
            """<a class="btn" id="sel-clear" href="${escape(folderHref(segments))}">Clear</a></div>"""
    }

    private fun noticeBlock(notice: Notice): String {
        val details = if (notice.details.isEmpty()) {
            ""
        } else {
            notice.details.joinToString("", prefix = "<ul>", postfix = "</ul>") { "<li>${escape(it)}</li>" }
        }
        return """<div class="notice" role="status"><p>${escape(notice.text)}</p>$details</div>"""
    }

    /** One entry; [checked] ticks its box. */
    private fun row(segments: List<String>, entry: StorageEntry, checked: Boolean): String {
        val path = segments + entry.name
        val name = escape(entry.name)
        // A name the path check refuses (a backslash or a control character) is shown but not linked.
        val reachable = SharedStorage.isValidRelativePath(entry.name)
        val box = if (reachable) {
            val tick = if (checked) " checked" else ""
            """<input class="cb" type="checkbox" form="selection" name="item" value="$name" aria-label="Select $name"$tick>"""
        } else {
            ""
        }
        val nameCell = when {
            !entry.isFolder -> name
            reachable -> """<a href="${escape(folderHref(path))}"><span class="ico" aria-hidden="true">📁</span>$name</a>"""
            else -> """<span class="ico" aria-hidden="true">📁</span>$name"""
        }
        val size = if (entry.isFolder) "—" else formatSize(entry.size)
        val actions = if (reachable) rowActions(segments, entry) else ""
        return "<tr><td class=\"c\">$box</td><td class=\"n\">$nameCell</td><td class=\"s\">$size</td>" +
            "<td class=\"d\">${formatDate(entry.modifiedMillis)}</td><td class=\"a\">$actions</td></tr>"
    }

    /** Download for files, then the ⋯ menu: Download .zip (folders), Rename, Move and Delete. */
    private fun rowActions(segments: List<String>, entry: StorageEntry): String {
        val path = segments + entry.name
        val name = escape(entry.name)
        val download = if (entry.isFolder) {
            ""
        } else {
            """<a class="dl" href="${escape(downloadHref(path))}" aria-label="Download $name" download>Download</a>"""
        }
        val zip = if (entry.isFolder) """<a href="${escape(downloadHref(path))}" download>Download .zip</a>""" else ""
        return download +
            """<details class="menu"><summary aria-label="Actions for $name"><span aria-hidden="true">⋯</span></summary>""" +
            """<div class="menu-list">$zip""" +
            """<a href="${escape(renameHref(segments, entry.name))}">Rename</a>""" +
            """<a href="${escape(moveHref(segments, segments, entry.name))}">Move</a>""" +
            """<a href="${escape(deleteHref(segments, entry.name))}">Delete</a></div></details>"""
    }

    private fun dialogBlock(segments: List<String>, dialog: Dialog): String {
        // Cancel goes back to the folder; for a selection, with the same items still ticked.
        val selection = when (dialog) {
            is Dialog.Move -> dialog.selection
            is Dialog.Delete -> dialog.selection
            else -> null
        }
        val cancel = escape(folderHref(segments, selection))
        val error = dialog.error?.let { """<p class="msg" id="dialog-msg" role="alert">${escape(it)}</p>""" }.orEmpty()
        val actions = { label: String, busy: String, enabled: Boolean, focusCancel: Boolean, describedBy: String? ->
            val autofocus = if (focusCancel) " autofocus" else ""
            val disabled = if (enabled) "" else " disabled"
            val described = describedBy?.let { """ aria-describedby="$it"""" }.orEmpty()
            """<div class="actions"><a class="btn plain" href="$cancel" data-cancel$autofocus>Cancel</a>""" +
                """<button class="btn filled" type="submit" data-busy="${escape(busy)}"$disabled$described>${escape(label)}</button></div>"""
        }
        val where = escape(segments.lastOrNull() ?: ROOT_NAME)
        val (heading, body) = when (dialog) {
            is Dialog.NewFolder -> "New folder" to
                """<p class="vh" id="dialog-message">Create a folder in $where.</p>""" +
                """<form method="post" action="${escape(actionHref("/new-folder", segments))}" data-once>""" +
                nameField(dialog.name, dialog.error, selectBase = false) + error +
                actions("Create", "Creating…", true, false, null) + "</form>"
            is Dialog.Rename -> "Rename ${dialog.item}" to
                """<p class="vh" id="dialog-message">Type a new name for ${escape(dialog.item)}.</p>""" +
                """<form method="post" action="${escape(actionHref("/rename", segments))}" data-once>""" +
                hidden("item", dialog.item) + nameField(dialog.name, dialog.error, selectBase = true) + error +
                actions("Rename", "Renaming…", true, false, null) + "</form>"
            is Dialog.Move -> moveTitle(dialog.items) to moveBody(
                segments,
                dialog,
                error,
                actions("Move here", "Moving…", dialog.blocked == null, false, if (dialog.blocked == null) null else "move-hint"),
            )
            is Dialog.Delete -> (dialog.title ?: deleteTitle(dialog.items)) to
                """<p class="sub" id="dialog-message">${escape(dialog.message)} This cannot be undone.</p>$error""" +
                """<form method="post" action="${escape(actionHref("/delete", segments))}" data-once>""" +
                dialog.items.zip(dialog.files).joinToString("") { (item, files) -> hidden("item", item) + hidden("files", files) } +
                dialog.selection?.let { hidden("sel", it) }.orEmpty() +
                actions("Delete", "Deleting…", true, true, null) + "</form>"
        }
        val message = if (dialog is Dialog.Move) "move-where" else "dialog-message"
        val described = if (dialog.error != null) "$message dialog-msg" else message
        // The Move dialog starts on its heading, so a screen reader reads where it is before the folder list.
        val title = if (dialog is Dialog.Move) """<h2 id="dialog-title" tabindex="-1" autofocus>""" else """<h2 id="dialog-title">"""
        return """<div class="dialog" role="dialog" aria-modal="true" aria-labelledby="dialog-title" aria-describedby="$described" data-cancel="$cancel">""" +
            """$title${escape(heading)}</h2>$body</div>"""
    }

    private fun moveBody(segments: List<String>, dialog: Dialog.Move, error: String, actions: String): String {
        val folders = when {
            dialog.folders == null -> """<p class="empty">Android doesn't let apps read this folder.</p>"""
            dialog.folders.isEmpty() -> """<p class="empty">No folders here.</p>"""
            else -> dialog.folders.joinToString("", prefix = "<ul class=\"folders\">", postfix = "</ul>") { folder ->
                val label = """<span class="ico" aria-hidden="true">📁</span>${escape(folder.name)}"""
                if (folder.enterable) {
                    """<li><a href="${escape(moveLink(dialog.browse + folder.name, segments, dialog))}">$label</a></li>"""
                } else {
                    """<li><span class="off">$label</span></li>"""
                }
            }
        }
        val blocked = dialog.blocked?.let { """<p class="hint" id="move-hint">${escape(it)}</p>""" }.orEmpty()
        return """<nav class="trail small" id="move-where" aria-label="Folder to move to">""" +
            trail(dialog.browse) { moveLink(it, segments, dialog) } + "</nav>" + error + folders +
            """<form method="post" action="${escape(actionHref("/move", segments))}" data-once>""" +
            dialog.items.joinToString("") { hidden("item", it) } + hidden("to", dialog.browse.joinToString("/")) + blocked + actions + "</form>"
    }

    /** The Move dialog browsing [browse]: for its selection when it has one, else for its one item. */
    private fun moveLink(browse: List<String>, from: List<String>, dialog: Dialog.Move): String =
        dialog.selection?.let { moveSelectionHref(browse, from, it) } ?: moveHref(browse, from, dialog.items.single())

    private fun nameField(value: String, error: String?, selectBase: Boolean): String {
        val invalid = if (error != null) """ aria-invalid="true" aria-describedby="dialog-msg"""" else ""
        val select = if (selectBase) " data-select-base" else ""
        return """<label class="field-label" for="name">Name</label>""" +
            """<input class="field" id="name" name="name" type="text" value="${escape(value)}" autocomplete="off" """ +
            """spellcheck="false" required autofocus$select$invalid>"""
    }

    private fun hidden(name: String, value: String) = """<input type="hidden" name="$name" value="${escape(value)}">"""

    private fun moveTitle(items: List<String>): String = if (items.size == 1) "Move ${items.single()}" else "Move ${items.size} items"

    private fun deleteTitle(items: List<String>): String =
        if (items.size == 1) "Delete ${items.single()}?" else "Delete ${items.size} items?"

    private fun layout(pageTitle: String, body: String, style: String = PAGE_STYLE): String = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="same-origin">
<title>$pageTitle</title>
<style>$style</style>
</head>
<body>$body
</body>
</html>
"""

    companion object {
        /** The hub the PIN opens (screen 30). */
        const val HUB_PATH = "/"

        /** The file pages (screen 27); `?path=` names the folder. */
        const val FILES_PATH = "/files"

        /** The Tasks page. */
        const val TASKS_PATH = "/tasks"

        private const val ROOT_NAME = "Storage"
        private val SAME_YEAR = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
        private val OTHER_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

        /** The link to a folder: `/files` for the root, else `/files?path=Books/Calibre` with each name encoded. */
        fun folderHref(segments: List<String>): String =
            if (segments.isEmpty()) FILES_PATH else "$FILES_PATH?path=" + UrlCoding.encode(segments.joinToString("/"))

        /** A folder with a kept [selection] shown ticked again, or just the folder when there is none. */
        fun folderHref(segments: List<String>, selection: String?): String {
            if (selection == null) return folderHref(segments)
            return folderHref(segments) + (if (segments.isEmpty()) "?" else "&") + "sel=" + encodeName(selection)
        }

        /** A file's download, or a folder's .zip. */
        fun downloadHref(segments: List<String>): String =
            "/download?path=" + UrlCoding.encode(segments.joinToString("/"))

        /** Where a dialog's form POSTs: [route] with `?path=` naming the folder it works in. */
        fun actionHref(route: String, folder: List<String>): String =
            "$route?path=" + UrlCoding.encode(folder.joinToString("/"))

        fun newFolderHref(folder: List<String>): String = actionHref("/new-folder", folder)

        fun renameHref(folder: List<String>, item: String): String = actionHref("/rename", folder) + "&item=" + encodeName(item)

        fun deleteHref(folder: List<String>, item: String): String = actionHref("/delete", folder) + "&item=" + encodeName(item)

        /**
         * The Move dialog browsing [browse] for [item] in the folder [from]: `?path=` is the folder shown in
         * the dialog, so it browses the same way the files page does.
         */
        fun moveHref(browse: List<String>, from: List<String>, item: String): String =
            actionHref("/move", browse) + "&from=" + UrlCoding.encode(from.joinToString("/")) + "&item=" + encodeName(item)

        /** The Move dialog browsing [browse] for the kept [selection] of items in the folder [from]. */
        fun moveSelectionHref(browse: List<String>, from: List<String>, selection: String): String =
            actionHref("/move", browse) + "&from=" + UrlCoding.encode(from.joinToString("/")) + "&sel=" + encodeName(selection)

        /** The Delete dialog for the kept [selection] of items in [folder]. */
        fun deleteSelectionHref(folder: List<String>, selection: String): String =
            actionHref("/delete", folder) + "&sel=" + encodeName(selection)

        private fun encodeName(name: String) = UrlCoding.encode(name, keepSlash = false)

        /** Escapes text for HTML content and quoted attribute values. */
        fun escape(text: String): String {
            val out = StringBuilder(text.length + 16)
            for (c in text) {
                when (c) {
                    '&' -> out.append("&amp;")
                    '<' -> out.append("&lt;")
                    '>' -> out.append("&gt;")
                    '"' -> out.append("&quot;")
                    '\'' -> out.append("&#39;")
                    else -> out.append(c)
                }
            }
            return out.toString()
        }

        /**
         * "340 KB", "1.2 MB": decimal units, rounded first and then given a unit, with one decimal below 10.
         */
        fun formatSize(bytes: Long): String {
            if (bytes < 1000) return "$bytes B"
            val units = listOf("KB", "MB", "GB", "TB")
            var value = bytes / 1000.0
            var unit = 0
            while (value >= 999.5 && unit < units.lastIndex) {
                value /= 1000.0
                unit++
            }
            return if (value < 9.95) {
                String.format(Locale.ROOT, "%.1f %s", value, units[unit])
            } else {
                "${value.roundToLong()} ${units[unit]}"
            }
        }

        /** How a Content-Security-Policy names an inline style or script. */
        internal fun sha256(text: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            return "'sha256-" + Base64.getEncoder().encodeToString(digest) + "'"
        }

        /**
         * Keeps only digits, sends the form when the 6th digit arrives, and never sends it twice: after the
         * first submit the field is read-only and Open is off until the page is shown again.
         */
        private const val PIN_SCRIPT = """
(function () {
  var form = document.getElementById("pin-form");
  var input = document.getElementById("pin");
  var open = document.getElementById("pin-open");
  var sent = false;
  var count = 0;
  function lock() {
    sent = true;
    input.readOnly = true;
    open.disabled = true;
  }
  form.addEventListener("submit", function (event) {
    if (sent) {
      event.preventDefault();
      return;
    }
    lock();
  });
  input.addEventListener("input", function () {
    var digits = input.value.replace(/[^0-9]/g, "").slice(0, 6);
    if (digits !== input.value) input.value = digits;
    var reached = digits.length === 6 && count < 6;
    count = digits.length;
    if (!reached || sent) return;
    if (form.requestSubmit) {
      form.requestSubmit();
    } else {
      lock();
      form.submit();
    }
  });
  window.addEventListener("pageshow", function (event) {
    if (!event.persisted) return;
    sent = false;
    count = 0;
    input.readOnly = false;
    open.disabled = false;
    input.value = "";
    input.focus();
  });
})();
"""

        private const val STYLE = """
*{box-sizing:border-box}
html{background:#fff;color:#000;-webkit-text-size-adjust:100%}
body{margin:0;font-family:Inter,system-ui,-apple-system,"Segoe UI",Roboto,Helvetica,Arial,sans-serif;font-size:20px;line-height:28px;font-weight:600}
a{color:#000}
.pin{max-width:640px;margin:0 auto;padding:96px 24px;text-align:center}
h1{margin:0;font-size:40px;line-height:48px;font-weight:800}
.sub{display:block;margin:8px 0 0;color:#333}
.pinbox{display:block;width:100%;max-width:440px;margin:40px auto 0;padding:0 0 4px;border:0;border-bottom:4px solid #000;border-radius:0;background:none;color:#000;font:inherit;font-size:48px;line-height:64px;font-weight:800;letter-spacing:.3em;text-align:center;outline:none}
.msg{margin:16px 0 0;font-weight:700}
.btn{display:inline-block;min-height:48px;margin-top:32px;padding:10px 36px;border:0;border-radius:0;background:none;color:#000;font:inherit;font-weight:700;text-decoration:none;cursor:pointer}
.filled{background:#000;color:#fff}
.btn:disabled{background:#ccc;color:#fff;cursor:default}
.hint{margin:24px 0 0;color:#666}
.hub{max-width:1000px;margin:0 auto;padding:96px 24px;text-align:center}
.choices{display:flex;flex-wrap:wrap;justify-content:center;gap:48px 160px;margin-top:72px}
.choice{display:flex;flex-direction:column;min-width:200px;text-align:left;text-decoration:none}
.choice b{font-size:48px;line-height:56px;font-weight:800}
.choice span{margin-top:4px;color:#666}
.hubline{display:flex;justify-content:space-between;align-items:center;font-weight:700}
.hubline a{display:inline-block;min-height:48px;padding:10px 0;text-decoration:none}
.files-page{max-width:1400px;margin:0 auto;padding:40px 56px}
.bar{display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:16px;min-height:72px}
.trail{font-size:32px;line-height:40px;font-weight:800}
.trail a{text-decoration:none}
.trail [aria-current]{text-decoration:underline}
.tools{display:flex;gap:16px}
.files{width:100%;margin-top:24px;border-collapse:collapse}
.files td{padding:20px 24px 20px 0;border-bottom:2px solid #ddd;vertical-align:middle;white-space:nowrap}
.files td.n{width:100%;font-weight:700;white-space:normal;overflow-wrap:anywhere}
.files td.n a{text-decoration:none}
.ico{margin-right:8px}
.files td.s,.files td.d{font-weight:500}
.files td.a{padding-right:0;text-align:right}
.dl{display:inline-block;min-height:48px;padding:10px 0;font-weight:700;text-decoration:none}
.empty{margin:24px 0 0;color:#666}
:focus-visible{outline:3px solid #000;outline-offset:3px}
@media (max-width:640px){.files-page{padding:24px 16px}.trail{font-size:24px;line-height:32px}.files td.d{display:none}.hub{padding:48px 16px}.choices{flex-direction:column;align-items:center;margin-top:48px}}
"""

        /** The style of every page; the Tasks pages add theirs ([TASKS_PAGE_STYLE]). */
        private const val PAGE_STYLE = STYLE + LanAssets.FILES_STYLE
        private const val TASKS_PAGE_STYLE = PAGE_STYLE + LanAssets.TASKS_STYLE

        /** A Habit tracker's page: the Tasks pages' style and the squares' ([LanAssets.HABITS_STYLE]). */
        private const val HABITS_PAGE_STYLE = TASKS_PAGE_STYLE + LanAssets.HABITS_STYLE

        /** A Development project's pages: the Tasks pages' style and the board's ([LanAssets.BOARD_STYLE]). */
        private const val BOARD_PAGE_STYLE = TASKS_PAGE_STYLE + LanAssets.BOARD_STYLE

        /** Its Epics and Stats pages: the board's style and theirs ([LanEpicPages.STYLE]). */
        private const val EPICS_PAGE_STYLE = BOARD_PAGE_STYLE + LanEpicPages.STYLE
    }
}
