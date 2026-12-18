package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.lan.http.HttpRequest
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.HttpWriter
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.security.SecureRandom

/**
 * Answers every request of the LAN site: the hub at `/` (screen 30), the file pages at `/files?path=` and
 * the Tasks page at `/tasks`.
 *
 * - Every request must name the phone in its Host header ([isAllowedHost]), so a web page that rebinds
 *   its own name to the phone's address gets nothing.
 * - Without a session cookie, `GET /`, `/files` and `/tasks` show the PIN page in place (so
 *   `/files?path=Books` returns to Books after sign-in, and `/tasks?project=3` to that project), `GET /download`
 *   shows it for the file's folder, and anything else goes to `/`.
 * - Old links to a folder, `/?path=Books`, go to `/files?path=Books`; the file actions keep their addresses.
 * - Sign-in is a same-origin POST that always answers with a redirect (POST-redirect-GET), so refreshing
 *   never re-sends a PIN. A failed try leaves a one-shot notice cookie that the next page shows once.
 * - Paths come only from `?path=` and go through [SharedStorage], which refuses anything outside.
 * - A dialog opened while signed out shows the PIN page in place and returns to the dialog; a change sent
 *   while signed out changes nothing and goes back to its folder, saying so.
 *
 * Routes that change files (new folder, rename, move, delete and upload, in [LanFileActions]) and tasks (in
 * [LanTasks], through the app's one [TasksRepository]) go through [writeAction], which requires POST and the same
 * origin. Their dialogs are GET pages that change nothing.
 * So does `/selection`, the selection bar's POST, which sends a .zip or opens the Move or Delete dialog for
 * the ticked items.
 */
