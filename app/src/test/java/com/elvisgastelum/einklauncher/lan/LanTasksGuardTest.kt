package com.elvisgastelum.einklauncher.lan

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The Tasks routes sit behind the same guards as the file routes: a known Host, the PIN session, and for every change
 * a same-origin POST. Without a session every route ends on the PIN page and nothing changes.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanTasksGuardTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var site: TasksSite
    private var inbox = 0L
    private var shop = 0L
    private var checklist = 0L
    private var task = 0L
    private var bought = 0L
    private var work = 0L
    private var card = 0L
    private var epic = 0L

    @Before
    fun setUp() {
        site = TasksSite(temp.root)
        inbox = site.projects().single { it.type == ProjectType.TO_DO }.id
        shop = site.seed { createProject(name = "Groceries", type = ProjectType.SHOPPING)!! }
        checklist = site.seed { createProject(name = "Trip", type = ProjectType.CHECKLIST)!! }
        task = site.seed { add(text = "Pay rent", projectId = inbox)!! }
        bought = site.seed { add(text = "Milk", projectId = shop)!! }
        site.seed { setDone(bought, true) }
        work = site.seed { createProject(name = "Work", type = ProjectType.DEVELOPMENT)!! }
        card = site.seed { add(text = "Pay rent too", projectId = work)!! }
        epic = site.seed { createEpic(work, "Hub", "Goal")!! }
    }

    @After
    fun tearDown() = site.close()

    /** Every write route, with the query and form a page of this site sends. */
    private val writes: List<Pair<String, Array<Pair<String, String>>>>
        get() = listOf(
            "/tasks/add?project=$inbox" to arrayOf("text" to "Hacked"),
            "/tasks/done?project=$inbox&task=$task" to arrayOf("done" to "1"),
            "/tasks/edit?project=$inbox&task=$task" to arrayOf("text" to "Hacked"),
            "/tasks/date?project=$inbox&task=$task" to arrayOf("date" to "2026-12-11"),
            "/tasks/priority?project=$inbox&task=$task" to arrayOf("priority" to "high"),
            "/tasks/delete?project=$inbox&task=$task" to arrayOf("confirm" to "1"),
            "/tasks/clear-checked?project=$shop" to arrayOf("confirm" to "1"),
            "/tasks/reset?project=$checklist" to arrayOf("confirm" to "1"),
            "/tasks/date?project=$checklist" to arrayOf("date" to "2026-12-19"),
            "/tasks/move?project=$work&task=$card" to arrayOf("from" to "to_do", "state" to "done"),
            "/tasks/add?project=$work" to arrayOf("text" to "Hacked"),
            "/tasks/edit?project=$work&task=$card" to arrayOf("text" to "Hacked"),
            "/tasks/delete?project=$work&task=$card" to arrayOf("confirm" to "1"),
            "/tasks/epic-new?project=$work&view=epics" to arrayOf("name" to "Hacked"),
            "/tasks/epic-edit?project=$work&view=epics&epic=$epic" to arrayOf("name" to "Hacked", "goal" to ""),
            "/tasks/epic-delete?project=$work&view=epics&epic=$epic" to arrayOf("confirm" to "1"),
        )

    /** Every page: the list, and each dialog. */
    private val pages: List<String>
        get() = listOf(
            "/tasks",
            "/tasks?project=$inbox&tab=today",
            "/tasks/edit?project=$inbox&task=$task",
            "/tasks/date?project=$inbox&task=$task&month=2026-12&pick=2026-12-19",
            "/tasks/priority?project=$inbox&task=$task",
            "/tasks/delete?project=$inbox&task=$task",
            "/tasks/clear-checked?project=$shop",
            "/tasks/reset?project=$checklist",
            "/tasks?project=$work",
            "/tasks?project=$work&view=list",
            "/tasks?project=$work&view=backlog",
            "/tasks/edit?project=$work&task=$card&view=list",
            "/tasks?project=$work&view=epics",
            "/tasks?project=$work&view=stats&by=epic",
            "/tasks/epic-new?project=$work&view=epics",
            "/tasks/epic-edit?project=$work&view=epics&epic=$epic",
            "/tasks/epic-delete?project=$work&view=epics&epic=$epic",
        )

    private fun stored(): Pair<List<Task>, String> = site.tasks() to site.projects().toString()

    private fun isPinPage(response: HttpResponse): Boolean =
        response.bodyText().let { it.contains("""<form id="pin-form" method="post" action="/signin">""") && !it.contains("Pay rent") }

    @Test
    fun everyPageWithoutASessionShowsThePinAndReturnsThere() {
        pages.forEach { target ->
            val response = site.get(target)
            assertEquals(target, 200, response.status)
            assertTrue(target, isPinPage(response))
            // Sign-in comes back to the same page, with its query.
            assertTrue(target, response.bodyText().contains("""name="next" value="${LanPages.escape(target)}""""))
        }
    }

    @Test
    fun everyWriteWithoutASessionChangesNothingAndEndsOnThePinPage() {
        val before = stored()
        writes.forEach { (target, fields) ->
            val response = site.post(target, null, *fields)
            assertEquals(target, 303, response.status)
            val location = response.header("Location")!!
            val project = Regex("project=(\\d+)").find(target)!!.groupValues[1]
            val view = if ("view=epics" in target) "&view=epics" else ""
            assertEquals(target, "/tasks?project=$project$view", location)
            val notice = response.headerValues("Set-Cookie").single { it.startsWith("${LanRouter.NOTICE_COOKIE}=") }.substringBefore(';')
            val page = site.get(location, notice)
            assertTrue(target, isPinPage(page))
            assertTrue(target, page.bodyText().contains("You were signed out, so nothing changed."))
        }
        assertEquals(before, stored())
    }

    @Test
    fun postOnlyRoutesOpenedWithoutASessionGoToThePinPage() {
        listOf("/tasks/add?project=$inbox", "/tasks/done?project=$inbox&task=$task", "/tasks/move?project=$work&task=$card").forEach { target ->
            val response = site.get(target)
            assertEquals(target, 303, response.status)
            assertEquals(target, "/", response.header("Location"))
            assertTrue(target, isPinPage(site.get("/")))
        }
    }

    @Test
    fun aWriteFromAnotherSiteIsRefusedSignedInOrNot() {
        val cookie = site.signIn()
        val before = stored()
        writes.forEach { (target, fields) ->
            assertEquals(target, 403, site.post(target, cookie, *fields, origin = "http://evil.example").status)
            assertEquals(target, 403, site.post(target, cookie, *fields, origin = "https://${TasksSite.HOST}").status)
            val crossSite = site.send(
                "POST",
                target,
                cookie,
                TasksSite.form(*fields),
                listOf("Content-Type" to "application/x-www-form-urlencoded", "Sec-Fetch-Site" to "cross-site"),
            )
            assertEquals(target, 403, crossSite.status)
            // Signed out, a change from elsewhere gets no notice: it only goes to the hub's PIN page.
            val signedOut = site.post(target, null, *fields, origin = "http://evil.example")
            assertEquals(target, 303, signedOut.status)
            assertEquals(target, "/", signedOut.header("Location"))
            assertTrue(target, signedOut.headerValues("Set-Cookie").none { it.startsWith("${LanRouter.NOTICE_COOKIE}=") })
        }
        assertEquals(before, stored())
    }

    @Test
    fun anUnknownHostGetsNothingSignedInOrNot() {
        val cookie = site.signIn()
        val before = stored()
        pages.forEach { target ->
            assertEquals(target, 400, site.get(target, cookie, host = "evil.example").status)
            assertEquals(target, 400, site.get(target, host = "evil.example").status)
        }
        writes.forEach { (target, fields) ->
            val response = site.send(
                "POST",
                target,
                cookie,
                TasksSite.form(*fields),
                listOf("Content-Type" to "application/x-www-form-urlencoded", "Origin" to "http://evil.example"),
                host = "evil.example",
            )
            assertEquals(target, 400, response.status)
        }
        assertEquals(before, stored())
    }

    @Test
    fun changesAreAcceptedOnlyAsPostAndPagesOnlyAsGet() {
        val cookie = site.signIn()
        listOf("/tasks/add?project=$inbox", "/tasks/done?project=$inbox&task=$task", "/tasks/move?project=$work&task=$card").forEach { target ->
            val response = site.get(target, cookie)
            assertEquals(target, 405, response.status)
            assertEquals(target, "POST", response.header("Allow"))
        }
        val list = site.post("/tasks?project=$inbox", cookie, "text" to "Hacked")
        assertEquals(405, list.status)
        assertEquals("GET", list.header("Allow"))
        assertFalse(site.tasks().any { it.text == "Hacked" })
    }

    @Test
    fun signInReturnsOnlyToTasksPagesThatChangeNothing() {
        val cookie = site.signIn()
        fun next(target: String): String? =
            site.post("/signin", cookie, "pin" to "000000", "next" to target).header("Location")
        listOf(
            "/tasks?project=$inbox&tab=today",
            "/tasks/edit?project=$inbox&task=$task",
            "/tasks/date?project=$inbox&task=$task&month=2026-12&pick=2026-12-19",
            "/tasks/reset?project=$checklist",
            "/tasks/epic-edit?project=$work&view=epics&epic=$epic",
        ).forEach { assertEquals(it, it, next(it)) }
        listOf(
            "/tasks/add?project=$inbox",
            "/tasks/done?project=$inbox&task=$task",
            "/tasks/move?project=$work&task=$card",
            "/tasks/date",
            "/tasks?project=1\r\nSet-Cookie: x=y",
            "/tasks/../files",
            "//evil.example/tasks?project=1",
            "/tasksx?project=1",
        ).forEach { assertEquals(it, "/", next(it)) }
    }
}
