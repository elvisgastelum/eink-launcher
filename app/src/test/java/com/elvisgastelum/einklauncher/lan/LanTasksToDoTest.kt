package com.elvisgastelum.einklauncher.lan

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate

/**
 * The To-do pages of the LAN site (designs 31 to 31e): Add with the tab's date, the All, Today and This week lists, the
 * date and priority dialogs, Done last, Edit and Delete, and that a write from the computer leaves the rest of the
 * stored file byte for byte as it was. Robolectric: the codecs use org.json.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanTasksToDoTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val extraJobs = mutableListOf<Job>()
    private var site: TasksSite? = null

    @After
    fun close() {
        site?.close()
        runBlocking { extraJobs.forEach { it.cancelAndJoin() } }
    }

    private fun site(store: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>? = null): TasksSite =
        TasksSite(temp.root, store).also { site = it }

    private fun HttpResponse.html(): String = bodyText()

    /** The task names of the rows of a page, in order (the edit row has none). */
    private fun names(html: String): List<String> =
        Regex("""<td class="n">(?:<b class="bang" aria-hidden="true">!</b><span class="vh">High priority: </span>)?([^<]*)</td>""")
            .findAll(html).map { it.groupValues[1] }.toList()

    private fun openPart(html: String) = html.substringBefore("""<h2 class="section" id="done">""")

    private fun donePart(html: String) = html.substringAfter("""<h2 class="section" id="done">""", "")

    private fun redirectsTo(response: HttpResponse, location: String) {
        assertEquals(303, response.status)
        assertEquals(location, response.header("Location"))
    }

    // Add

    @Test
    fun addStoresAMediumTaskWithTheDateOfTheTabTheListIsOn() {
        val site = site()
        val cookie = site.signIn()

        redirectsTo(site.post("/tasks/add?project=1", cookie, "text" to "Pay rent"), "/tasks?project=1")
        val all = site.tasks().single()
        assertEquals("Pay rent", all.text)
        assertNull(all.dueDate)
        assertEquals(TaskPriority.MEDIUM, all.priority)
        assertEquals(1L, all.projectId)

        redirectsTo(site.post("/tasks/add?project=1&tab=today", cookie, "text" to "Call Ana"), "/tasks?project=1&tab=today")
        val today = site.tasks().single { it.text == "Call Ana" }
        assertEquals(LocalDate.parse("2026-12-10"), today.dueDate)
        assertEquals(TaskPriority.MEDIUM, today.priority)

        redirectsTo(site.post("/tasks/add?project=1&tab=week", cookie, "text" to "Plan trip"), "/tasks?project=1&tab=week")
        val week = site.tasks().single { it.text == "Plan trip" }
        assertEquals(LocalDate.parse("2026-12-13"), week.dueDate)
        assertEquals(3, site.tasks().size)

        val page = site.get("/tasks?project=1", cookie)
        assertEquals(200, page.status)
        assertEquals(listOf("Pay rent", "Call Ana", "Plan trip"), names(page.html()))
    }

    @Test
    fun addWithBlankTextStoresNothing() {
        val site = site()
        val cookie = site.signIn()

        val response = site.post("/tasks/add?project=1", cookie, "text" to "   ")

        assertEquals(400, response.status)
        assertTrue(response.html().contains("Type the task first."))
        assertTrue(site.tasks().isEmpty())
    }

    // The tabs

    @Test
    fun theTabsListWhatTheyDoAndTheShownTabIsMarked() {
        val site = site()
        val cookie = site.signIn()
        site.seed {
            add(text = "Overdue one", dueDate = LocalDate.parse("2026-12-08"))
            add(text = "Today one", dueDate = LocalDate.parse("2026-12-10"))
            add(text = "Saturday one", dueDate = LocalDate.parse("2026-12-12"))
            add(text = "Later one", dueDate = LocalDate.parse("2026-12-20"))
            add(text = "Undated one")
        }

        val all = site.get("/tasks?project=1", cookie).html()
        assertEquals(
            listOf("Overdue one", "Today one", "Saturday one", "Later one", "Undated one"),
            names(openPart(all)),
        )
        assertTrue(all.contains("""<a href="/tasks?project=1" aria-current="page">All</a>"""))
        assertEquals(1, Regex("""aria-current="page"""").findAll(all.substringAfter("""<nav class="tabs"""").substringBefore("</nav>")).count())

        val today = site.get("/tasks?project=1&tab=today", cookie).html()
        assertEquals(listOf("Overdue one", "Today one"), names(openPart(today)))
        assertTrue(today.contains("""<a href="/tasks?project=1&amp;tab=today" aria-current="page">Today</a>"""))
        assertFalse(today.substringAfter("""<nav class="tabs"""").contains("""<a href="/tasks?project=1" aria-current="page">All"""))

        val week = site.get("/tasks?project=1&tab=week", cookie).html()
        assertEquals(listOf("Overdue one", "Today one", "Saturday one"), names(openPart(week)))
        assertTrue(week.contains("""<a href="/tasks?project=1&amp;tab=week" aria-current="page">This week</a>"""))

        assertTrue(all.contains("""<td class="d">Overdue · Dec 8</td>"""))
        assertTrue(all.contains("""<td class="d">Today</td>"""))
        assertTrue(all.contains("""<td class="d">Sat, Dec 12</td>"""))
        assertTrue(all.contains("""<td class="d">Dec 20</td>"""))
        assertTrue(all.contains("""<td class="d"></td>"""))
    }

    // The date

    @Test
    fun theDateDialogOffersTheQuickDaysAndTheMonthAndAPickedDayFillsTheButton() {
        val site = site()
        val cookie = site.signIn()
        val id = site.seed { add(text = "Pay rent")!! }

        val dialog = site.get("/tasks/date?project=1&task=$id", cookie)

        assertEquals(200, dialog.status)
        val html = dialog.html()
        assertTrue(html.contains("""<h2 id="dialog-title">Due date</h2>"""))
        for ((label, value) in listOf("Today" to "2026-12-10", "Tomorrow" to "2026-12-11", "Next Monday" to "2026-12-14", "No date" to "")) {
            assertTrue("$label button", Regex("""<button class="choice-btn[^"]*" type="submit" name="date" value="$value"[^>]*>$label</button>""").containsMatchIn(html))
        }
        assertTrue(html.contains("<span>December 2026</span>"))
        assertTrue(html.contains("""<button class="btn filled" type="submit" disabled>Set</button>"""))
        assertNull(site.task(id)!!.dueDate)

        val picked = site.get("/tasks/date?project=1&task=$id&pick=2026-12-19", cookie).html()
        assertTrue(picked.contains("""<button class="btn filled" type="submit">Set Sat, Dec 19</button>"""))
        assertTrue(picked.contains("""<input type="hidden" name="date" value="2026-12-19">"""))
        assertTrue(picked.contains("""pick=2026-12-19" class="sel" aria-current="date""""))
        assertNull(site.task(id)!!.dueDate)
    }

    @Test
    fun postingADateStoresItAndBlankClearsItAndAnythingElseIsRefused() {
        val site = site()
        val cookie = site.signIn()
        val id = site.seed { add(text = "Pay rent")!! }
        val target = "/tasks/date?project=1&task=$id"

        redirectsTo(site.post(target, cookie, "date" to "2026-12-11"), "/tasks?project=1")
        assertEquals(LocalDate.parse("2026-12-11"), site.task(id)!!.dueDate)
        assertTrue(site.get("/tasks?project=1", cookie).html().contains("""<td class="d">Fri, Dec 11</td>"""))

        redirectsTo(site.post(target, cookie, "date" to ""), "/tasks?project=1")
        assertNull(site.task(id)!!.dueDate)

        site.post(target, cookie, "date" to "2026-12-11")
        for (bad in listOf("2026-13-01", "12/11/2026", "2026-12-1")) {
            val response = site.post(target, cookie, "date" to bad)
            assertEquals(bad, 400, response.status)
            assertTrue(bad, response.html().contains("That date couldn&#39;t be read.") || response.html().contains("That date couldn't be read."))
            assertEquals(bad, LocalDate.parse("2026-12-11"), site.task(id)!!.dueDate)
        }

        val missing = site.post(target, cookie, "other" to "x")
        assertEquals(400, missing.status)
        assertTrue(missing.html().contains("Pick a date."))
        assertEquals(LocalDate.parse("2026-12-11"), site.task(id)!!.dueDate)
    }

    // The priority

    @Test
    fun thePriorityDialogMarksTheCurrentOneAndAPostStoresTheChoice() {
        val site = site()
        val cookie = site.signIn()
        val first = site.seed { add(text = "First")!! }
        val second = site.seed { add(text = "Second")!! }
        val target = "/tasks/priority?project=1&task=$second"

        val dialog = site.get(target, cookie).html()
        assertTrue(dialog.contains("""<h2 id="dialog-title">Priority</h2>"""))
        assertTrue(dialog.contains("""name="priority" value="medium" aria-current="true">Medium</button>"""))
        assertTrue(dialog.contains("""name="priority" value="high">! High</button>"""))
        assertTrue(dialog.contains("""name="priority" value="low">Low</button>"""))
        assertEquals(1, Regex("""aria-current="true"""").findAll(dialog).count())

        redirectsTo(site.post(target, cookie, "priority" to "high"), "/tasks?project=1")
        assertEquals(TaskPriority.HIGH, site.task(second)!!.priority)
        val page = site.get("/tasks?project=1", cookie).html()
        assertTrue(page.contains("""<b class="bang" aria-hidden="true">!</b>"""))
        assertEquals(listOf("Second", "First"), names(page))
        assertTrue(site.get(target, cookie).html().contains("""name="priority" value="high" aria-current="true">! High</button>"""))

        redirectsTo(site.post("/tasks/priority?project=1&task=$first", cookie, "priority" to "low"), "/tasks?project=1")
        assertEquals(TaskPriority.LOW, site.task(first)!!.priority)
        assertTrue(site.get("/tasks?project=1", cookie).html().contains("""<tr class="low">"""))

        val refused = site.post(target, cookie, "priority" to "urgent")
        assertEquals(400, refused.status)
        assertTrue(refused.html().contains("Pick High, Medium or Low."))
        assertEquals(TaskPriority.HIGH, site.task(second)!!.priority)
        assertEquals(TaskPriority.LOW, site.task(first)!!.priority)
    }

    // Done last

    @Test
    fun doneTasksListAfterTheOpenOnesNewestFirstAndAnUntickRestoresOne() {
        val site = site()
        val cookie = site.signIn()
        val a = site.seed { add(text = "Alpha")!! }
        val b = site.seed { add(text = "Beta")!! }
        site.seed { add(text = "Gamma") }

        site.clock.now = Instant.parse("2026-12-09T12:00:00Z")
        redirectsTo(site.post("/tasks/done?project=1&task=$a", cookie, "done" to "1"), "/tasks?project=1")
        site.clock.now = Instant.parse("2026-12-10T11:00:00Z")
        redirectsTo(site.post("/tasks/done?project=1&task=$b", cookie, "done" to "1"), "/tasks?project=1")

        assertEquals(Instant.parse("2026-12-09T12:00:00Z"), site.task(a)!!.doneAt)
        assertEquals(Instant.parse("2026-12-10T11:00:00Z"), site.task(b)!!.doneAt)
        val page = site.get("/tasks?project=1", cookie).html()
        assertEquals(listOf("Gamma"), names(openPart(page)))
        assertTrue(page.contains("""<h2 class="section" id="done">Done</h2>"""))
        assertEquals(listOf("Beta", "Alpha"), names(donePart(page)))
        val done = donePart(page)
        assertTrue(done.indexOf("Done today") in 0 until done.indexOf("Done yesterday"))
        assertTrue(done.contains("""<td class="d">Done today</td>"""))
        assertTrue(done.contains("""<td class="d">Done yesterday</td>"""))
        assertTrue(done.contains("""<input type="hidden" name="done" value="0">"""))

        redirectsTo(site.post("/tasks/done?project=1&task=$a", cookie, "done" to "0"), "/tasks?project=1")
        assertNull(site.task(a)!!.doneAt)
        val restored = site.get("/tasks?project=1", cookie).html()
        assertEquals(listOf("Alpha", "Gamma"), names(openPart(restored)))
        assertEquals(listOf("Beta"), names(donePart(restored)))

        val refused = site.post("/tasks/done?project=1&task=$a", cookie, "done" to "maybe")
        assertEquals(400, refused.status)
        assertTrue(refused.html().contains("Tick or untick the task."))
        assertNull(site.task(a)!!.doneAt)
    }

    // Edit and delete

    @Test
    fun editShowsTheFieldAndSaveStoresTheTextAndBlankIsRefused() {
        val site = site()
        val cookie = site.signIn()
        val id = site.seed { add(text = "Pay rent")!! }
        val target = "/tasks/edit?project=1&task=$id"

        val page = site.get(target, cookie)
        assertEquals(200, page.status)
        assertTrue(page.html().contains("""<input class="field" id="edit-text" name="text" type="text" value="Pay rent""""))
        assertTrue(page.html().contains("""<a class="btn plain" href="/tasks?project=1">Cancel</a>"""))
        assertTrue(page.html().contains("""<button class="btn filled" type="submit">Save</button>"""))
        assertEquals("Pay rent", site.task(id)!!.text)

        val blank = site.post(target, cookie, "text" to "  ")
        assertEquals(400, blank.status)
        assertTrue(blank.html().contains("Type the task first."))
        assertEquals("Pay rent", site.task(id)!!.text)

        redirectsTo(site.post(target, cookie, "text" to "  Pay the gas bill "), "/tasks?project=1")
        assertEquals("Pay the gas bill", site.task(id)!!.text)
        assertEquals(listOf("Pay the gas bill"), names(site.get("/tasks?project=1", cookie).html()))
    }

    @Test
    fun deleteAsksFirstAndThePostDeletesOnlyThatTask() {
        val site = site()
        val cookie = site.signIn()
        val id = site.seed { add(text = "Pay rent")!! }
        val keep = site.seed { add(text = "Keep me")!! }
        val target = "/tasks/delete?project=1&task=$id"

        val dialog = site.get(target, cookie)
        assertEquals(200, dialog.status)
        assertTrue(dialog.html().contains("""<h2 id="dialog-title">Delete this task?</h2>"""))
        assertTrue(dialog.html().contains("Pay rent"))
        assertTrue(dialog.html().contains("""<button class="btn filled" type="submit">Delete</button>"""))
        assertEquals(2, site.tasks().size)

        redirectsTo(site.post(target, cookie, "confirm" to "1"), "/tasks?project=1")
        assertNull(site.task(id))
        assertNotNull(site.task(keep))
        assertEquals(listOf("Keep me"), names(site.get("/tasks?project=1", cookie).html()))
    }

    // The stored file

    @Test
    fun aTickFromTheComputerLeavesEveryOtherStoredKeyAndTaskByteForByte() {
        val job = Job().also { extraJobs += it }
        val store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(temp.root, "tasks.preferences_pb"), migrations = emptyList())
        val storeVersion = intPreferencesKey("store_version")
        val projects = stringPreferencesKey("projects")
        val projectTasks = stringPreferencesKey("project_tasks")
        val nextId = longPreferencesKey("next_id")
        val nextProjectId = longPreferencesKey("next_project_id")
        val autoClear = booleanPreferencesKey("auto_clear")
        val lastTab = stringPreferencesKey("last_tab")
        val future = stringPreferencesKey("future_key")
        val projectsJson = """[{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z","future":{"a":[1,2]}},""" +
            """{"id":2,"name":"Ideas","type":"simple_list","order":2,"createdAt":"2026-12-02T08:00:00Z"}]"""
        val rent = """{"id":1,"project":1,"text":"Pay rent","priority":"high","order":1}"""
        // A state from a newer build: this build reads it as none and keeps the stored value.
        val other = """{"id":2,"project":1,"text":"Call Ana","priority":"medium","order":2,"due":"2026-12-12","state":"someday"}"""
        runBlocking {
            store.edit {
                it[storeVersion] = 2
                it[projects] = projectsJson
                it[projectTasks] = "[$rent,$other]"
                it[nextId] = 3L
                it[nextProjectId] = 3L
                it[autoClear] = true
                it[lastTab] = "today"
                it[future] = """{"keep":"me"}"""
            }
        }
        val before = runBlocking { store.data.first().asMap() }
        val site = site(store)
        val cookie = site.signIn()

        redirectsTo(site.post("/tasks/done?project=1&task=1", cookie, "done" to "1"), "/tasks?project=1")

        val after = runBlocking { store.data.first().asMap() }
        assertEquals(before.keys, after.keys)
        for (key in before.keys.filter { it.name != "project_tasks" }) {
            assertEquals(key.name, before[key], after[key])
        }
        assertEquals(projectsJson, after[projects])
        assertEquals(2, after[storeVersion])
        assertEquals("""{"keep":"me"}""", after[future])
        val stored = after[projectTasks] as String
        assertEquals("[" + rent.dropLast(1) + ""","doneAt":"2026-12-10T12:00:00Z"},$other]""", stored)
        assertTrue(stored.contains(other))
        assertEquals(Instant.parse("2026-12-10T12:00:00Z"), site.task(1)!!.doneAt)
        assertNull(site.task(2)!!.doneAt)
    }
}
