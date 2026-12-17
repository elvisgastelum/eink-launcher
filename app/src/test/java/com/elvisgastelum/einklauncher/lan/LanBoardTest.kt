package com.elvisgastelum.einklauncher.lan

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.BACKLOG
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.DONE
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_PROGRESS
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_REVIEW
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.TO_DO
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.Base64

/**
 * A Development project on the computer (MVP-137): the board, the list and the Backlog screen, their moves, the epic
 * filter with its totals, and what a page the phone has moved on from may change. "Now" is Thursday 2026-12-10, 12:00
 * UTC, with UK weeks ([TasksSite]). Stored data is checked, not only the pages.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanBoardTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val job = Job()
    private lateinit var store: PhoneFirstStore
    private lateinit var phone: TasksRepository
    private lateinit var site: TasksSite
    private lateinit var cookie: String
    private var work = 0L
    private var hub = 0L
    private var redesign = 0L

    @Before
    fun setUp() {
        val real = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(temp.root, "tasks.preferences_pb"))
        store = PhoneFirstStore(real)
        phone = TasksRepository(real)
        site = TasksSite(temp.root, store)
        cookie = site.signIn()
        work = site.seed { createProject("Work", ProjectType.DEVELOPMENT)!! }
        hub = site.seed { createEpic(work, "Hub launch", "Edit tasks from a computer")!! }
        redesign = site.seed { createEpic(work, "Tasks redesign")!! }
    }

    @After
    fun tearDown() {
        site.close()
        runBlocking { job.cancelAndJoin() }
    }

    private fun add(
        text: String,
        state: DevelopmentState = TO_DO,
        effort: Int? = null,
        epic: Long? = null,
        minutes: Int = 0,
        priority: TaskPriority = TaskPriority.MEDIUM,
        due: LocalDate? = null,
        project: Long = work,
    ): Long = site.seed {
        val id = add(text, projectId = project, state = TO_DO, epicId = epic, dueDate = due)!!
        if (priority != TaskPriority.MEDIUM) setPriority(id, priority)
        if (effort != null) setEffort(id, effort)
        if (minutes > 0) setMinutes(id, minutes)
        if (state != TO_DO) setState(id, state)
        id
    }

    private fun page(target: String): String {
        val response = site.get(target, cookie)
        assertEquals(target, 200, response.status)
        return response.bodyText()
    }

    private fun move(
        task: Long,
        from: DevelopmentState,
        to: DevelopmentState,
        before: Long? = null,
        after: Long? = null,
        query: String = "",
        project: Long = work,
    ): HttpResponse = site.post(
        // As the board's own forms, which always name their view; a project of another type has none.
        "/tasks/move?project=$project&task=$task$query" + if (project == work && "view=" !in query) "&view=board" else "",
        cookie,
        "from" to from.storageId,
        "state" to to.storageId,
        "before" to before?.toString().orEmpty(),
        "after" to after?.toString().orEmpty(),
    )

    private fun assertMoved(response: HttpResponse, location: String = "/tasks?project=$work") {
        assertEquals(303, response.status)
        assertEquals(location, response.header("Location"))
    }

    private fun assertRefused(response: HttpResponse, status: Int, text: String) {
        assertEquals(status, response.status)
        assertTrue(response.bodyText(), response.bodyText().contains(LanPages.escape(text)))
    }

    private fun column(state: DevelopmentState): List<Long> =
        DevelopmentStateRules.section(site.tasks().filter { it.projectId == work }, state).map { it.id }

    /** The HTML of the column [state] on a board. */
    private fun columnHtml(html: String, state: DevelopmentState): String =
        Regex("""<section class="col" data-state="${state.storageId}".*?</section>""", RegexOption.DOT_MATCHES_ALL).find(html)!!.value

    private fun cardIds(html: String): List<Long> = Regex("""data-task="(\d+)"""").findAll(html).map { it.groupValues[1].toLong() }.toList()

    private fun card(html: String, id: Long): String =
        Regex("""<li class="card[^>]*data-task="$id".*?</li>""", RegexOption.DOT_MATCHES_ALL).find(html)!!.value

    private fun line(html: String, id: Long): String =
        Regex("""<p class="card-line"><span>(.*?)</span>""").find(card(html, id))!!.groupValues[1]

    /** What an element's text reads, without its tags. */
    private fun text(html: String): String = html.replace(Regex("<[^>]*>"), "|").replace(Regex("\\|+"), "|")

    // The board

    @Test
    fun theBoardHasFourColumnsWithTheirCountsAndPointsAndNoBacklog() {
        add("Invoice", effort = 2)
        add("Bank", effort = 2)
        add("Idea")
        add("Hub copy", IN_PROGRESS, effort = 5)
        add("Report", IN_REVIEW, effort = 1)
        add("Dots", DONE, effort = 3)
        add("CSV", BACKLOG, effort = 8)
        add("Logo", BACKLOG)

        val html = page("/tasks?project=$work")

        assertEquals(
            listOf("to_do", "in_progress", "in_review", "done"),
            Regex("""<section class="col" data-state="(\w+)"""").findAll(html).map { it.groupValues[1] }.toList(),
        )
        assertTrue(text(columnHtml(html, TO_DO)).startsWith("|To do |3|4 pts|"))
        assertTrue(text(columnHtml(html, IN_PROGRESS)).startsWith("|In progress |1|5 pts|"))
        assertTrue(text(columnHtml(html, IN_REVIEW)).startsWith("|In review |1|1 pt|"))
        assertTrue(text(columnHtml(html, DONE)).startsWith("|Done |1|3 pts|"))
        assertTrue(html.contains("""href="/tasks?project=$work&amp;view=backlog">Backlog · 2<"""))
        assertFalse(html.contains("CSV"))
        assertTrue(html.contains("""<a href="/tasks?project=$work" aria-current="page">Board</a><a href="/tasks?project=$work&amp;view=list">List</a>"""))
        // Nothing for what other tickets bring.
        listOf("Stats", "Live", ">Epics<", "Start task").forEach { assertFalse(it, html.contains(it)) }
    }

    @Test
    fun theColumnsAreInThePhonesOrder() {
        val low = add("Low", IN_PROGRESS, priority = TaskPriority.LOW)
        val first = add("First", IN_PROGRESS)
        val second = add("Second", IN_PROGRESS)
        val high = add("High", IN_PROGRESS, priority = TaskPriority.HIGH)
        site.seed { startTimer(low) }
        val html = columnHtml(page("/tasks?project=$work"), IN_PROGRESS)
        assertEquals(listOf(low, high, first, second), cardIds(html))
        assertEquals(column(IN_PROGRESS), cardIds(html))
    }

    @Test
    fun cardsShowEffortPriorityDateEpicAndTimeAndPlannedToSpentOnceDone() {
        val invoice = add("Invoice", effort = 2, priority = TaskPriority.HIGH, due = LocalDate.of(2026, 12, 11))
        val plain = add("Plain")
        val running = add("Hub copy", IN_PROGRESS, effort = 5, epic = hub)
        val review = add("Report", IN_REVIEW, effort = 1, minutes = 80)
        // Fewer than 5 finished tasks with time: an hour a point, so 5 hours are 5 points.
        val done = add("Dots", DONE, effort = 3, minutes = 300, epic = hub)
        val noTime = add("Pin", DONE, effort = 3, due = LocalDate.of(2026, 12, 1))
        val noPlan = add("Fix", DONE, minutes = 40)
        site.seed { startTimer(running) }
        site.clock.now += Duration.ofMinutes(38)

        val html = page("/tasks?project=$work")

        assertEquals("2 pts · High · Fri, Dec 11", line(html, invoice))
        assertEquals("", line(html, plain))
        assertEquals("5 pts · Hub launch", line(html, running))
        assertTrue(card(html, running).contains("""<span aria-hidden="true">▶ </span>38m</span>"""))
        assertEquals("1 pt · 1 h 20 m spent", line(html, review))
        assertEquals("3 → 5 pts · Hub launch", line(html, done))
        assertEquals("3 pts", line(html, noTime))
        assertEquals("40 m spent", line(html, noPlan))
        assertEquals(1, Regex("class=\"timer\"").findAll(html).count())
    }

    @Test
    fun theListHasThePhonesSectionsWithoutBacklog() {
        val toDo = add("Invoice", effort = 2, priority = TaskPriority.HIGH, due = LocalDate.of(2026, 12, 10))
        add("Dots", DONE, effort = 3)
        add("Report", IN_REVIEW)
        add("Copy", IN_PROGRESS)
        add("CSV", BACKLOG)
        val html = page("/tasks?project=$work&view=list")
        assertEquals(
            listOf("In progress", "In review", "To do", "Done"),
            Regex("""<tr class="heading"><th[^>]*>(.*?)</th>""").findAll(html).map { it.groupValues[1] }.toList(),
        )
        assertFalse(html.contains("CSV"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("""<b class="bang" aria-hidden="true">!</b><span class="vh">High priority: </span>Invoice</td><td class="d">Today</td><td class="e">2 pts</td>"""))
        // Its forms come back to the list.
        assertTrue(html.contains("""action="/tasks/move?project=$work&amp;task=$toDo&amp;view=list""""))
        assertMoved(move(toDo, TO_DO, DONE, query = "&view=list"), "/tasks?project=$work&view=list")
        site.tasks().forEach { task -> site.seed { delete(task.id) } }
        assertTrue(page("/tasks?project=$work&view=list").contains("""<p class="empty">Nothing to do.</p>"""))
    }

    // Moves

    @Test
    fun movingToEachColumnStoresWhatThePhoneStores() {
        val id = add("Task")
        assertMoved(move(id, TO_DO, IN_PROGRESS))
        assertEquals(IN_PROGRESS, site.task(id)!!.state)
        assertNull("In progress never starts a timer", site.task(id)!!.startedAt)

        site.seed { startTimer(id) }
        site.clock.now += Duration.ofMinutes(25)
        assertMoved(move(id, IN_PROGRESS, IN_REVIEW))
        assertEquals(IN_REVIEW, site.task(id)!!.state)
        assertEquals(25, site.task(id)!!.spentMinutes)
        assertNull(site.task(id)!!.startedAt)

        assertMoved(move(id, IN_REVIEW, DONE))
        assertEquals(Instant.parse("2026-12-10T12:25:00Z"), site.task(id)!!.doneAt)
        assertMoved(move(id, DONE, TO_DO))
        assertNull(site.task(id)!!.doneAt)
        assertMoved(move(id, TO_DO, BACKLOG))
        assertEquals(BACKLOG, site.task(id)!!.state)
        assertFalse(page("/tasks?project=$work").contains("""data-task="$id""""))
    }

    @Test
    fun droppingInAColumnReordersItAndKeepsOrdersUnique() {
        val ids = (1..4).map { add("Task $it") }
        val other = site.seed { createProject("Other", ProjectType.DEVELOPMENT)!! }
        val theirs = add("Theirs", project = other)
        val before = site.tasks()
        assertMoved(move(ids[3], TO_DO, TO_DO, before = ids[1], after = ids[0]))
        assertEquals(listOf(ids[0], ids[3], ids[1], ids[2]), column(TO_DO))
        assertEquals(before.map { it.order }.sorted(), site.tasks().map { it.order }.sorted())
        assertEquals(before.single { it.id == theirs }, site.task(theirs))
        assertEquals(before.map { it.copy(order = 0) }, site.tasks().map { it.copy(order = 0) })

        val review = add("Review", IN_REVIEW)
        assertMoved(move(ids[0], TO_DO, IN_REVIEW, before = review))
        assertEquals(listOf(ids[0], review), column(IN_REVIEW))
    }

    @Test
    fun aDropOutsideItsPriorityLandsAtTheNearestPlaceAndKeepsThePriority() {
        val high = add("High", priority = TaskPriority.HIGH)
        val one = add("One")
        val two = add("Two")
        assertMoved(move(two, TO_DO, TO_DO, before = high))
        assertEquals(listOf(high, two, one), column(TO_DO))
        assertEquals(TaskPriority.MEDIUM, site.task(two)!!.priority)
    }

    @Test
    fun theCardMenuMovesWithoutAScriptToEachOtherStateAndUpAndDown() {
        val ids = (1..3).map { add("Task $it") }
        val low = add("Low", priority = TaskPriority.LOW)
        val html = page("/tasks?project=$work")
        val middle = card(html, ids[1])
        assertEquals(
            listOf("in_progress", "in_review", "done", "backlog"),
            Regex("""<button type="submit" name="state" value="(\w+)"""").findAll(middle).map { it.groupValues[1] }.toList(),
        )
        assertTrue(middle.contains("""<form class="move" method="post" action="/tasks/move?project=$work&amp;task=${ids[1]}&amp;view=board">"""))
        // Up and Down name the neighbour, and the ends of a priority have only one or none.
        assertTrue(middle.contains("""name="before" value="${ids[0]}"><button type="submit">Up</button>"""))
        assertTrue(middle.contains("""name="after" value="${ids[2]}"><button type="submit">Down</button>"""))
        assertFalse(card(html, ids[0]).contains(">Up<"))
        assertFalse(card(html, ids[2]).contains(">Down<"))
        assertFalse(card(html, low).contains(">Up<") || card(html, low).contains(">Down<"))

        // Sent twice, as a double click does, it moves once.
        repeat(2) { assertMoved(move(ids[1], TO_DO, TO_DO, after = ids[2])) }
        assertEquals(listOf(ids[0], ids[2], ids[1], low), column(TO_DO))
        assertMoved(move(ids[1], TO_DO, TO_DO, before = ids[2]))
        assertEquals(listOf(ids[0], ids[1], ids[2], low), column(TO_DO))
    }

    @Test
    fun theRunningTaskHasNoUpOrDownAndIsNoPlaceToMovePast() {
        val one = add("One", IN_PROGRESS)
        val two = add("Two", IN_PROGRESS)
        val running = add("Running", IN_PROGRESS)
        site.seed { startTimer(running) }
        val html = page("/tasks?project=$work")
        assertEquals(listOf(running, one, two), cardIds(columnHtml(html, IN_PROGRESS)))
        assertFalse(card(html, running).contains(">Down<"))
        assertFalse(card(html, one).contains(">Up<"))
        assertTrue(card(html, one).contains("""name="after" value="$two""""))
    }

    // Backlog

    @Test
    fun theBacklogScreenMovesATaskOntoTheBoard() {
        val logo = add("Logo", BACKLOG)
        val plan = add("Plan", BACKLOG, effort = 13, epic = redesign)
        val csv = add("CSV", BACKLOG, effort = 3, epic = hub)
        add("On the board")

        val html = page("/tasks?project=$work&view=backlog")
        assertEquals(
            // The phone's order: by epic, none last.
            listOf("CSV" to "Hub launch", "Plan" to "Tasks redesign", "Logo" to "–"),
            Regex("""<td class="n">(.*?)</td><td class="epic">(.*?)</td>""").findAll(html).map { it.groupValues[1] to it.groupValues[2] }.toList(),
        )
        assertTrue(html.contains("""<td class="epic">Tasks redesign</td><td class="pts">13</td>"""))
        assertTrue(html.contains("""<td class="epic">–</td><td>–</td>"""))
        assertTrue(html.contains("""<a class="close" href="/tasks?project=$work">Close</a>"""))
        assertFalse(html.contains("On the board"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("""name="from" value="backlog"><button class="to-do" type="submit" name="state" value="to_do""""))

        assertMoved(move(csv, BACKLOG, TO_DO, query = "&view=backlog"), "/tasks?project=$work&view=backlog")
        assertEquals(TO_DO, site.task(csv)!!.state)
        assertEquals(listOf(logo, plan), column(BACKLOG))
        assertTrue(page("/tasks?project=$work").contains("""data-task="$csv""""))
        listOf(logo, plan).forEach { assertMoved(move(it, BACKLOG, TO_DO)) }
        assertTrue(page("/tasks?project=$work&view=backlog").contains("Nothing in the Backlog."))
    }

    // Epics

    @Test
    fun theEpicFilterShowsOnlyItsTasksUnderItsGoalAndTotals() {
        add("Dots", DONE, effort = 5, epic = hub, minutes = 340)
        val mine = add("Copy", effort = 8, epic = hub)
        add("Later", BACKLOG, effort = 2, epic = hub)
        add("Elsewhere", effort = 13, epic = redesign)
        add("Nowhere", effort = 1)

        val html = page("/tasks?project=$work&epic=$hub")

        assertEquals(listOf(mine), cardIds(columnHtml(html, TO_DO)))
        assertTrue(text(columnHtml(html, TO_DO)).startsWith("|To do |1|8 pts|"))
        assertFalse(html.contains("Elsewhere") || html.contains("Nowhere"))
        assertTrue(html.contains("""<h1 class="trail"><a href="/tasks?project=$work">Work</a> › Hub launch</h1>"""))
        assertTrue(html.contains("""<p class="goal">Goal: Edit tasks from a computer</p>"""))
        assertTrue(html.contains("""value="5" max="15""""))
        // The Backlog's points count too, as on the phone's epic page: 10 points left at an hour each.
        assertTrue(text(html).contains("|Planned|15 pts|Done|5 pts|Spent|5 h 40 m|Left|≈ 10 h|Total|≈ 15 h 40 m|"))
        assertTrue(html.contains("""href="/tasks?project=$work&amp;view=backlog&amp;epic=$hub">Backlog · 1<"""))
        assertTrue(html.contains("""<summary>Epic: Hub launch<"""))
        // The menu keeps the view and has All first.
        assertTrue(html.contains("""<a href="/tasks?project=$work">All</a><a href="/tasks?project=$work&amp;epic=$hub" aria-current="page">Hub launch</a><a href="/tasks?project=$work&amp;epic=$redesign">Tasks redesign</a>"""))
        // Every form and dialog keeps the filter.
        assertMoved(move(mine, TO_DO, IN_PROGRESS, query = "&epic=$hub"), "/tasks?project=$work&epic=$hub")
        val backlog = page("/tasks?project=$work&view=backlog&epic=$hub")
        assertTrue(backlog.contains("Later") && !backlog.contains("Elsewhere"))
        assertTrue(backlog.contains("""<a class="close" href="/tasks?project=$work&amp;epic=$hub">Close</a>"""))
        assertFalse(page("/tasks?project=$work").contains("class=\"totals\""))
    }

    @Test
    fun aProjectWithoutEpicsHasNoFilterAndAnEpicWithNothingPlannedNoEstimate() {
        val lab = site.seed { createProject("Lab", ProjectType.DEVELOPMENT)!! }
        assertFalse(page("/tasks?project=$lab").contains("Epic: All"))
        assertTrue(page("/tasks?project=$work").contains("Epic: All"))
        val html = page("/tasks?project=$work&epic=$redesign")
        assertTrue(text(html).contains("|Planned|0 pts|Done|0 pts|Spent|0 m|Left|–|Total|–|"))
        assertTrue(html.contains("""value="0" max="1""""))
        assertFalse(html.contains("Goal:"))
    }

    @Test
    fun reorderingAFilteredBoardFollowsTheVisibleNeighboursAndKeepsTheHiddenOnesInOrder() {
        val a = add("A", epic = hub)
        val hidden1 = add("H1")
        val b = add("B", epic = hub)
        val hidden2 = add("H2", epic = redesign)
        val c = add("C", epic = hub)
        val shown = { cardIds(columnHtml(page("/tasks?project=$work&epic=$hub"), TO_DO)) }
        assertEquals(listOf(a, b, c), shown())
        // Down goes past the next card shown, not a hidden one.
        assertTrue(card(page("/tasks?project=$work&epic=$hub"), a).contains("""name="after" value="$b""""))
        assertMoved(move(c, TO_DO, TO_DO, before = b, after = a, query = "&epic=$hub"), "/tasks?project=$work&epic=$hub")
        assertEquals(listOf(a, c, b), shown())
        assertEquals(listOf(hidden1, hidden2), column(TO_DO).filter { it == hidden1 || it == hidden2 })
        assertMoved(move(a, TO_DO, TO_DO, after = b, query = "&epic=$hub"), "/tasks?project=$work&epic=$hub")
        assertEquals(listOf(c, b, a), shown())
        assertEquals(listOf(hidden1, hidden2), column(TO_DO).filter { it == hidden1 || it == hidden2 })
    }

    // Add, edit, date, priority, delete

    @Test
    fun addPutsTheTaskInToDoAndInTheEpicShown() {
        val html = page("/tasks?project=$work")
        assertEquals(1, Regex("<form class=\"add\"").findAll(html).count())
        assertTrue(columnHtml(html, TO_DO).contains("""<form class="add" method="post" action="/tasks/add?project=$work&amp;view=board">"""))
        assertMoved(site.post("/tasks/add?project=$work&view=board", cookie, "text" to "  Milk  "))
        val milk = site.tasks().last()
        assertEquals(listOf("Milk", TO_DO, null, work, null), listOf(milk.text, milk.state, milk.epicId, milk.projectId, milk.dueDate))

        assertTrue(page("/tasks?project=$work&epic=$hub").contains("""action="/tasks/add?project=$work&amp;view=board&amp;epic=$hub""""))
        assertMoved(site.post("/tasks/add?project=$work&view=board&epic=$hub", cookie, "text" to "Copy"), "/tasks?project=$work&epic=$hub")
        assertEquals(hub, site.tasks().last().epicId)
        assertEquals(400, site.post("/tasks/add?project=$work&view=board", cookie, "text" to "  ").status)
        assertEquals(2, site.tasks().size)
        assertFalse(page("/tasks?project=$work&view=backlog").contains("class=\"add\""))
    }

    @Test
    fun editDatePriorityAndDeleteWorkAsForAToDoTask() {
        val id = add("Invoise", effort = 2, epic = hub)
        val other = add("Other", priority = TaskPriority.HIGH)
        val q = "project=$work&task=$id&epic=$hub"
        val back = "/tasks?project=$work&epic=$hub"

        val editing = page("/tasks/edit?$q")
        assertTrue(card(editing, id).contains("""value="Invoise" autocomplete="off" required autofocus"""))
        assertTrue(card(editing, id).contains("""href="/tasks?project=$work&amp;epic=$hub">Cancel"""))
        val blank = site.post("/tasks/edit?$q&view=board", cookie, "text" to " ")
        assertEquals(400, blank.status)
        assertTrue(card(blank.bodyText(), id).contains("Type the task first."))
        assertMoved(site.post("/tasks/edit?$q&view=board", cookie, "text" to "Invoice"), back)

        assertTrue(page("/tasks/date?$q").contains("""<h2 id="dialog-title">Due date</h2>"""))
        assertMoved(site.post("/tasks/date?$q&view=board", cookie, "date" to "2026-12-12"), back)
        assertTrue(page("/tasks/priority?$q").contains("""<h2 id="dialog-title">Priority</h2>"""))
        assertMoved(site.post("/tasks/priority?$q&view=board", cookie, "priority" to "high"), back)
        val stored = site.task(id)!!
        assertEquals("Invoice", stored.text)
        assertEquals(LocalDate.of(2026, 12, 12), stored.dueDate)
        assertEquals(TaskPriority.HIGH, stored.priority)
        assertEquals(listOf(TO_DO, 2, hub), listOf(stored.state, stored.effort, stored.epicId))
        // A new priority goes to the end of its group, as on the phone.
        assertEquals(listOf(other, id), column(TO_DO))

        val dialog = page("/tasks/delete?$q")
        assertTrue(dialog.contains("inert") && dialog.contains("Delete this task?"))
        assertFalse("No drag and drop behind a dialog", dialog.contains("<script>"))
        assertMoved(site.post("/tasks/delete?$q&view=board", cookie, "confirm" to "1"), back)
        assertNull(site.task(id))
        assertNotNull(site.task(other))
    }

    @Test
    fun aTaskIsEditedOnThePageThatShowsIt() {
        val later = add("Later", BACKLOG)
        val html = page("/tasks/edit?project=$work&task=$later&epic=$hub")
        assertTrue(html.contains("› Backlog</h1>"))
        assertTrue(html.contains("""value="Later" autocomplete="off" required autofocus"""))
        val copy = add("Copy")
        assertTrue(card(page("/tasks/edit?project=$work&task=$copy&view=backlog"), copy).contains("""value="Copy""""))
    }

    // Refusals

    @Test
    fun whatTheComputerMayNotDoIsRefused() {
        val id = add("Task")
        val other = site.seed { createProject("Other", ProjectType.DEVELOPMENT)!! }
        val theirs = add("Theirs", project = other)
        val inbox = site.seed { createProject("Home", ProjectType.TO_DO)!! }
        val rent = site.seed { add(text = "Rent", projectId = inbox)!! }
        val before = site.tasks()

        val gone = "This task is no longer on the phone."
        assertRefused(move(theirs, TO_DO, DONE), 404, gone)
        assertRefused(site.post("/tasks/edit?project=$work&view=board&task=$theirs", cookie, "text" to "x"), 404, gone)
        assertRefused(site.post("/tasks/delete?project=$work&view=board&task=$theirs", cookie), 404, gone)
        assertRefused(move(99, TO_DO, DONE), 404, gone)
        assertRefused(move(id, TO_DO, DONE, project = 99), 404, "This project is no longer on the phone.")
        assertRefused(move(rent, TO_DO, DONE, project = inbox), 400, "Only Development tasks move between states.")
        assertRefused(site.post("/tasks/done?project=$work&view=board&task=$id", cookie, "done" to "1"), 400, "Move a Development task to another state instead.")
        assertEquals(400, site.post("/tasks/clear-checked?project=$work&view=board", cookie).status)
        assertEquals(400, site.post("/tasks/reset?project=$work&view=board", cookie).status)
        assertEquals(400, site.post("/tasks/date?project=$work&view=board", cookie, "date" to "2026-12-12").status)

        val target = "/tasks/move?project=$work&task=$id&view=board"
        assertEquals(400, site.post(target, cookie, "from" to "to_do", "state" to "blocked").status)
        assertEquals(400, site.post(target, cookie, "from" to "to_do").status)
        assertEquals(400, site.post(target, cookie, "state" to "done").status)
        assertEquals(400, site.post(target, cookie, "from" to "to_do", "state" to "to_do", "before" to "-1").status)
        assertEquals(413, site.post(target, cookie, "from" to "to_do", "state" to "x".repeat(17_000)).status)
        assertEquals(405, site.get(target, cookie).status)
        assertEquals(before, site.tasks())
    }

    @Test
    fun anUnknownViewIsTheBoardAndAnUnknownEpicAPage() {
        assertTrue(page("/tasks?project=$work&view=%3Cb%3E").contains("""id="board""""))
        listOf("99", "", "x", "-1", "99999999999999999999").forEach { epic ->
            assertRefused(site.get("/tasks?project=$work&epic=$epic", cookie), 404, "This epic is no longer on the phone.")
        }
        val before = site.tasks()
        assertEquals(404, site.post("/tasks/add?project=$work&view=board&epic=99", cookie, "text" to "Lost").status)
        assertEquals(before, site.tasks())
    }

    // The phone saves between the computer's read and its edit

    @Test
    fun aChangeLandingAfterThePhoneChangedTheProjectsTypeStoresNothingAndSaysSo() {
        val id = add("Task")
        val writes: List<() -> HttpResponse> = listOf(
            { move(id, TO_DO, DONE) },
            { site.post("/tasks/add?project=$work&view=board", cookie, "text" to "Late") },
            { site.post("/tasks/edit?project=$work&view=board&task=$id", cookie, "text" to "Late") },
            { site.post("/tasks/date?project=$work&view=board&task=$id", cookie, "date" to "2026-12-12") },
            { site.post("/tasks/priority?project=$work&view=board&task=$id", cookie, "priority" to "low") },
            { site.post("/tasks/delete?project=$work&view=board&task=$id", cookie) },
        )
        val before = site.tasks()
        writes.forEach { write ->
            store.phoneEdit = { phone.setProjectType(work, ProjectType.SIMPLE_LIST) }
            assertRefused(write(), 409, "This project's type changed on the phone, so nothing was changed.")
            assertEquals(before, site.tasks())
            site.seed { setProjectType(work, ProjectType.DEVELOPMENT) }
        }
        writes.forEach { write ->
            store.phoneEdit = { phone.setProjectType(work, ProjectType.HABIT_TRACKER) }
            assertEquals(403, write().status)
            assertEquals(before, site.tasks())
            site.seed { setProjectType(work, ProjectType.DEVELOPMENT) }
        }
    }

    @Test
    fun aBoardLeftOpenWhileThePhoneChangedTheProjectsTypeStoresNothingAndSaysSo() {
        val id = add("Task", epic = hub)
        // Every form the board, its filter, the list, the Backlog and their dialogs draw says it is a board's.
        listOf("", "&epic=$hub", "&view=list", "&view=backlog").forEach { view ->
            val pages = listOf("/tasks?", "/tasks/edit?task=$id&", "/tasks/date?task=$id&", "/tasks/priority?task=$id&", "/tasks/delete?task=$id&")
            pages.forEach { path ->
                val html = page("${path}project=$work$view")
                Regex("""action="(/tasks/[^"]*)"""").findAll(html).forEach { assertTrue(it.value, it.value.contains("&amp;view=")) }
            }
        }
        ProjectType.entries.filter { it != ProjectType.DEVELOPMENT && it != ProjectType.HABIT_TRACKER }.forEach { type ->
            site.seed { setProjectType(work, type) }
            val before = site.tasks()
            listOf("board", "list", "backlog").forEach { view ->
                val query = "project=$work&task=$id&view=$view"
                listOf(
                    move(id, TO_DO, DONE, query = "&view=$view"),
                    site.post("/tasks/add?project=$work&view=$view&epic=$hub", cookie, "text" to "Late"),
                    site.post("/tasks/edit?$query", cookie, "text" to "Late"),
                    site.post("/tasks/date?$query", cookie, "date" to "2026-12-12"),
                    site.post("/tasks/priority?$query", cookie, "priority" to "low"),
                    site.post("/tasks/delete?$query", cookie),
                ).forEach { assertRefused(it, 409, "This project's type changed on the phone, so nothing was changed.") }
            }
            assertEquals(before, site.tasks())
        }
    }

    @Test
    fun aListLeftOpenWhileThePhoneMadeTheProjectADevelopmentOneStoresNothingAndSaysSo() {
        val id = add("Task")
        val before = site.tasks()
        // The forms of every list type name no view; a To-do list's name its tab.
        listOf("", "&tab=today").forEach { tab ->
            val query = "project=$work&task=$id$tab"
            listOf(
                site.post("/tasks/add?project=$work$tab", cookie, "text" to "Late", "amount" to "2"),
                site.post("/tasks/done?$query", cookie, "done" to "1"),
                site.post("/tasks/edit?$query", cookie, "text" to "Late"),
                site.post("/tasks/date?$query", cookie, "date" to "2026-12-12"),
                site.post("/tasks/priority?$query", cookie, "priority" to "low"),
                site.post("/tasks/delete?$query", cookie),
                site.post("/tasks/clear-checked?project=$work$tab", cookie),
                site.post("/tasks/reset?project=$work$tab", cookie),
            ).forEach { assertRefused(it, 409, "This project's type changed on the phone, so nothing was changed.") }
        }
        assertEquals(before, site.tasks())
    }

    @Test
    fun aChangeLandingAfterThePhoneDeletedTheTaskProjectOrEpicStoresNothing() {
        val id = add("Task", epic = hub)
        val keep = add("Keep")
        val writes: List<(Long) -> HttpResponse> = listOf(
            { move(it, TO_DO, DONE) },
            { site.post("/tasks/edit?project=$work&view=board&task=$it", cookie, "text" to "Late") },
            { site.post("/tasks/delete?project=$work&view=board&task=$it", cookie) },
        )
        writes.forEach { write ->
            val task = add("Going")
            val before = site.tasks().filter { it.id != task }
            store.phoneEdit = { phone.delete(task) }
            assertRefused(write(task), 404, "This task is no longer on the phone.")
            assertEquals(before, site.tasks())
        }
        store.phoneEdit = { phone.deleteEpic(work, hub) }
        assertRefused(site.post("/tasks/add?project=$work&view=board&epic=$hub", cookie, "text" to "Late"), 404, "This epic is no longer on the phone.")
        assertEquals(listOf(id, keep), site.tasks().map { it.id })
        store.phoneEdit = { phone.deleteProject(work) }
        assertRefused(move(id, TO_DO, DONE), 404, "This project is no longer on the phone.")
        assertTrue(site.tasks().isEmpty())
    }

    @Test
    fun aStaleBoardNeverMovesTheWrongTask() {
        val ids = (1..3).map { add("Task $it") }
        // The phone finished the task after the board was drawn: it stays Done, with its time.
        store.phoneEdit = { phone.setState(ids[0], DONE) }
        assertRefused(move(ids[0], TO_DO, IN_PROGRESS), 409, "The board changed on the phone, so nothing was moved. Open it again.")
        val done = site.task(ids[0])!!
        assertTrue(done.isDone)
        // Already where it was sent.
        assertMoved(move(ids[0], TO_DO, DONE))
        assertEquals(done, site.task(ids[0]))
        // The card it was dropped on is gone: no other task takes its place.
        store.phoneEdit = { phone.delete(ids[1]) }
        val third = site.task(ids[2])
        assertRefused(move(ids[2], TO_DO, TO_DO, before = ids[1]), 409, "The board changed on the phone, so nothing was moved. Open it again.")
        assertEquals(third, site.task(ids[2]))
        // To another column the state still changes.
        assertMoved(move(ids[2], TO_DO, IN_REVIEW, before = ids[1]))
        assertEquals(IN_REVIEW, site.task(ids[2])!!.state)
        // A neighbour of another project is no place either.
        val other = site.seed { createProject("Other", ProjectType.DEVELOPMENT)!! }
        val theirs = add("Theirs", project = other)
        assertEquals(409, move(ids[2], IN_REVIEW, IN_REVIEW, before = theirs).status)
    }

    @Test
    fun aMoveIsOneEdit() {
        val one = add("One", IN_REVIEW)
        val two = add("Two")
        store.edits = 0
        assertMoved(move(two, TO_DO, IN_REVIEW, before = one))
        assertEquals(1, store.edits)
    }

    @Test
    fun aMoveSentAfterTheSessionEndedChangesNothingAndComesBackToTheSameBoard() {
        val id = add("Task")
        val before = site.tasks()
        val response = site.post(
            "/tasks/move?project=$work&task=$id&view=list&epic=$hub", null, "from" to "to_do", "state" to "done",
        )
        assertMoved(response, "/tasks?project=$work&view=list&epic=$hub")
        assertEquals(before, site.tasks())
        // A habit's day still goes back to its year.
        assertMoved(site.post("/tasks/habit-day?project=9&habit=1&view=list", null, "date" to "2026-12-09"), "/tasks?project=9")
    }

    // Safety

    @Test
    fun everyNameGoalAndTextIsEscaped() {
        val bad = """<b onclick="x">'&"""
        val escaped = LanPages.escape(bad)
        site.seed { renameProject(work, bad) }
        val epic = site.seed { createEpic(work, bad, bad)!! }
        val states = listOf(TO_DO, IN_PROGRESS, IN_REVIEW, DONE, BACKLOG)
        val ids = states.map { add(bad, it, epic = epic, effort = 1, minutes = 5) }
        val targets = listOf("", "&view=list", "&view=backlog").flatMap { listOf("/tasks?project=$work$it", "/tasks?project=$work$it&epic=$epic") } +
            listOf("edit", "date", "priority", "delete").map { "/tasks/$it?project=$work&task=${ids[0]}" } +
            "/tasks/edit?project=$work&task=${ids[4]}"
        targets.forEach { target ->
            val html = page(target)
            assertTrue(target, html.contains(escaped))
            assertFalse(target, html.contains("<b onclick"))
            // No inline styles or handlers, which the policy would refuse.
            val tags = Regex("<[a-z][^>]*>").findAll(html.replace(Regex("<script>.*?</script>", RegexOption.DOT_MATCHES_ALL), "")).map { it.value }
            assertTrue(target, tags.none { tag -> Regex("""\s(style|on\w+)=""").containsMatchIn(tag.replace(Regex("\"[^\"]*\""), "\"\"")) })
        }
    }

    @Test
    fun theBoardsStyleAndScriptAreAllowedByHashAndNothingElseIs() {
        val inbox = site.seed { createProject("Home", ProjectType.TO_DO)!! }
        val response = site.get("/tasks?project=$work", cookie)
        val html = response.bodyText()
        val csp = response.header("Content-Security-Policy")!!
        fun one(tag: String, page: String) = Regex("<$tag>(.*?)</$tag>", RegexOption.DOT_MATCHES_ALL).findAll(page).single().groupValues[1]
        fun hash(text: String) =
            "'sha256-" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(text.toByteArray())) + "'"
        assertTrue(csp, Regex("style-src ([^;]*);").find(csp)!!.groupValues[1].split(' ').contains(hash(one("style", html))))
        assertTrue(csp, Regex("script-src ([^;]*);").find(csp)!!.groupValues[1].split(' ').contains(hash(one("script", html))))
        assertTrue(csp, csp.startsWith("default-src 'none';"))
        assertFalse(csp, csp.contains("unsafe"))
        // The other Tasks pages keep their style and have no script.
        val list = page("/tasks?project=$inbox")
        assertTrue(one("style", html).startsWith(one("style", list)))
        assertFalse(one("style", list).contains(".board"))
        assertFalse(list.contains("<script>"))
    }

    @Test
    fun theScriptsFormAndCardsCarryWhatADropSends() {
        val id = add("Task")
        val html = page("/tasks?project=$work")
        assertTrue(html.contains("""<form id="board-move" method="post""""))
        listOf("state", "from", "before", "after").forEach { assertTrue(it, html.contains("""<input type="hidden" name="$it">""")) }
        assertTrue(card(html, id).contains("""data-move="/tasks/move?project=$work&amp;task=$id&amp;view=board""""))
    }
}
