package com.elvisgastelum.einklauncher.lan

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.BACKLOG
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.DONE
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_PROGRESS
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.TO_DO
import com.elvisgastelum.einklauncher.domain.tasks.EffortStats
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import com.elvisgastelum.einklauncher.ui.tasks.development.epicValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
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
import java.io.File
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.Base64

/**
 * The Epics and Stats pages of a Development project on the computer (MVP-138): their numbers on one fixed data set
 * ([seedNumbers]), the epic dialogs and what they store, and what a page the phone has moved on from may change. "Now" is
 * Thursday 2026-12-10, 12:00 UTC ([TasksSite]). Stored data is checked, not only the pages.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanEpicsStatsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val job = Job()
    private lateinit var store: PhoneFirstStore
    private lateinit var phone: TasksRepository
    private lateinit var site: TasksSite
    private lateinit var cookie: String
    private var work = 0L

    private val typeChanged = "This project's type changed on the phone, so nothing was changed."
    private val epicGone = "This epic is no longer on the phone."

    @Before
    fun setUp() {
        val real = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(temp.root, "tasks.preferences_pb"))
        store = PhoneFirstStore(real)
        phone = TasksRepository(real)
        site = TasksSite(temp.root, store)
        cookie = site.signIn()
        work = site.seed { createProject("Work", ProjectType.DEVELOPMENT)!! }
    }

    @After
    fun tearDown() {
        site.close()
        runBlocking { job.cancelAndJoin() }
    }

    private fun epic(name: String, goal: String? = null, project: Long = work): Long = site.seed { createEpic(project, name, goal)!! }

    private fun add(
        text: String,
        state: DevelopmentState = TO_DO,
        effort: Int? = null,
        epic: Long? = null,
        minutes: Int = 0,
        priority: TaskPriority = TaskPriority.MEDIUM,
        project: Long = work,
    ): Long = site.seed {
        val id = add(text, projectId = project, state = TO_DO, epicId = epic)!!
        if (priority != TaskPriority.MEDIUM) setPriority(id, priority)
        if (effort != null) setEffort(id, effort)
        if (minutes > 0) setMinutes(id, minutes)
        if (state != TO_DO) setState(id, state)
        id
    }

    private fun done(day: String, text: String, effort: Int?, minutes: Int, epic: Long? = null, priority: TaskPriority = TaskPriority.MEDIUM) {
        site.clock.now = Instant.parse("${day}T09:00:00Z")
        add(text, DONE, effort = effort, minutes = minutes, epic = epic, priority = priority)
        site.clock.now = Instant.parse(TasksSite.NOW)
    }

    private class Seeded(val hub: Long, val redesign: Long, val gestures: Long)

    /**
     * Five finished tasks that count, 900 minutes over 20 points, so a point takes 45 minutes: three done in December and
     * two in November. Then a running task, a Backlog one, one just planned, a finished one without effort, which no
     * number counts but an epic's minutes, and another project's.
     */
    private fun seedNumbers(): Seeded {
        val hub = epic("Hub launch", "Edit tasks from a computer")
        val redesign = epic("Tasks redesign")
        val gestures = epic("Gestures")
        done("2026-11-19", "Swipe", effort = 2, minutes = 60, epic = gestures)
        done("2026-11-20", "Hub PIN page", effort = 5, minutes = 130, epic = gestures)
        done("2026-12-02", "Idle stop", effort = 8, minutes = 480, epic = hub)
        done("2026-12-03", "Fix the page dots", effort = 3, minutes = 150, epic = hub)
        done("2026-12-04", "Weekly report", effort = 2, minutes = 80, priority = TaskPriority.HIGH)
        done("2026-12-05", "Unplanned", effort = null, minutes = 30)
        val running = add("Write the hub copy", IN_PROGRESS, effort = 5, epic = hub, minutes = 20)
        add("Export to CSV", BACKLOG, effort = 8, epic = hub)
        add("New rows", effort = 1, epic = redesign)
        val other = site.seed { createProject("Other", ProjectType.DEVELOPMENT)!! }
        epic("Elsewhere", project = other)
        add("Theirs", DONE, effort = 13, minutes = 5, project = other)
        site.seed { startTimer(running) }
        site.clock.now += Duration.ofMinutes(38)
        return Seeded(hub, redesign, gestures)
    }

    private fun page(target: String): String {
        val response = site.get(target, cookie)
        assertEquals(target, 200, response.status)
        return response.bodyText()
    }

    private fun post(target: String, vararg fields: Pair<String, String>): HttpResponse = site.post(target, cookie, *fields)

    private fun epicsPage() = "/tasks?project=$work&view=epics"

    private fun newEpic(query: String = "&view=epics", project: Long = work) = "/tasks/epic-new?project=$project$query"

    private fun editEpic(id: Any, query: String = "&view=epics", project: Long = work) = "/tasks/epic-edit?project=$project$query&epic=$id"

    private fun deleteEpic(id: Any, query: String = "&view=epics", project: Long = work) = "/tasks/epic-delete?project=$project$query&epic=$id"

    private fun assertSaved(response: HttpResponse) {
        assertEquals(303, response.status)
        assertEquals(epicsPage(), response.header("Location"))
    }

    private fun assertRefused(response: HttpResponse, status: Int, text: String) {
        assertEquals(response.bodyText(), status, response.status)
        assertTrue(response.bodyText(), response.bodyText().contains(LanPages.escape(text)))
    }

    private fun epics(project: Long = work): List<Epic> = site.project(project).epics

    private fun stored() = site.projects() to site.tasks()

    /** What an element's text reads, with a bar where its tags are. */
    private fun text(html: String): String = html.replace(Regex("<[^>]*>"), "|").replace(Regex("\\s*\\|[|\\s]*"), "|")

    /** The page under its tabs. */
    private fun content(html: String): String = html.substringAfter("</nav></header>").substringBefore("</main>")

    private fun epicHtml(html: String, id: Long): String =
        Regex("""<section class="epic" aria-labelledby="epic-$id">.*?</section>""", RegexOption.DOT_MATCHES_ALL).find(html)!!.value

    // The tabs

    @Test
    fun aDevelopmentProjectHasBoardListEpicsAndStatsTabs() {
        val hub = epic("Hub launch")
        fun tabs(current: String, epic: String = "") = listOf("Board" to epic, "List" to "&amp;view=list$epic", "Epics" to "&amp;view=epics", "Stats" to "&amp;view=stats")
            .joinToString("", prefix = """<nav class="tabs" aria-label="View">""", postfix = "</nav>") { (label, query) ->
                """<a href="/tasks?project=$work$query"${if (label == current) """ aria-current="page"""" else ""}>$label</a>"""
            }
        assertTrue(page("/tasks?project=$work").contains(tabs("Board")))
        assertTrue(page("/tasks?project=$work&view=list").contains(tabs("List")))
        assertTrue(page("/tasks?project=$work&view=epics").contains(tabs("Epics")))
        assertTrue(page("/tasks?project=$work&view=stats").contains(tabs("Stats")))
        // Epics and Stats are the whole project's, so their tabs drop the epic a board is filtered to.
        assertTrue(page("/tasks?project=$work&view=list&epic=$hub").contains(tabs("List", epic = "&amp;epic=$hub")))
        assertTrue(page("/tasks?project=$work&view=epics&epic=$hub").contains(tabs("Epics")))
        listOf("epics", "stats").forEach { assertFalse(page("/tasks?project=$work&view=$it").contains("Live")) }
    }

    @Test
    fun noOtherTypeOffersEpicsOrStatsAndAskingForThemGivesItsOwnPage() {
        val hub = epic("Hub launch")
        add("Task", epic = hub)
        ProjectType.entries.filter { it != ProjectType.DEVELOPMENT }.forEach { type ->
            site.seed { setProjectType(work, type) }
            val own = page("/tasks?project=$work")
            listOf(">Epics<", ">Stats<", "Hub launch").forEach { assertFalse("$type $it", own.contains(it)) }
            listOf("epics", "stats", "stats&by=epic").forEach { assertEquals("$type", own, page("/tasks?project=$work&view=$it")) }
            val status = if (type == ProjectType.HABIT_TRACKER) 403 else 404
            listOf(newEpic(), editEpic(hub), deleteEpic(hub)).forEach { assertEquals("$type $it", status, site.get(it, cookie).status) }
        }
    }

    // Epics

    @Test
    fun theEpicsPageHasEachEpicWithThePhonesNumbers() {
        val seeded = seedNumbers()
        val html = page(epicsPage())
        assertEquals(
            listOf(seeded.hub, seeded.redesign, seeded.gestures),
            Regex("""<section class="epic" aria-labelledby="epic-(\d+)">""").findAll(html).map { it.groupValues[1].toLong() }.toList(),
        )
        val hub = epicHtml(html, seeded.hub)
        // 13 points left at 45 minutes are 9.75 hours, shown as 10; 58 minutes of the spent ones are the running task's.
        assertTrue(text(hub), text(hub).contains("|Goal: Edit tasks from a computer|Planned|24 pts|Done|11 pts|Spent|11 h 28 m|Left|≈ 10 h|Total|≈ 21 h 28 m|"))
        assertTrue(hub.contains("""<progress class="epic-progress" value="11" max="24" aria-label="Points done">"""))
        assertTrue(hub.contains("""<h2 class="epic-name" id="epic-${seeded.hub}"><a href="/tasks?project=$work&amp;epic=${seeded.hub}">Hub launch</a></h2>"""))
        val redesign = epicHtml(html, seeded.redesign)
        assertTrue(text(redesign), text(redesign).contains("|Planned|1 pt|Done|0 pts|Spent|0 m|Left|≈ 45 m|Total|≈ 45 m|"))
        assertFalse(redesign.contains("Goal:"))
        // Nothing left: the total is what was spent, not an estimate.
        assertTrue(text(epicHtml(html, seeded.gestures)).contains("|Planned|7 pts|Done|7 pts|Spent|3 h 10 m|Left|0 m|Total|3 h 10 m|"))
        assertFalse(html.contains("Elsewhere"))

        // The same numbers the phone's epic page gets from the same file, and the epic's own board here.
        val tasks = site.tasks().filter { it.projectId == work }
        epics().forEach { epic ->
            val totals = EpicRules.totals(tasks.filter { it.epicId == epic.id }, EffortStats.rate(tasks, work), site.clock.now)
            val numbers = epicValues(totals).joinToString("") { (label, value) -> "|$label|$value" }
            assertTrue(epic.name, text(epicHtml(html, epic.id)).contains(numbers))
            assertTrue(epic.name, text(page("/tasks?project=$work&epic=${epic.id}")).contains(numbers))
        }
    }

    @Test
    fun aProjectWithoutEpicsSaysSoAndOffersNewEpic() {
        val html = page(epicsPage())
        assertTrue(text(html).contains("|No epics yet.|An epic groups tasks toward one goal.|"))
        assertTrue(html.contains("""href="/tasks/epic-new?project=$work&amp;view=epics">New epic</a>"""))
        val id = epic("Hub launch")
        val filled = page(epicsPage())
        assertFalse(filled.contains("No epics yet."))
        assertTrue(filled.contains("""href="/tasks/epic-new?project=$work&amp;view=epics">New epic</a>"""))
        assertTrue(
            epicHtml(filled, id).contains(
                """<div class="menu-list"><a href="/tasks/epic-edit?project=$work&amp;view=epics&amp;epic=$id">Edit</a>""" +
                    """<a href="/tasks/epic-delete?project=$work&amp;view=epics&amp;epic=$id">Delete</a></div>""",
            ),
        )
        assertTrue(text(epicHtml(filled, id)).contains("|Planned|0 pts|Done|0 pts|Spent|0 m|Left|–|Total|–|"))
    }

    @Test
    fun newEpicAsksForANameAndAGoalAndStoresThem() {
        val before = stored()
        val dialog = page(newEpic())
        assertTrue(dialog.contains(""" id="tasks" inert>"""))
        assertTrue(dialog.contains("""<h2 id="dialog-title">New epic</h2>"""))
        assertTrue(dialog.contains("""<form method="post" action="/tasks/epic-new?project=$work&amp;view=epics">"""))
        assertTrue(text(dialog).contains("|Name|"))
        assertTrue(text(dialog).contains("|Goal (optional)|"))
        assertTrue(dialog.contains("""<a class="btn plain" href="/tasks?project=$work&amp;view=epics">Cancel</a><button class="btn filled" type="submit">Create</button>"""))
        assertEquals("Opening it changes nothing", before, stored())

        store.edits = 0
        assertSaved(post(newEpic(), "name" to "  Hub launch ", "goal" to " Edit tasks\r\nfrom a computer "))
        assertEquals(1, store.edits)
        // The phone's field breaks a line with one character; a browser sends two.
        assertEquals(listOf(Epic(1, name = "Hub launch", goal = "Edit tasks\nfrom a computer")), epics())
        // As on the phone, a name can be used twice, and the goal left out.
        assertSaved(post(newEpic(), "name" to "Hub launch", "goal" to "  "))
        assertSaved(post(newEpic(), "name" to "No goal field"))
        assertEquals(listOf(Epic(2, "Hub launch"), Epic(3, "No goal field")), epics().drop(1))
    }

    @Test
    fun editEpicShowsWhatIsStoredAndChangesOnlyThatEpic() {
        val hub = epic("Hub", "Line one\nLine two")
        val other = epic("Other", "Same")
        val task = add("Copy", effort = 3, epic = hub)
        val before = site.tasks()
        val dialog = page(editEpic(hub))
        assertTrue(dialog.contains("""<h2 id="dialog-title">Edit epic</h2>"""))
        assertTrue(dialog.contains("""<form method="post" action="/tasks/epic-edit?project=$work&amp;view=epics&amp;epic=$hub">"""))
        assertTrue(dialog.contains("""value="Hub""""))
        // A browser drops the first line break of a text area.
        assertTrue(dialog.contains(">\nLine one\nLine two</textarea>"))
        assertTrue(dialog.contains("""<button class="btn filled" type="submit">Save</button>"""))

        store.edits = 0
        assertSaved(post(editEpic(hub), "name" to "Hub launch", "goal" to ""))
        assertEquals(1, store.edits)
        assertEquals(listOf(Epic(hub, "Hub launch"), Epic(other, name = "Other", goal = "Same")), epics())
        assertEquals(before, site.tasks())
        assertEquals(hub, site.task(task)!!.epicId)
    }

    @Test
    fun aBlankNameIsRefusedWithWhatWasTypedKept() {
        val hub = epic("Hub", "Goal")
        val before = stored()
        listOf(newEpic() to "New epic", editEpic(hub) to "Edit epic").forEach { (target, title) ->
            val refused = post(target, "name" to "  ", "goal" to "\nTyped <goal>")
            assertRefused(refused, 400, "Type the name first.")
            val html = refused.bodyText()
            assertTrue(html.contains("""<h2 id="dialog-title">$title</h2>"""))
            assertTrue(html.contains("""value="  """"))
            assertTrue(html.contains("""aria-invalid="true" aria-describedby="dialog-msg""""))
            assertTrue(html.contains(">\n\nTyped &lt;goal&gt;</textarea>"))
            assertEquals(400, post(target, "goal" to "No name at all").status)
        }
        assertEquals(before, stored())
    }

    @Test
    fun deleteEpicAsksInThePhonesWordsAndItsTasksStay() {
        val empty = epic("Empty")
        val one = epic("One")
        val hub = epic("Hub")
        add("Single", epic = one)
        val tasks = listOf(add("A", BACKLOG, effort = 3, epic = hub), add("B", DONE, effort = 2, minutes = 10, epic = hub))
        val before = site.tasks()
        assertTrue(page(deleteEpic(empty)).contains(LanPages.escape("\"Empty\" is deleted from the phone. It holds no tasks.")))
        assertTrue(page(deleteEpic(one)).contains(LanPages.escape("\"One\" is deleted from the phone. Its 1 task stays, with no epic.")))
        val dialog = page(deleteEpic(hub))
        assertTrue(dialog.contains("""<h2 id="dialog-title">Delete this epic?</h2>"""))
        assertTrue(dialog.contains(LanPages.escape("\"Hub\" is deleted from the phone. Its 2 tasks stay, with no epic.")))
        assertTrue(dialog.contains("""<form method="post" action="/tasks/epic-delete?project=$work&amp;view=epics&amp;epic=$hub">"""))
        assertEquals(before, site.tasks())

        store.edits = 0
        assertSaved(post(deleteEpic(hub), "confirm" to "1"))
        assertEquals(1, store.edits)
        assertEquals(listOf(empty, one), epics().map { it.id })
        assertEquals(before.map { if (it.id in tasks) it.copy(epicId = null) else it }, site.tasks())
        assertTrue(page(epicsPage()).contains(">One</a>"))
        assertRefused(post(deleteEpic(hub), "confirm" to "1"), 404, epicGone)
        // Its id is never given again.
        assertSaved(post(newEpic(), "name" to "Next"))
        assertEquals(hub + 1, epics().last().id)
    }

    // Refusals

    @Test
    fun anEpicOfAnotherProjectOrThatIsNotThereIsRefused() {
        epic("Hub")
        val other = site.seed { createProject("Other", ProjectType.DEVELOPMENT)!! }
        epic("Theirs", project = other)
        val theirs = epic("Theirs too", project = other)
        val before = stored()
        listOf<Any>(theirs, 99, "", "x", "-1", "%2B1", "99999999999999999999").forEach { id ->
            listOf(editEpic(id), deleteEpic(id)).forEach { target ->
                assertRefused(site.get(target, cookie), 404, epicGone)
                val refused = post(target, "name" to "Late", "confirm" to "1")
                assertRefused(refused, 404, epicGone)
                assertTrue(refused.bodyText().contains("""href="/tasks?project=$work&amp;view=epics""""))
            }
        }
        assertEquals(404, post("/tasks/epic-edit?project=$work&view=epics", "name" to "Late").status)
        listOf(newEpic(project = 99), editEpic(1, project = 99), deleteEpic(1, project = 99)).forEach {
            assertRefused(post(it, "name" to "Late"), 404, "This project is no longer on the phone.")
        }
        listOf(newEpic(), editEpic(1)).forEach { assertRefused(post(it, "name" to "Late", "goal" to "x".repeat(17_000)), 413, "The form is too large.") }
        assertEquals(before, stored())
    }

    @Test
    fun aFormLeftOpenWhileThePhoneChangedTheProjectsTypeStoresNothingAndSaysSo() {
        val hub = epic("Hub")
        add("Task", epic = hub)
        fun writes(query: String) = listOf(
            post(newEpic(query), "name" to "Late"),
            post(editEpic(hub, query), "name" to "Late"),
            post(deleteEpic(hub, query), "confirm" to "1"),
        )
        // Every form of the pages names its view, as a board's do.
        listOf(newEpic(), editEpic(hub), deleteEpic(hub)).forEach { target ->
            val forms = Regex("""action="(/tasks/[^"]*)"""").findAll(page(target)).toList()
            assertEquals(1, forms.size)
            assertTrue(forms.single().value.contains("&amp;view=epics"))
        }
        var before = stored()
        writes(query = "").forEach { assertRefused(it, 409, typeChanged) }
        assertEquals(before, stored())
        ProjectType.entries.filter { it != ProjectType.DEVELOPMENT }.forEach { type ->
            site.seed { setProjectType(work, type) }
            before = stored()
            if (type == ProjectType.HABIT_TRACKER) {
                writes("&view=epics").forEach { assertEquals(403, it.status) }
            } else {
                writes("&view=epics").forEach { assertRefused(it, 409, typeChanged) }
                writes(query = "").forEach { assertRefused(it, 404, "Only Development projects have epics.") }
            }
            assertEquals(before, stored())
        }
    }

    @Test
    fun aChangeLandingAfterThePhoneChangedTheProjectsTypeStoresNothingAndSaysSo() {
        val hub = epic("Hub")
        add("Task", epic = hub)
        val writes: List<() -> HttpResponse> = listOf(
            { post(newEpic(), "name" to "Late") },
            { post(editEpic(hub), "name" to "Late") },
            { post(deleteEpic(hub), "confirm" to "1") },
        )
        val before = stored()
        listOf(ProjectType.SIMPLE_LIST, ProjectType.TO_DO).forEach { type ->
            writes.forEach { write ->
                store.phoneEdit = { phone.setProjectType(work, type) }
                assertRefused(write(), 409, typeChanged)
                site.seed { setProjectType(work, ProjectType.DEVELOPMENT) }
                assertEquals(before, stored())
            }
        }
    }

    @Test
    fun aChangeLandingAfterThePhoneDeletedTheEpicOrTheProjectStoresNothingAndSaysSo() {
        val hub = epic("Hub")
        listOf<(Long) -> HttpResponse>(
            { post(editEpic(it), "name" to "Late") },
            { post(deleteEpic(it), "confirm" to "1") },
        ).forEach { write ->
            val going = epic("Going")
            store.phoneEdit = { phone.deleteEpic(work, going) }
            assertRefused(write(going), 404, epicGone)
            assertEquals(listOf(Epic(hub, "Hub")), epics())
        }
        store.phoneEdit = { phone.deleteProject(work) }
        assertRefused(post(newEpic(), "name" to "Late"), 404, "This project is no longer on the phone.")
        assertTrue(site.projects().none { it.id == work })
    }

    @Test
    fun anEpicChangeSentAfterTheSessionEndedChangesNothingAndComesBackToEpics() {
        val hub = epic("Hub")
        val before = stored()
        listOf(newEpic(), editEpic(hub), deleteEpic(hub)).forEach { target ->
            assertSaved(site.post(target, null, "name" to "Late", "confirm" to "1"))
        }
        assertEquals(before, stored())
    }

    // Stats

    @Test
    fun statsOfThisMonthComparePlannedAgainstSpentAsThePhoneDoes() {
        seedNumbers()
        val html = page("/tasks?project=$work&view=stats")
        assertEquals(
            "|This month|By epic|" +
                // 13 planned and 18 spent: 5 / 13 is 38.46 %.
                "Planned|13 pts|Spent|18 pts|Difference|+38%|Your rate|1 pt ≈ 45 min|" +
                "FINISHED|PLANNED → SPENT|! Weekly report|2 → 2|Fix the page dots|3 → 3|Idle stop|8 → 13|" +
                "The rate comes from your last 5 finished tasks that have time.|",
            text(content(html)),
        )
        assertTrue(html.contains("""<a href="/tasks?project=$work&amp;view=stats" aria-current="page">This month</a><a href="/tasks?project=$work&amp;view=stats&amp;by=epic">By epic</a>"""))
        assertEquals(html, page("/tasks?project=$work&view=stats&by=%3Cb%3E"))
    }

    @Test
    fun statsByEpicHaveAGroupForEachEpicAndNoEpicLast() {
        seedNumbers()
        val html = page("/tasks?project=$work&view=stats&by=epic")
        assertEquals(
            "|This month|By epic|Your rate|1 pt ≈ 45 min|" +
                "Hub launch|Planned|11 pts|Spent|16 pts|Difference|+45%|" +
                "FINISHED|PLANNED → SPENT|Fix the page dots|3 → 3|Idle stop|8 → 13|" +
                "Tasks redesign|Planned|0 pts|Spent|0 pts|Difference|–|No finished tasks with effort and time.|" +
                "Gestures|Planned|7 pts|Spent|4 pts|Difference|−43%|" +
                "FINISHED|PLANNED → SPENT|Hub PIN page|5 → 3|Swipe|2 → 1|" +
                "No epic|Planned|2 pts|Spent|2 pts|Difference|0%|" +
                "FINISHED|PLANNED → SPENT|! Weekly report|2 → 2|" +
                "The rate comes from your last 5 finished tasks that have time.|",
            text(content(html)),
        )
        assertTrue(html.contains("""&amp;by=epic" aria-current="page">By epic</a>"""))
        assertEquals(4, Regex("""<h2 class="section">""").findAll(html).count())
    }

    @Test
    fun statsWithNothingFinishedSaySoWithTheDefaultRateAndNothingOnThemWrites() {
        store.edits = 0
        val month = page("/tasks?project=$work&view=stats")
        val need = "1 pt is 1 h until 5 finished tasks have effort and time: 0 so far."
        assertEquals(
            "|This month|By epic|Planned|0 pts|Spent|0 pts|Difference|–|Your rate|1 pt ≈ 1 h|" +
                "No finished tasks with effort and time this month.|$need|",
            text(content(month)),
        )
        val byEpic = page("/tasks?project=$work&view=stats&by=epic")
        assertTrue(text(content(byEpic)).endsWith("|No epic|Planned|0 pts|Spent|0 pts|Difference|–|No finished tasks with effort and time.|$need|"))
        listOf(month, byEpic).forEach { assertFalse(it.contains("<form") || it.contains("<script")) }
        assertEquals(0, store.edits)
    }

    // Safety

    @Test
    fun everyNameGoalAndTaskIsEscapedAndNothingNeedsAScript() {
        val bad = """</textarea><b onclick="x">'&"""
        val escaped = LanPages.escape(bad)
        site.seed { renameProject(work, bad) }
        val id = epic(bad, bad)
        add(bad, DONE, effort = 3, minutes = 10, epic = id)
        val targets = listOf(epicsPage(), newEpic(), editEpic(id), deleteEpic(id), "/tasks?project=$work&view=stats", "/tasks?project=$work&view=stats&by=epic")
        targets.forEach { target ->
            val html = page(target)
            assertTrue(target, content(html).contains(escaped))
            assertFalse(target, html.contains("<b onclick"))
            assertFalse(target, html.contains("<script"))
            // No inline styles or handlers, which the policy would refuse.
            val tags = Regex("<[a-z][^>]*>").findAll(html).map { it.value }
            assertTrue(target, tags.none { tag -> Regex("""\s(style|on\w+)=""").containsMatchIn(tag.replace(Regex("\"[^\"]*\""), "\"\"")) })
        }
    }

    @Test
    fun theirStyleIsAllowedByHashAndTheBoardKeepsItsOwn() {
        val board = page("/tasks?project=$work")
        fun style(html: String) = Regex("<style>(.*?)</style>", RegexOption.DOT_MATCHES_ALL).findAll(html).single().groupValues[1]
        listOf(epicsPage(), newEpic(), "/tasks?project=$work&view=stats").forEach { target ->
            val response = site.get(target, cookie)
            val csp = response.header("Content-Security-Policy")!!
            val hash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(style(response.bodyText()).toByteArray()))
            assertTrue(target, Regex("style-src ([^;]*);").find(csp)!!.groupValues[1].split(' ').contains("'sha256-$hash'"))
            assertFalse(csp, csp.contains("unsafe"))
            assertTrue(target, style(response.bodyText()).startsWith(style(board)))
        }
        assertFalse(style(board).contains(".epic-name"))
    }
}