internal class LanRouter(
    private val storage: SharedStorage,
    private val auth: LanAuth,
    private val pages: LanPages,
    random: SecureRandom = SecureRandom(),
    private val taskCounts: () -> TaskCounts? = { null },
    tasks: TasksRepository? = null,
    /** Keeps open pages up to date (MVP-113); null leaves every page as it was drawn. */
    private val live: LanLivePages? = null,
    /** A file action from a computer has ended, whether or not it changed anything. */
    private val onFilesChanged: () -> Unit = {},
    private val isAllowedHost: (String) -> Boolean,
) {
    private val notices = LanNotices(random)
    private val actions = LanFileActions(storage, pages, notices, LanSelections(random))
    private val taskRoutes = tasks?.let { LanTasks(it, pages) }

    /**
     * Answers [request]. [keepAlive] tells the server the request is still being worked on, so a long job
     * (deleting a big folder, sending a folder's .zip) is not taken for a stalled connection.
     */
    fun handle(request: HttpRequest, keepAlive: () -> Unit = {}): HttpResponse = handle(request, keepAlive, onActive = {})

    /**
     * [handle], also calling [onActive] once the request turns out to be a computer using sharing: a signed-in
     * request, or a PIN the wrong-PIN lockout counts. Nothing else (signed-out pages, malformed PIN forms, unknown
     * hosts, refused methods) counts, so a device on the Wi-Fi that only probes the port cannot keep sharing from
     * going idle.
     */
    fun handle(request: HttpRequest, keepAlive: () -> Unit, onActive: () -> Unit): HttpResponse =
        handle(request, keepAlive, onActive, onLive = { false })

    /**
     * [handle] for a server that can keep a page's live connection: [onLive] takes a place for what the page waits for,
     * or returns false when there is none, and the answer is then left open ([HttpResponse.Body.Open]).
     */
    internal fun handle(
        request: HttpRequest,
        keepAlive: () -> Unit,
        onActive: () -> Unit,
        onLive: (LiveWatch) -> Boolean,
    ): HttpResponse {
        val response = route(request, keepAlive, onActive, onLive)
        // A notice is shown once: whatever page the browser gets next clears it.
        val clearNotice = request.cookieValues(NOTICE_COOKIE).isNotEmpty() &&
            response.headerValues("Set-Cookie").none { it.startsWith("$NOTICE_COOKIE=") }
        return secured(if (clearNotice) response.withHeaders(listOf("Set-Cookie" to CLEAR_NOTICE)) else response)
    }

    /** The answer to a request the parser refused, with the same safety headers as every other answer. */
    fun rejected(status: Int): HttpResponse = secured(HttpResponse.text(status, HttpWriter.reason(status) + "."))

    /**
     * True when a POST comes from this site's own pages. Browsers send Origin with every POST; it must be
     * this site. When it is missing, or `null` (a privacy setting can force that), the browser's
     * Sec-Fetch-Site, which pages cannot set, must say same-origin. A client that sends neither header is
     * not a browser, so there is no signed-in user whose cookie it could borrow.
     */
    fun isSameOrigin(request: HttpRequest): Boolean {
        val host = request.header("host") ?: return false
        val origin = request.header("origin")
        val site = request.header("sec-fetch-site")
        return when {
            origin != null && origin != "null" -> origin.equals("http://$host", ignoreCase = true)
            site != null -> site == "same-origin"
            else -> origin == null
        }
    }

    private fun route(
        request: HttpRequest,
        keepAlive: () -> Unit,
        onActive: () -> Unit,
        onLive: (LiveWatch) -> Boolean,
    ): HttpResponse {
        val host = request.header("host")
        if (host == null || !isAllowedHost(host)) return HttpResponse.text(400, "Unknown host.")
        if (request.method != "GET" && request.method != "POST") {
            return HttpResponse.text(405, "Method not allowed.", "Allow" to "GET, POST")
        }
        if (request.path == "/favicon.ico") return HttpResponse.text(404, "Not found.")

        val signedIn = auth.isSignedIn(request.cookieValues(SESSION_COOKIE))
        if (request.path == "/signin") {
            return if (request.method == "POST") writeAction(request) { signIn(request, signedIn, onActive) } else HttpResponse.redirect("/")
        }
        if (request.path == LanLivePages.LIVE_PATH) return live(request, host, signedIn, onActive, onLive)
        if (!signedIn) return signedOut(request)
        onActive()
        // Read before the page is drawn, so a change made meanwhile makes the page out of date, never missed.
        val drawn = live?.drawing(request)
        val response = try {
            signedInRoute(request, keepAlive)
        } finally {
            if (request.method == "POST" && request.path in WRITE_ROUTES) onFilesChanged()
        }
        return drawn?.addTo(response, pages.contentSecurityPolicy) ?: response
    }

    /**
     * `GET /live`: a page's live connection ([LanLive]). A signed-out one is refused before [onActive], so a forgotten
     * page asking again and again never keeps sharing from going idle.
     */
    private fun live(
        request: HttpRequest,
        host: String,
        signedIn: Boolean,
        onActive: () -> Unit,
        onLive: (LiveWatch) -> Boolean,
    ): HttpResponse {
        if (request.method != "GET") return getOnly()
        if (!signedIn) return HttpResponse.text(403, "Signed out.")
        onActive()
        val tokens = request.cookieValues(SESSION_COOKIE)
        val watch = live?.watch(request, isAllowed = { isAllowedHost(host) && auth.isSignedIn(tokens) })
            ?: return HttpResponse.text(404, "Not found.")
        if (!onLive(watch)) return HttpResponse.text(503, "Too many live pages.")
        return HttpResponse(200, listOf("Content-Type" to "text/plain; charset=utf-8"), HttpResponse.Body.Open)
    }

    private fun signedInRoute(request: HttpRequest, keepAlive: () -> Unit): HttpResponse {
        val isGet = request.method == "GET"
        return when (request.path) {
            LanPages.HUB_PATH -> if (isGet) hub(request) else getOnly()
            LanPages.FILES_PATH -> if (isGet) folder(request) else getOnly()
            LanPages.TASKS_PATH -> if (isGet) withTasks { it.listPage(request) } else getOnly()
            "/download" -> if (isGet) download(request, keepAlive) else getOnly()
            "/new-folder" -> if (isGet) actions.newFolderPage(request) else writeAction(request) { actions.createFolder(request) }
            "/rename" -> if (isGet) actions.renamePage(request) else writeAction(request) { actions.rename(request) }
            "/move" -> if (isGet) actions.movePage(request, keepAlive) else writeAction(request) { actions.move(request, keepAlive) }
            "/delete" -> if (isGet) actions.deletePage(request, keepAlive) else writeAction(request) { actions.delete(request, keepAlive) }
            "/upload" -> writeAction(request) { actions.upload(request, keepAlive) }
            "/selection" -> writeAction(request) { actions.selection(request, keepAlive) }
            // The Tasks dialogs are GET pages that change nothing; their POSTs, Add, the tick box and a board's moves change tasks.
            in LanTasks.DIALOG_ROUTES -> if (isGet) withTasks { it.dialogPage(request) } else writeAction(request) { withTasks { it.write(request) } }
            in LanTasks.WRITE_ROUTES -> writeAction(request) { withTasks { it.write(request) } }
            else -> message(404, "Page not found.", emptyList())
        }
    }

    /** Runs a Tasks route; without the tasks repository (a server made only for files), says Tasks can't be read. */
    private inline fun withTasks(route: (LanTasks) -> HttpResponse): HttpResponse =
        taskRoutes?.let(route) ?: HttpResponse.html(
            503,
            pages.messagePage("Tasks can't be read on the phone right now. Try again in a moment.", "Try again", LanPages.TASKS_PATH),
        )

    /**
     * Runs [action] only for a same-origin POST. Every route that changes something goes through here:
     * sign-in, upload, new folder, rename, move and delete, the selection bar's POST, and every Tasks change.
     */
    private inline fun writeAction(request: HttpRequest, action: () -> HttpResponse): HttpResponse = when {
        request.method != "POST" -> HttpResponse.text(405, "Method not allowed.", "Allow" to "POST")
        !isSameOrigin(request) -> HttpResponse.text(403, "Forbidden.")
        else -> action()
    }

    private fun signedOut(request: HttpRequest): HttpResponse {
        val path = request.query["path"].orEmpty()
        return when {
            request.method == "GET" && request.path == LanPages.HUB_PATH && !isOldFolderLink(request) ->
                pinPage(request, LanPages.HUB_PATH, status = 200)
            request.method == "GET" && (request.path == LanPages.HUB_PATH || request.path == LanPages.FILES_PATH) ->
                pinPage(request, folderLink(path), status = 200)
            // The Tasks list and its dialogs change nothing on a GET: sign in on the spot and come back to the same page.
            request.method == "GET" && request.path == LanPages.TASKS_PATH -> pinPage(request, safeNext(addressOf(request)), status = 200)
            request.method == "GET" && request.path in LanTasks.DIALOG_ROUTES -> pinPage(request, safeNext(addressOf(request)), status = 200)
            // A download link opened while signed out: show the PIN page (never the file) for its folder.
            request.method == "GET" && request.path == "/download" ->
                pinPage(request, folderLink(path.substringBeforeLast('/', "")), status = 403)
            // A dialog changes nothing by itself: sign in on the spot and come back to it.
            request.method == "GET" && request.path in DIALOG_ROUTES -> pinPage(request, safeNext(targetOf(request)), status = 200)
            // A change sent after the session ended: nothing changed; say so on the PIN page of its folder.
            request.method == "POST" && request.path in WRITE_ROUTES && isSameOrigin(request) ->
                withNotice(folderLink(path), NOTICE_SIGNED_OUT)
            // A Tasks change sent after the session ended: nothing changed; say so on the PIN page of its project.
            request.method == "POST" && request.path in LanTasks.WRITE_ROUTES && isSameOrigin(request) ->
                withNotice(LanTasks.signedOutHref(request), NOTICE_SIGNED_OUT)
            else -> HttpResponse.redirect("/")
        }
    }

    private fun signIn(request: HttpRequest, signedIn: Boolean, onActive: () -> Unit): HttpResponse {
        val contentType = request.header("content-type")?.substringBefore(';')?.trim()
        if (!contentType.equals(FORM_TYPE, ignoreCase = true)) return HttpResponse.text(415, "Send the PIN form.")
        if (request.contentLength > MAX_FORM_BYTES) return HttpResponse.text(413, "The form is too large.")
        val bytes = request.body.readNBytes(request.contentLength.toInt())
        if (bytes.size.toLong() != request.contentLength) return HttpResponse.text(400, "The form was cut off.")
        val form = UrlCoding.parseForm(String(bytes, Charsets.ISO_8859_1))
            ?: return HttpResponse.text(400, "The form could not be read.")

        val next = safeNext(form["next"])
        if (signedIn) {
            onActive()
            return HttpResponse.redirect(next)
        }
        val check = auth.checkPin(form["pin"].orEmpty())
        // Only a PIN the lockout counts is a computer using sharing. A malformed or too-early form costs nothing,
        // so it must not keep sharing from going idle either.
        if (check != PinCheck.Malformed && check != PinCheck.TooSoon) onActive()
        return when (check) {
            is PinCheck.Accepted -> HttpResponse.redirect(next, "Set-Cookie" to sessionCookie(check.sessionToken))
            is PinCheck.Wrong -> withNotice(next, (if (check.stopsSharing) NOTICE_LAST else NOTICE_WRONG) + check.triesLeft)
            PinCheck.PinRenewed -> withNotice(next, NOTICE_RENEWED)
            is PinCheck.PinRenewedNearStop -> withNotice(next, NOTICE_RENEWED_LAST + check.untilStop)
            PinCheck.Malformed -> withNotice(next, NOTICE_FORMAT)
            PinCheck.TooSoon -> withNotice(next, NOTICE_WAIT)
            // Shown in place: the server stops right after this answer, so a redirect would lead nowhere.
            PinCheck.TooManyWrongPins -> HttpResponse.html(403, pages.messagePage(TOO_MANY_WRONG_PINS))
        }
    }

    private fun pinPage(request: HttpRequest, next: String, status: Int): HttpResponse {
        val notice = request.cookieValues(NOTICE_COOKIE).firstNotNullOfOrNull(::noticeText)
        return HttpResponse.html(status, pages.pinPage(next, notice))
    }

    private fun withNotice(next: String, notice: String) =
        HttpResponse.redirect(next, "Set-Cookie" to "$NOTICE_COOKIE=$notice; Path=/; HttpOnly; SameSite=Strict")

    /**
     * Screen 30: Files and Tasks with a line each. An old folder link, from before the files moved to
     * `/files`, goes on to the same folder there.
     */
    private fun hub(request: HttpRequest): HttpResponse {
        if (isOldFolderLink(request)) return HttpResponse.redirect(LanPages.FILES_PATH + queryOf(request))
        return HttpResponse.html(200, pages.hubPage(freeBytes = storage.root.usableSpace.takeIf { it > 0 }, tasks = openTaskCounts()))
    }

    /**
     * The phone's open-task counts, as home shows them; null when they cannot be read, so the hub still opens.
     * A tasks file that cannot be read gives null too: the counts would then come from the empty defaults the
     * repository shows while it retries, and say "Nothing to do.". That read waits no longer than the counts do
     * ([HUB_TASKS_READ_TIMEOUT_MS]), so a stalled file keeps the hub waiting as long as before, not longer.
     * An interrupt (sharing stopping) is not caught: the server ends the request.
     */
    private fun openTaskCounts(): TaskCounts? = try {
        if (taskRoutes != null && taskRoutes.read(HUB_TASKS_READ_TIMEOUT_MS) == null) null else taskCounts()
    } catch (e: RuntimeException) {
        null
    }

    private fun folder(request: HttpRequest): HttpResponse {
        val path = request.query["path"].orEmpty()
        return when (val resolved = storage.resolve(path)) {
            StoragePath.Invalid -> message(400, "This address isn't a folder on the phone.", emptyList())
            StoragePath.Outside -> notFound("Folder not found.", path.split('/'))
            is StoragePath.Inside -> when {
                resolved.file.isDirectory -> HttpResponse.html(
                    200,
                    pages.filesPage(
                        resolved.segments,
                        storage.list(resolved.file),
                        freeBytes = actions.freeBytes(resolved.file),
                        notice = notices.take(request.cookieValues(NOTICE_COOKIE)),
                        // `sel`: a selection's Cancel comes back with the same items ticked.
                        selected = actions.selectedIn(resolved.segments, request.query["sel"]),
                    ),
                )
                // A file's address opens the folder it is in.
                resolved.file.isFile -> HttpResponse.redirect(LanPages.folderHref(resolved.segments.dropLast(1)))
                else -> notFound("Folder not found.", resolved.segments)
            }
        }
    }

    /** A file as itself, a folder as a .zip streamed while it is made. */
    private fun download(request: HttpRequest, keepAlive: () -> Unit): HttpResponse {
        val path = request.query["path"].orEmpty()
        if (path.isEmpty()) return notFound("File not found.", emptyList())
        return when (val resolved = storage.resolve(path)) {
            StoragePath.Invalid -> message(400, "This address isn't a file on the phone.", emptyList())
            StoragePath.Outside -> notFound("File not found.", path.split('/'))
            is StoragePath.Inside -> {
                val file = resolved.file
                val name = resolved.segments.last()
                if (file.isDirectory) {
                    HttpResponse(
                        200,
                        listOf("Content-Type" to "application/zip", "Content-Disposition" to contentDisposition("$name.zip")),
                        HttpResponse.Body.Stream { out -> storage.writeZip(file, out, name, keepAlive) },
                    )
                } else if (!file.isFile || !file.canRead()) {
                    notFound("File not found.", resolved.segments)
                } else {
                    HttpResponse(
                        200,
                        listOf(
                            "Content-Type" to "application/octet-stream",
                            "Content-Disposition" to contentDisposition(resolved.segments.last()),
                        ),
                        HttpResponse.Body.FileContent(file, file.length()),
                    )
                }
            }
        }
    }

    /** A 404 page whose button opens the nearest folder above [segments] that exists. */
    private fun notFound(message: String, segments: List<String>): HttpResponse {
        val nearest = (segments.size - 1 downTo 1)
            .map { segments.take(it) }
            .firstOrNull { candidate ->
                val resolved = storage.resolve(candidate.joinToString("/"))
                resolved is StoragePath.Inside && resolved.file.isDirectory
            }
            .orEmpty()
        return message(404, message, nearest)
    }

    private fun message(status: Int, message: String, folder: List<String>) = HttpResponse.html(
        status,
        pages.messagePage(message, "Open ${folder.lastOrNull() ?: "Storage"}", LanPages.folderHref(folder)),
    )

    private fun getOnly() = HttpResponse.text(405, "Method not allowed.", "Allow" to "GET")

    private fun secured(response: HttpResponse): HttpResponse {
        val isHtml = response.header("Content-Type")?.startsWith("text/html") == true
        val policy = response.header(POLICY) ?: if (isHtml) pages.contentSecurityPolicy else NO_CONTENT_POLICY
        return HttpResponse(response.status, response.headers.filter { it.first != POLICY }, response.body).withHeaders(
            listOf(
                POLICY to policy,
                "Cache-Control" to "no-store",
                "X-Content-Type-Options" to "nosniff",
                // Not no-referrer: under that policy browsers send `Origin: null` even on this site's own
                // POSTs, and isSameOrigin would refuse every sign-in.
                "Referrer-Policy" to "same-origin",
                "X-Frame-Options" to "DENY",
                "Cross-Origin-Opener-Policy" to "same-origin",
                "Cross-Origin-Resource-Policy" to "same-origin",
            ),
        )
    }

    companion object {
        const val SESSION_COOKIE = "lan_session"
        const val NOTICE_COOKIE = "lan_notice"
        internal const val POLICY = "Content-Security-Policy"
        private const val FORM_TYPE = "application/x-www-form-urlencoded"
        private const val MAX_FORM_BYTES = 1024L
        private const val NOTICE_WRONG = "wrong-"
        private const val NOTICE_LAST = "last-"
        private const val NOTICE_RENEWED = "renewed"
        private const val NOTICE_RENEWED_LAST = "renewed-last-"
        private const val NOTICE_FORMAT = "format"
        private const val NOTICE_WAIT = "wait"
        private const val NOTICE_SIGNED_OUT = "signedout"

        /** As long as the hub's counts may take (the app's own 2 s limit on them). */
        private const val HUB_TASKS_READ_TIMEOUT_MS = 2_000L

        /** GET pages that only show a dialog; after sign-in the browser returns to them. */
        internal val DIALOG_ROUTES = setOf("/new-folder", "/rename", "/move", "/delete")
        private val WRITE_ROUTES = DIALOG_ROUTES + "/upload" + "/selection"
        private const val CLEAR_NOTICE = "$NOTICE_COOKIE=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict"
        private const val NO_CONTENT_POLICY = "default-src 'none'; frame-ancestors 'none'; sandbox"
        private const val TOO_MANY_WRONG_PINS = "Too many wrong PINs. Sharing stopped on the phone after " +
            "${LanAuth.MAX_WRONG_PINS_PER_SESSION} wrong PINs, counted since sharing started. Start it again there to get a new PIN."

        /** No Max-Age or Expires: the browser drops it when it closes, and the server forgets it on stop. */
        private fun sessionCookie(token: String) = "$SESSION_COOKIE=$token; Path=/; HttpOnly; SameSite=Strict"

        /** `/files?path=…` for a folder path that is at least well formed; anything else is the storage root, `/files`. */
        private fun folderLink(path: String): String = LanPages.folderHref(
            if (path.isNotEmpty() && SharedStorage.isValidRelativePath(path)) path.split('/') else emptyList(),
        )

        /** `/?path=Books` (or a kept selection's `/?sel=`): the files page's address before it moved to `/files`. */
        private fun isOldFolderLink(request: HttpRequest): Boolean = "path" in request.query || "sel" in request.query

        /**
         * Only this site's own hub, folder, Tasks and dialog pages, which change nothing on a GET; never another
         * host, a scheme or a header break. An old `/?path=` folder link is kept: the hub sends it on to `/files`.
         * The Tasks writes that have no dialog (Add, the tick box and a board's moves) are never a way back.
         */
        private fun safeNext(raw: String?): String {
            if (raw == null || raw.any { it.code !in 0x21..0x7E }) return LanPages.HUB_PATH
            val allowed = raw == LanPages.HUB_PATH ||
                raw == LanPages.FILES_PATH ||
                raw.startsWith(LanPages.FILES_PATH + "?") ||
                raw == LanPages.TASKS_PATH ||
                raw.startsWith(LanPages.TASKS_PATH + "?") ||
                raw.startsWith("/?path=") ||
                DIALOG_ROUTES.any { raw.startsWith("$it?") } ||
                LanTasks.DIALOG_ROUTES.any { raw.startsWith("$it?") }
            return if (allowed) raw else LanPages.HUB_PATH
        }

        /** A GET request's own address: its path, and its query rebuilt from the parsed values when it has one. */
        private fun addressOf(request: HttpRequest): String = if (request.query.isEmpty()) request.path else targetOf(request)

        /** The address of a GET request, rebuilt from its parsed query with every value encoded. */
        private fun targetOf(request: HttpRequest): String = request.path + queryOf(request)

        /** A request's query as `?key=value&…`, rebuilt from the parsed values with every one encoded. */
        private fun queryOf(request: HttpRequest): String =
            request.query.entries.joinToString("&", prefix = "?") { (key, value) ->
                UrlCoding.encode(key, keepSlash = false) + "=" + UrlCoding.encode(value)
            }

        private fun noticeText(value: String): String? = when {
            value == NOTICE_RENEWED -> "Wrong PIN. The phone now shows a new PIN."
            value == NOTICE_FORMAT -> "Enter the 6 digits shown on the phone."
            value == NOTICE_WAIT -> "Not checked yet. Wait a second, then try again."
            value == NOTICE_SIGNED_OUT -> "You were signed out, so nothing changed. Enter the PIN shown on the phone."
            value.startsWith(NOTICE_WRONG) -> value.removePrefix(NOTICE_WRONG)
                .takeIf { it.length == 1 }
                ?.toIntOrNull()
                ?.takeIf { it in 1 until LanAuth.MAX_WRONG_PINS }
                ?.let { if (it == 1) "Wrong PIN. 1 try left." else "Wrong PIN. $it tries left." }
            value.startsWith(NOTICE_RENEWED_LAST) -> value.removePrefix(NOTICE_RENEWED_LAST)
                .takeIf { it.length == 1 }
                ?.toIntOrNull()
                ?.takeIf { it in 1 until LanAuth.MAX_WRONG_PINS }
                ?.let {
                    val stop = if (it == 1) "1 more wrong PIN stops sharing." else "$it more wrong PINs stop sharing."
                    "Wrong PIN. The phone now shows a new PIN. $stop"
                }
            value.startsWith(NOTICE_LAST) -> value.removePrefix(NOTICE_LAST)
                .takeIf { it.length == 1 }
                ?.toIntOrNull()
                ?.takeIf { it in 1 until LanAuth.MAX_WRONG_PINS }
                ?.let { if (it == 1) "Wrong PIN. 1 more wrong PIN stops sharing." else "Wrong PIN. $it more wrong PINs stop sharing." }
            else -> null
        }

        /** An ASCII fallback name plus the exact UTF-8 name, so no file name can break the header. */
        internal fun contentDisposition(name: String): String {
            val fallback = name.map { c -> if (c.code in 0x20..0x7E && c != '"' && c != '\\') c else '_' }.joinToString("")
            return "attachment; filename=\"$fallback\"; filename*=UTF-8''${UrlCoding.encode(name, keepSlash = false)}"
        }
    }
}
