package com.elvisgastelum.einklauncher.lan

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.lan.http.UrlCoding
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.WeekFields
import java.util.Base64
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LanHubTest {
    @get:Rule
    val temp = TemporaryFolder()

    private var now = 0L
    private var active = 0
    private var counts: TaskCounts? = TaskCounts(6, 2, 3, 4, 5)
    private lateinit var root: File
    private lateinit var auth: LanAuth
    private lateinit var router: LanRouter
    private val clock = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC)

    private val filesLine =
        """<nav class="hubline" aria-label="Site"><span><a href="/">E-Ink Launcher</a> › Files</span></nav>"""
    private val tasksLine =
        """<nav class="hubline" aria-label="Site"><span><a href="/">E-Ink Launcher</a> › Tasks</span></nav>"""
    private val filesChoice =
        Regex("""<a class="choice" href="/files"><b>Files</b><span>Storage · [^<]+ free</span></a>""")

    private fun millis(iso: String) = Instant.parse(iso).toEpochMilli()

    @Before
    fun setUp() {
        root = temp.newFolder("storage")
        File(root, "Books/Calibre").mkdirs()
        File(root, "Books/Dune.epub").apply {
            writeBytes(ByteArray(1_200_000) { 7 })
            setLastModified(millis("2026-12-09T10:00:00Z"))
        }
        File(root, "Books/Notes on reading.pdf").apply {
            writeBytes(ByteArray(340_000))
            setLastModified(millis("2026-12-08T10:00:00Z"))
        }
        File(root, "Books/The Hobbit.epub").apply {
            writeBytes(ByteArray(880_000))
            setLastModified(millis("2026-11-30T10:00:00Z"))
        }
        File(root, "Books/Calibre").setLastModified(millis("2026-12-02T10:00:00Z"))
        auth = LanAuth(SequenceRandom(482913, 105726), nanoTime = { now }, sleep = { now += it })
        router = LanRouter(
            SharedStorage(root),
            auth,
            LanPages("E-Ink Launcher", clock),
            taskCounts = { counts },
            tasks = TasksRepository(MemoryStore()),
        ) { it == HOST }
    }

    /** A tasks file in memory, empty at first; a [failing] one cannot be read or written, like a file Android refuses. */
    private class MemoryStore(private val failing: Boolean = false) : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())

        override val data: Flow<Preferences> = if (failing) flow { throw IOException("unreadable") } else state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            if (failing) throw IOException("unwritable")
            return transform(state.value).also { state.value = it }
        }
    }

    /** A tasks file that never answers, like a store stuck behind a slow disk. */
    private class StalledStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { awaitCancellation() }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = awaitCancellation()
    }

    private fun send(
        method: String,
        target: String,
        cookie: String? = null,
        body: String = "",
        extra: List<Pair<String, String>> = emptyList(),
    ): HttpResponse = router.handle(
        rawRequest(method, target, HOST, listOfNotNull(cookie?.let { "Cookie" to it }) + extra, body),
        {},
        onActive = { active++ },
    )

    private fun get(target: String, cookie: String? = null): HttpResponse = send("GET", target, cookie)

    private fun sameOriginPost(target: String, cookie: String? = null, body: String = ""): HttpResponse = send(
        "POST",
        target,
        cookie,
        body,
        listOf("Content-Type" to "application/x-www-form-urlencoded", "Origin" to "http://$HOST"),
    )

    private fun postPin(pin: String, next: String = "/", cookie: String? = null): HttpResponse {
        val body = "pin=${UrlCoding.encode(pin, keepSlash = false)}&next=${UrlCoding.encode(next, keepSlash = false)}"
        return sameOriginPost("/signin", cookie, body)
    }

    private fun cookieNamed(response: HttpResponse, name: String): String? =
        response.headerValues("Set-Cookie").firstOrNull { it.startsWith("$name=") }

    private fun signIn(): String = cookieNamed(postPin("482913"), LanRouter.SESSION_COOKIE)!!.substringBefore(';')

    private fun hub(): String {
        val response = get("/", signIn())
        assertEquals(200, response.status)
        return response.bodyText()
    }

    @Test
    fun signedInRootIsTheHub() {
        val response = get("/", signIn())
        assertEquals(200, response.status)
        val html = response.bodyText()
        assertTrue(html.contains("<title>E-Ink Launcher</title>"))
        assertTrue(html.contains("<h1>E-Ink Launcher</h1>"))
        assertTrue(html.contains("""<p class="sub">Choose what to work on.</p>"""))
        assertTrue(html, filesChoice.containsMatchIn(html))
        assertTrue(html.contains("""<a class="choice" href="/tasks"><b>Tasks</b><span>6 open · 2 today</span></a>"""))
        assertFalse(html.contains("Live"))
        assertFalse(html.contains("""<nav class="trail""""))
        assertFalse(html.contains("""<nav class="hubline""""))
    }

    @Test
    fun pinOpensTheHub() {
        val response = postPin("482913", next = "/")
        assertEquals(303, response.status)
        assertEquals("/", response.header("Location"))
        val session = cookieNamed(response, LanRouter.SESSION_COOKIE)!!.substringBefore(';')
        assertTrue(get(response.header("Location")!!, session).bodyText().contains("Choose what to work on."))
    }

    @Test
    fun hubTasksLineCountsOpenAndTodayWithOverdueLikeHome() {
        fun task(id: Long, due: String?, doneAt: Instant? = null) =
            Task(id = id, text = "Task $id", dueDate = due?.let(LocalDate::parse), order = id, doneAt = doneAt)
        counts = TaskCalendar(LocalDate.of(2026, 12, 10), WeekFields.ISO).counts(
            listOf(
                task(1, "2026-12-08"),
                task(2, "2026-12-10"),
                task(3, "2026-12-18"),
                task(4, null),
                task(5, "2026-12-10", doneAt = Instant.parse("2026-12-09T10:00:00Z")),
            ),
        )
        assertTrue(hub().contains("<b>Tasks</b><span>4 open · 2 today</span>"))
    }

    @Test
    fun hubTasksLineLeavesOutTodayWhenNothingIsDue() {
        counts = TaskCounts(3, 0, 0, 0, 0)
        assertTrue(hub().contains("<b>Tasks</b><span>3 open</span></a>"))
    }

    @Test
    fun hubTasksLineSaysNothingToDoWithNoOpenTasks() {
        counts = TaskCounts(0, 0, 0, 0, 0)
        assertTrue(hub().contains("<b>Tasks</b><span>Nothing to do.</span></a>"))
    }

    @Test
    fun hubTasksLineAddsTheHabitsLeftAfterTheTasks() {
        counts = TaskCounts(all = 6, today = 2, thisWeek = 3, thisSprint = 4, thisMonth = 5, habitsLeft = 2)
        assertTrue(hub().contains("<b>Tasks</b><span>6 open · 2 today · 2 habits left</span></a>"))
    }

    @Test
    fun hubTasksLineSaysOneHabitLeftInTheSingular() {
        counts = TaskCounts(all = 6, today = 0, thisWeek = 3, thisSprint = 4, thisMonth = 5, habitsLeft = 1)
        assertTrue(hub().contains("<b>Tasks</b><span>6 open · 1 habit left</span></a>"))
    }

    @Test
    fun hubTasksLineShowsOnlyTheHabitsWithNoOpenTasks() {
        counts = TaskCounts(all = 0, today = 0, thisWeek = 0, thisSprint = 0, thisMonth = 0, habitsLeft = 2)
        val html = hub()
        assertTrue(html.contains("<b>Tasks</b><span>2 habits left</span></a>"))
        assertFalse(html.contains("Nothing to do."))
    }

    @Test
    fun hubTasksLineIsUnchangedWithNoHabitsLeft() {
        counts = TaskCounts(all = 6, today = 2, thisWeek = 3, thisSprint = 4, thisMonth = 5, habitsLeft = 0)
        assertTrue(hub().contains("<b>Tasks</b><span>6 open · 2 today</span></a>"))
        counts = TaskCounts(all = 0, today = 0, thisWeek = 0, thisSprint = 0, thisMonth = 0, habitsLeft = 0)
        assertTrue(hub().contains("<b>Tasks</b><span>Nothing to do.</span></a>"))
    }

    @Test
    fun hubTasksLineIsLeftOutWhenTheCountsAreUnavailable() {
        counts = null
        assertTrue(hub().contains("""<a class="choice" href="/tasks"><b>Tasks</b></a>"""))
    }

    @Test
    fun filesOpensAtTheNewAddress() {
        val cookie = signIn()
        val root = get("/files", cookie)
        assertEquals(200, root.status)
        val rootHtml = root.bodyText()
        assertTrue(rootHtml.contains("<title>Files · E-Ink Launcher</title>"))
        assertTrue(rootHtml.contains("""<span aria-current="page">Storage</span>"""))
        assertTrue(rootHtml.contains("""href="/files?path=Books""""))

        val books = get("/files?path=Books", cookie)
        assertEquals(200, books.status)
        val html = books.bodyText()
        assertTrue(html.contains("<title>Books · E-Ink Launcher</title>"))
        assertTrue(html.contains("""<a href="/files">Storage</a>"""))
        assertTrue(html.contains("""href="/files?path=Books/Calibre""""))
    }

    @Test
    fun filesAndTasksPagesStartWithTheTopLine() {
        val cookie = signIn()
        val root = get("/files", cookie).bodyText()
        val files = get("/files?path=Books", cookie).bodyText()
        val tasks = get("/tasks", cookie).bodyText()
        assertTrue(root.contains(filesLine))
        assertTrue(files.contains(filesLine))
        assertTrue(tasks.contains(tasksLine))
        assertFalse(files.contains("› Tasks"))
        val trail = files.indexOf("""<nav class="trail"""")
        assertTrue(trail >= 0)
        assertTrue(files.indexOf(filesLine) in 0 until trail)
        assertFalse(files.contains("Live"))
        assertFalse(tasks.contains("Live"))
    }

    /** The Tasks pages add their own style; the others keep theirs. Both are allowed by hash, and nothing else. */
    @Test
    fun tasksPageStyleIsAllowedByTheContentSecurityPolicyAndTheOtherPagesKeepTheirs() {
        val cookie = signIn()
        fun style(target: String): Pair<String, String> {
            val response = get(target, cookie)
            val css = Regex("<style>(.*?)</style>", RegexOption.DOT_MATCHES_ALL).find(response.bodyText())!!.groupValues[1]
            val hash = "'sha256-" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(css.toByteArray())) + "'"
            return css to hash
        }
        val (hubCss, hubHash) = style("/")
        val (filesCss, _) = style("/files")
        val (tasksCss, tasksHash) = style("/tasks")
        assertEquals(hubCss, filesCss)
        assertTrue(tasksCss.startsWith(hubCss))
        assertFalse(hubCss.contains(".tasks-page"))
        assertTrue(tasksCss.contains(".tasks-page"))
        val csp = get("/tasks", cookie).header("Content-Security-Policy")!!
        // The third style is a Habit tracker's page (LanHabitsTest).
        assertTrue(csp, csp.contains("style-src $hubHash $tasksHash '"))
    }

    @Test
    fun tasksWithoutProjectsSaysSo() {
        val response = get("/tasks", signIn())
        assertEquals(200, response.status)
        val html = response.bodyText()
        assertTrue(html.contains("<title>Tasks · E-Ink Launcher</title>"))
        assertTrue(html.contains("""<h1 class="trail">Tasks</h1>"""))
        assertTrue(html.contains("""<p class="empty">No projects yet.</p>"""))
        assertFalse(html.contains("coming soon"))
        assertFalse(html.contains("<form"))
    }

    /**
     * PR #97 review: a tasks file that cannot be read leaves the hub's Tasks line out. The counts read then (home's)
     * come from the empty defaults the repository shows while it retries, which would say "Nothing to do.".
     */
    @Test
    fun hubLeavesTheTasksLineOutWhenTheTasksFileCannotBeRead() {
        val unreadable = LanRouter(
            SharedStorage(root),
            auth,
            LanPages("E-Ink Launcher", clock),
            taskCounts = { TaskCounts(0, 0, 0, 0, 0) },
            tasks = TasksRepository(MemoryStore(failing = true)),
        ) { it == HOST }
        fun send(target: String, cookie: String?) =
            unreadable.handle(rawRequest("GET", target, HOST, listOfNotNull(cookie?.let { "Cookie" to it })), {}, onActive = {})
        val cookie = signIn()

        val hub = send("/", cookie)
        assertEquals(200, hub.status)
        val html = hub.bodyText()
        assertTrue(html.contains("""<a class="choice" href="/tasks"><b>Tasks</b></a>"""))
        assertFalse(html.contains("Nothing to do."))

        val tasks = send("/tasks", cookie)
        assertEquals(503, tasks.status)
        assertTrue(tasks.bodyText().contains("Tasks can&#39;t be read on the phone right now. Try again in a moment."))
        assertFalse(tasks.bodyText().contains("No projects yet."))
    }

    @Test
    fun hubWaitsForAStalledTasksFileNoLongerThanForItsCounts() {
        val stalled = LanRouter(
            SharedStorage(root),
            auth,
            LanPages("E-Ink Launcher", clock),
            taskCounts = { TaskCounts(0, 0, 0, 0, 0) },
            tasks = TasksRepository(StalledStore()),
        ) { it == HOST }
        val cookie = signIn()

        val started = System.nanoTime()
        val hub = stalled.handle(rawRequest("GET", "/", HOST, listOf("Cookie" to cookie)), {}, onActive = {})
        val waitedMs = (System.nanoTime() - started) / 1_000_000

        assertEquals(200, hub.status)
        assertTrue(hub.bodyText().contains("""<a class="choice" href="/tasks"><b>Tasks</b></a>"""))
        assertFalse(hub.bodyText().contains("Nothing to do."))
        // The hub's counts give up after 2 s (AppContainer); the tasks file read in front of them must not wait longer.
        assertTrue("waited $waitedMs ms", waitedMs in 1_900L until 4_000L)
    }

    @Test
    fun oldFolderLinksRedirectToTheSameFolder() {
        val cookie = signIn()
        fun location(target: String): String {
            val response = get(target, cookie)
            assertEquals(target, 303, response.status)
            return response.header("Location")!!
        }
        assertEquals("/files?path=Books/The%20Hobbit", location("/?path=Books/The%20Hobbit"))
        assertEquals("/files?path=Books", location("/?path=Books"))
        val empty = location("/?path=")
        assertEquals("/files?path=", empty)
        val page = get(empty, cookie)
        assertEquals(200, page.status)
        assertTrue(page.bodyText().contains("""<span aria-current="page">Storage</span>"""))
        assertEquals("/files?path=Books&sel=abc", location("/?path=Books&sel=abc"))
    }

    @Test
    fun oldActionLinksStillWork() {
        val cookie = signIn()
        assertEquals(200, get("/download?path=Books/Dune.epub", cookie).status)
        val rename = get("/rename?path=Books&item=Dune.epub", cookie)
        assertEquals(200, rename.status)
        assertTrue(rename.bodyText().contains("""href="/files?path=Books""""))
        val created = sameOriginPost("/new-folder?path=Books", cookie, "name=Comics")
        assertEquals(303, created.status)
        assertEquals("/files?path=Books", created.header("Location"))
        assertTrue(File(root, "Books/Comics").isDirectory)
    }

    @Test
    fun newRoutesAreGetOnly() {
        val cookie = signIn()
        listOf("/", "/files", "/tasks").forEach {
            val response = sameOriginPost(it, cookie)
            assertEquals(it, 405, response.status)
            assertEquals(it, "GET", response.header("Allow"))
        }
    }

    @Test
    fun signedOutNewRoutesShowThePinAndReturnThere() {
        val root = get("/")
        assertEquals(200, root.status)
        val rootHtml = root.bodyText()
        assertTrue(rootHtml.contains("<h1>E-Ink Launcher</h1>"))
        assertTrue(rootHtml.contains("<title>E-Ink Launcher</title>"))
        assertTrue(rootHtml.contains("""name="next" value="/""""))
        assertFalse(rootHtml.contains("Choose what to work on."))

        val files = get("/files")
        assertEquals(200, files.status)
        assertTrue(files.bodyText().contains("""name="next" value="/files""""))
        assertFalse(files.bodyText().contains("Books"))

        val folder = get("/files?path=Books")
        assertEquals(200, folder.status)
        assertTrue(folder.bodyText().contains("""name="next" value="/files?path=Books""""))
        assertFalse(folder.bodyText().contains("Calibre"))

        val tasks = get("/tasks")
        assertEquals(200, tasks.status)
        assertTrue(tasks.bodyText().contains("""name="next" value="/tasks""""))
        assertFalse(tasks.bodyText().contains("coming soon"))

        val old = get("/?path=Books/The%20Hobbit")
        assertEquals(200, old.status)
        assertTrue(old.bodyText().contains("""name="next" value="/files?path=Books/The%20Hobbit""""))
    }

    @Test
    fun noPageNamesTheDevice() {
        val cookie = signIn()
        listOf(
            get("/").bodyText(),
            get("/", cookie).bodyText(),
            get("/files", cookie).bodyText(),
            get("/files?path=Books", cookie).bodyText(),
            get("/tasks", cookie).bodyText(),
        ).forEach { assertFalse(it, it.contains("hibreak", ignoreCase = true)) }
        val missing = get("/files?path=Missing", cookie)
        val missingHtml = missing.bodyText()
        assertFalse(missingHtml, missingHtml.contains("hibreak", ignoreCase = true))
        assertTrue(missingHtml.contains("<title>E-Ink Launcher</title>"))
        assertTrue(missingHtml.contains("<h1>E-Ink Launcher</h1>"))
    }

    @Test
    fun signInReturnsToTheNewPages() {
        val cookie = signIn()
        fun next(target: String) = postPin("000000", next = target, cookie = cookie).header("Location")
        assertEquals("/files?path=Books", next("/files?path=Books"))
        assertEquals("/files", next("/files"))
        assertEquals("/tasks", next("/tasks"))
        assertEquals("/?path=Books", next("/?path=Books"))
        assertEquals("/", next("/filesystem"))
        assertEquals("/", next("//evil.example/files"))
        assertEquals("/", next("/tasks/../files"))
    }

    @Test
    fun signedOutRequestsToNewRoutesAreNotActivity() {
        listOf("/", "/files", "/files?path=Books", "/tasks", "/?path=Books").forEach { get(it) }
        listOf("/", "/files", "/tasks").forEach { sameOriginPost(it) }
        assertEquals(0, active)
    }

    @Test
    fun signedInRequestsToNewRoutesAreActivity() {
        val cookie = signIn()
        active = 0
        listOf("/", "/files", "/tasks", "/?path=Books").forEach { get(it, cookie) }
        assertEquals(4, active)
    }

    @Test
    fun hubOpensWithoutTheTasksLineWhenTheCountsSupplierThrows() {
        val throwing = LanRouter(
            SharedStorage(root),
            auth,
            LanPages("E-Ink Launcher", clock),
            taskCounts = { throw IllegalStateException("unreadable") },
        ) { it == HOST }
        val cookie = signInThrough(throwing)
        val response = getThrough(throwing, "/", cookie)
        assertEquals(200, response.status)
        val html = response.bodyText()
        assertTrue(filesChoice.containsMatchIn(html))
        assertTrue(html.contains("""<a class="choice" href="/tasks"><b>Tasks</b></a>"""))
        assertFalse(html.contains("<b>Tasks</b><span>"))
    }

    @Test
    fun oldFolderLinkRedirectKeepsHeaderBreaksEncodedAndOtherHostsUnderFiles() {
        val cookie = signIn()
        val breaks = get("/?path=Books%0D%0AX-A:%20b", cookie)
        assertEquals(303, breaks.status)
        val breakLocation = breaks.header("Location")!!
        assertTrue(breakLocation, breakLocation.startsWith("/files?"))
        assertFalse(breakLocation, breakLocation.contains('\r') || breakLocation.contains('\n'))
        assertTrue(breakLocation, breakLocation.contains("%0D%0A"))

        val hosts = get("/?path=%2F%2Fevil.example", cookie)
        assertEquals(303, hosts.status)
        val hostLocation = hosts.header("Location")!!
        assertFalse(hostLocation, hostLocation.startsWith("//"))
        assertTrue(hostLocation, hostLocation.startsWith("/files?path="))
        assertEquals("/files?path=//evil.example", hostLocation)
    }

    @Test
    fun signedInHubAndTasksCarryTheCspAndNoStoreHeaders() {
        val cookie = signIn()
        listOf("/", "/tasks").forEach {
            val response = get(it, cookie)
            assertEquals(it, 200, response.status)
            assertEquals(it, "no-store", response.header("Cache-Control"))
            assertTrue(it, response.header("Content-Security-Policy")?.startsWith("default-src 'none'") == true)
        }
    }

    private fun signInThrough(target: LanRouter): String {
        val body = "pin=${UrlCoding.encode("482913", keepSlash = false)}&next=${UrlCoding.encode("/", keepSlash = false)}"
        val response = target.handle(
            rawRequest(
                "POST",
                "/signin",
                HOST,
                listOf("Content-Type" to "application/x-www-form-urlencoded", "Origin" to "http://$HOST"),
                body,
            ),
        )
        return cookieNamed(response, LanRouter.SESSION_COOKIE)!!.substringBefore(';')
    }

    private fun getThrough(target: LanRouter, path: String, cookie: String): HttpResponse =
        target.handle(rawRequest("GET", path, HOST, listOf("Cookie" to cookie)))

    private companion object {
        const val HOST = "192.168.1.5:8080"
    }
}
