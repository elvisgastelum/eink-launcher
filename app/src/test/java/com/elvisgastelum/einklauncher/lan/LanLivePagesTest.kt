package com.elvisgastelum.einklauncher.lan

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/** Which pages are live, what their script and policy allow, and what makes a page out of date. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanLivePagesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var site: TasksSite
    private lateinit var cookie: String
    private val root by lazy { temp.newFolder("shared") }
    private var filesChanged = 0
    private var watched: LiveWatch? = null
    private val router by lazy {
        val storage = SharedStorage(root)
        LanRouter(
            storage,
            site.auth,
            LanPages("E-Ink Launcher", site.clock),
            tasks = site.repository,
            live = LanLivePages(storage, site.repository, site.clock),
            onFilesChanged = { filesChanged++ },
        ) { it == TasksSite.HOST }
    }

    @Before
    fun setUp() {
        site = TasksSite(temp.root)
        cookie = site.signIn()
    }

    @After
    fun tearDown() = site.close()

    private fun get(target: String, signedIn: Boolean = true): HttpResponse {
        val headers = if (signedIn) listOf("Cookie" to cookie) else emptyList()
        return router.handle(rawRequest("GET", target, TasksSite.HOST, headers), {}, onActive = {}, onLive = { watched = it; true })
    }

    private fun post(target: String, vararg fields: Pair<String, String>): HttpResponse = router.handle(
        rawRequest(
            "POST",
            target,
            TasksSite.HOST,
            listOf("Cookie" to cookie, "Content-Type" to "application/x-www-form-urlencoded", "Origin" to "http://${TasksSite.HOST}"),
            TasksSite.form(*fields),
        ),
    )

    private fun attribute(name: String, html: String): String? = Regex("$name=\"([^\"]*)\"").find(html)?.groupValues?.get(1)

    private fun revision(target: String): String = attribute("data-rev", get(target).bodyText())!!

    private fun HttpResponse.policy() = headerValues("Content-Security-Policy").single()

    private fun hash(text: String) =
        "'sha256-" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(text.toByteArray())) + "'"

    @Test
    fun everyPageHasTheLiveScriptUnderAPolicyThatNamesEveryScriptAndStyleByHash() {
        val work = site.seed { createProject(name = "Work", type = ProjectType.DEVELOPMENT)!! }
        val habits = site.seed { createProject(name = "Habits", type = ProjectType.HABIT_TRACKER)!! }
        val pages = listOf("/", "/files", "/tasks", "/tasks?project=$work", "/tasks?project=$work&view=list", "/tasks?project=$habits") +
            listOf("epics", "stats").map { "/tasks?project=$work&view=$it" }
        for (target in pages) {
            val page = get(target)
            val html = page.bodyText()
            val policy = page.policy()
            assertTrue(target, html.contains("data-live=\"/live?page="))
            for (script in Regex("<script[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL).findAll(html)) {
                assertTrue(target, policy.substringAfter("script-src ").substringBefore(';').contains(hash(script.groupValues[1])))
            }
            for (style in Regex("<style>(.*?)</style>", RegexOption.DOT_MATCHES_ALL).findAll(html)) {
                assertTrue(target, policy.substringAfter("style-src ").substringBefore(';').contains(hash(style.groupValues[1])))
            }
            assertEquals("only this site: $policy", "'self'", policy.substringAfter("connect-src "))
            assertTrue(policy, policy.startsWith("default-src 'none'; "))
            assertFalse(policy, policy.contains("unsafe"))
            assertFalse("no Live sign without the script", html.substringBefore("<script data-live").contains("class=\"live"))
        }
    }

    @Test
    fun pagesThatAreNotLiveKeepTheStricterPolicyAndHaveNoScript() {
        for (page in listOf(get("/", signedIn = false), get("/files?path=Nope"), get("/nowhere"), get("/tasks?project=99"))) {
            assertFalse(page.bodyText().contains("data-live"))
            assertFalse(page.policy(), page.policy().contains("connect-src"))
        }
    }

    @Test
    fun aDialogKeepsItsConnectionButIsNeverRefreshed() {
        val home = site.seed { createProject(name = "Home", type = ProjectType.SIMPLE_LIST)!! }
        val task = site.seed { add(text = "Milk", projectId = home)!! }
        val work = site.seed { createProject(name = "Work", type = ProjectType.DEVELOPMENT)!! }
        val epic = site.seed { createEpic(work, "Hub launch")!! }
        val dialogs = listOf("/new-folder?path=", "/tasks/edit?project=$home&task=$task", "/tasks/delete?project=$home&task=$task") +
            listOf("epic-new?project=$work", "epic-edit?project=$work&epic=$epic", "epic-delete?project=$work&epic=$epic").map { "/tasks/$it&view=epics" }
        for (target in dialogs) {
            val html = get(target).bodyText()
            assertTrue(target, html.contains("role=\"dialog\"") || html.contains("class=\"editing"))
            assertEquals(target, "/live?page=dialog", attribute("data-live", html))
            assertFalse(target, html.contains("data-rev=\"none\" data-refresh"))
        }
        assertTrue(get("/tasks?project=$home").bodyText().contains("\" data-refresh>"))
    }

    @Test
    fun aFolderNameInTheConnectionsAddressIsEncodedAndComesBackAsItWas() {
        val name = "R&D \"2026\" <x>"
        File(root, name).mkdirs()
        val page = get("/files?path=" + com.elvisgastelum.einklauncher.lan.http.UrlCoding.encode(name)).bodyText()
        val address = attribute("data-live", page)!!.replace("&amp;", "&")
        assertFalse(address, address.any { it in "\"<> " })

        assertEquals(200, get("$address&rev=" + attribute("data-rev", page)).status)
        assertEquals("the same folder", watched!!.known, watched!!.revision())
        File(root, "$name/new").writeText("x")
        assertNotEquals(watched!!.known, watched!!.revision())
    }

    @Test
    fun aConnectionThatDoesNotSayWhatItWaitsForIsRefused() {
        assertEquals(404, get("/live").status)
        assertEquals(404, get("/live?page=tasks").status)
        assertEquals(404, get("/live?page=other&rev=x").status)
        assertEquals(405, post("/live?page=tasks&rev=x").status)
        assertNull(watched)
    }

    @Test
    fun aConnectionStopsBeingAllowedWhenItsSessionEnds() {
        get("/live?page=tasks&rev=x")
        assertTrue(watched!!.isAllowed())
        site.auth.endAllSessions()

        assertFalse(watched!!.isAllowed())
    }

    @Test
    fun aPagesOwnChangeComesBackUpToDateSoItDoesNotRefreshAgain() {
        val home = site.seed { createProject(name = "Home", type = ProjectType.SIMPLE_LIST)!! }
        val before = revision("/tasks?project=$home")
        assertEquals(303, post("/tasks/add?project=$home", "text" to "Milk").status)
        val after = revision("/tasks?project=$home")
        assertNotEquals(before, after)

        get("/live?page=tasks&rev=$after")
        assertEquals(after, watched!!.revision())
    }

    @Test
    fun theTabUsedOnThePhoneIsNoChangeForTheComputer() {
        val before = revision("/tasks")
        site.seed { setLastTab(TaskFilter.TODAY) }

        assertEquals(before, revision("/tasks"))
    }

    @Test
    fun aRunningTimerMakesATasksPageOutOfDateOnlyOnceAMinute() {
        val work = site.seed { createProject(name = "Work", type = ProjectType.DEVELOPMENT)!! }
        val task = site.seed { add(text = "Report", projectId = work, state = DevelopmentState.TO_DO)!! }
        val still = revision("/tasks")
        site.clock.now = site.clock.now.plusSeconds(300)
        assertEquals("no timer, no refresh", still, revision("/tasks"))

        site.seed { startTimer(task) }
        val running = revision("/tasks")
        val hub = revision("/")
        site.clock.now = site.clock.now.plusSeconds(59)
        assertEquals(running, revision("/tasks"))
        site.clock.now = site.clock.now.plusSeconds(1)
        assertNotEquals(running, revision("/tasks"))
        assertEquals("the hub shows no minutes", hub, revision("/"))
    }

    @Test
    fun aNewDayMakesATasksPageAndTheHubOutOfDate() {
        val tasks = revision("/tasks")
        val hub = revision("/")
        site.clock.now = site.clock.now.plusSeconds(24 * 3_600)

        assertNotEquals(tasks, revision("/tasks"))
        assertNotEquals(hub, revision("/"))
    }

    @Test
    fun everyFileActionSignalsAndReadingDoesNot() {
        post("/new-folder?path=", "name" to "Books")
        post("/rename?path=", "item" to "Books", "name" to "Novels")
        post("/delete?path=", "item" to "Novels", "files" to "0")
        assertEquals(3, filesChanged)
        get("/files")
        get("/rename?path=&item=Novels")

        assertEquals(3, filesChanged)
    }

    @Test
    fun aFoldersRevisionFollowsItsEntriesAndNeverNamesThem() {
        val storage = SharedStorage(root)
        val seen = mutableListOf(storage.revision(""))
        fun changed(what: String, change: () -> Unit) {
            change()
            val now = storage.revision("")
            assertFalse("$what gives a new revision", now in seen)
            assertEquals(now, storage.revision(""))
            seen += now
        }
        val file = File(root, "Dune.epub")
        changed("a new file") { file.writeText("sand") }
        changed("a bigger file") { file.writeText("more sand").also { file.setLastModified(1_000_000_000_000) } }
        changed("another date") { file.setLastModified(1_100_000_000_000) }
        changed("another name") { file.renameTo(File(root, "Dune 2.epub")) }
        changed("a file gone") { File(root, "Dune 2.epub").delete().also { File(root, "Other").mkdirs() } }
        assertTrue(seen.none { it.contains("Dune") })
    }

    @Test
    fun anUploadStillArrivingIsNoChange() {
        val storage = SharedStorage(root)
        val before = storage.revision("")
        File(root, ".lan-upload-0123456789abcdef.part").writeText("half")

        assertEquals(before, storage.revision(""))
    }

    @Test
    fun foldersThePagesHideOrCannotShowGiveNothingAway() {
        File(root, "Android/data/com.example.app").mkdirs()
        val storage = SharedStorage(root)
        val hidden = storage.revision("Android/data")
        File(root, "Android/data/com.example.other").mkdirs()

        assertEquals(hidden, storage.revision("Android/data"))
        assertEquals(-1L, storage.glance("Android/data"))
        assertEquals(-1L, storage.glance("../outside"))
        assertEquals(storage.revision("Nope"), storage.revision("../outside"))
    }

    @Test
    fun aVeryLargeFolderIsComparedByItsNumberAndDateOnly() {
        val many = File(root, "Many").apply { mkdirs() }
        repeat(SharedStorage.MAX_COMPARED_ENTRIES + 1) { File(many, "$it").createNewFile() }
        val storage = SharedStorage(root)
        val before = storage.revision("Many")
        File(many, "7").writeText("grew")
        assertEquals("a file that only grew is not seen", before, storage.revision("Many"))
        File(many, "one more").createNewFile()

        assertNotEquals(before, storage.revision("Many"))
    }

    @Test
    fun aFileServerWithoutTasksStillHasALiveHubAndFolders() {
        val storage = SharedStorage(root)
        val files = LanRouter(storage, site.auth, LanPages("E", site.clock), live = LanLivePages(storage, null, site.clock)) { it == TasksSite.HOST }
        for (target in listOf("/", "/files")) {
            assertTrue(files.handle(rawRequest("GET", target, TasksSite.HOST, listOf("Cookie" to cookie))).bodyText().contains("data-live"))
        }
    }
}
