package com.elvisgastelum.einklauncher.lan

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * The Tasks lists of the LAN site (screens 31 to 31e) for the Simple list, Shopping and Checklist types, the project
 * switcher, and the guards every route shares: unknown ids, other projects' tasks, wrong types, phone-only types and
 * escaping. Each test goes through the router with a signed-in session and reads the stored result back.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanTasksListsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var site: TasksSite
    private lateinit var cookie: String

    @Before
    fun setUp() {
        site = TasksSite(temp.root)
        cookie = site.signIn()
    }

    @After
    fun tearDown() {
        site.close()
    }

    private fun simple(name: String = "Errands") = site.seed { createProject(name, ProjectType.SIMPLE_LIST)!! }

    private fun shopping(name: String = "Groceries") = site.seed { createProject(name, ProjectType.SHOPPING)!! }

    private fun checklist(name: String = "Trip") = site.seed { createProject(name, ProjectType.CHECKLIST)!! }

    private fun page(target: String) = site.get(target, cookie).bodyText()

    private fun post(target: String, vararg fields: Pair<String, String>) = site.post(target, cookie, *fields)

    // Switcher

    @Test
    fun tasksOpensTheFirstToDoProjectWithTheSwitcherOnTop() {
        val errands = simple()
        val response = site.get("/tasks", cookie)
        assertEquals(200, response.status)
        val html = response.bodyText()
        assertTrue(html.contains("""<h1 class="trail">Inbox</h1>"""))
        assertTrue(
            html.contains(
                """<nav class="hubline" aria-label="Site"><span><a href="/">E-Ink Launcher</a> › Tasks · </span><details class="menu switcher">""",
            ),
        )
        val inbox = """<a href="/tasks?project=1" aria-current="page">Inbox</a>"""
        val other = """<a href="/tasks?project=$errands">Errands</a>"""
        assertTrue(html.contains(inbox + other))
        assertEquals(1, Regex("""aria-current="page">""").findAll(html).count { it.range.first < html.indexOf("</nav>") })

        val moved = page("/tasks?project=$errands")
        assertTrue(moved.contains("""<h1 class="trail">Errands</h1>"""))
        assertTrue(moved.contains("""<a href="/tasks?project=1">Inbox</a><a href="/tasks?project=$errands" aria-current="page">Errands</a>"""))
        assertFalse(moved.contains("""<a href="/tasks?project=1" aria-current="page">"""))
    }

    @Test
    fun anUnknownOrMalformedProjectIsNotOnThePhone() {
        for (target in listOf("/tasks?project=999", "/tasks?project=abc", "/tasks?project=-1")) {
            val response = site.get(target, cookie)
            assertEquals(target, 404, response.status)
            assertTrue(target, response.bodyText().contains("This project is no longer on the phone."))
        }
    }

    // Simple list

    @Test
    fun addTrimsTheTextAndKeepsItAtTheEnd() {
        val id = simple()
        site.seed { add(text = "First", projectId = id) }
        val response = post("/tasks/add?project=$id", "text" to "  Buy stamps  ")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        assertEquals(listOf("First", "Buy stamps"), site.tasks().filter { it.projectId == id }.map { it.text })
        assertTrue(page("/tasks?project=$id").contains("Buy stamps"))
    }

    @Test
    fun addRefusesBlankTextAndStoresNothing() {
        val id = simple()
        val response = post("/tasks/add?project=$id", "text" to "   ")
        assertEquals(400, response.status)
        assertTrue(response.bodyText().contains("Type the task first."))
        assertTrue(site.tasks().isEmpty())
    }

    @Test
    fun editShowsTheRowAsAFieldAndSavesTheNewText() {
        val id = simple()
        val task = site.seed { add(text = "Old", projectId = id)!! }
        val shown = site.get("/tasks/edit?project=$id&task=$task", cookie)
        assertEquals(200, shown.status)
        assertTrue(shown.bodyText().contains("""<input class="field" id="edit-text" name="text" type="text" value="Old""""))

        val saved = post("/tasks/edit?project=$id&task=$task", "text" to "New")
        assertEquals(303, saved.status)
        assertEquals("/tasks?project=$id", saved.header("Location"))
        assertEquals("New", site.task(task)!!.text)
        val list = page("/tasks?project=$id")
        assertTrue(list.contains("New"))
        assertFalse(list.contains("""value="Old""""))
    }

    @Test
    fun editRefusesBlankTextAndKeepsTheField() {
        val id = simple()
        val task = site.seed { add(text = "Old", projectId = id)!! }
        val response = post("/tasks/edit?project=$id&task=$task", "text" to "  ")
        assertEquals(400, response.status)
        val html = response.bodyText()
        assertTrue(html.contains("Type the task first."))
        assertTrue(html.contains("""id="edit-text""""))
        assertEquals("Old", site.task(task)!!.text)
    }

    @Test
    fun tickAndRestoreMoveATaskBetweenOpenAndDone() {
        val id = simple()
        val first = site.seed { add(text = "First", projectId = id)!! }
        val second = site.seed { add(text = "Second", projectId = id)!! }
        val done = "/tasks/done?project=$id&task=$first"

        val ticked = post(done, "done" to "1")
        assertEquals(303, ticked.status)
        assertEquals("/tasks?project=$id", ticked.header("Location"))
        assertEquals(Instant.parse(TasksSite.NOW), site.task(first)!!.doneAt)
        val html = page("/tasks?project=$id")
        assertTrue(html.contains("""<tr class="done">"""))
        assertTrue(html.contains("""aria-checked="true" aria-label="First""""))
        assertTrue(html.indexOf("Second") < html.indexOf("First"))

        val restored = post(done, "done" to "0")
        assertEquals(303, restored.status)
        assertNull(site.task(first)!!.doneAt)
        assertFalse(page("/tasks?project=$id").contains("""<tr class="done">"""))

        val before = site.tasks()
        val refused = post(done, "done" to "2")
        assertEquals(400, refused.status)
        assertEquals(before, site.tasks())
        assertNull(site.task(second)!!.doneAt)
    }

    @Test
    fun deleteAsksFirstThenRemovesOnlyThatTask() {
        val id = simple()
        val keep = site.seed { add(text = "Keep", projectId = id)!! }
        val drop = site.seed { add(text = "Drop", projectId = id)!! }
        val shown = site.get("/tasks/delete?project=$id&task=$drop", cookie)
        assertEquals(200, shown.status)
        val html = shown.bodyText()
        assertTrue(html.contains("Delete this task?"))
        assertTrue(html.contains("&quot;Drop&quot; is deleted from the phone."))
        assertEquals(2, site.tasks().size)

        val response = post("/tasks/delete?project=$id&task=$drop", "confirm" to "1")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        assertNull(site.task(drop))
        assertEquals("Keep", site.task(keep)!!.text)
        assertFalse(page("/tasks?project=$id").contains("Drop"))
    }

    // Shopping

    @Test
    fun shoppingAddKeepsTheAmountAndTheListedAisle() {
        val id = shopping()
        val response = post("/tasks/add?project=$id", "text" to "Eggs", "amount" to "12", "aisle" to "dairy")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        val eggs = site.tasks().single()
        assertEquals(12, eggs.amount)
        assertEquals("Dairy", eggs.aisle)
        val html = page("/tasks?project=$id")
        assertTrue(html.contains("""<tr class="heading"><th colspan="4" scope="colgroup">Dairy</th></tr>"""))
        assertTrue(html.contains("×12"))
    }

    @Test
    fun shoppingAddRefusesABadAmountOrAisleAndStoresNothing() {
        val id = shopping()
        for (amount in listOf("0", "1000", "abc", "1.5")) {
            val response = post("/tasks/add?project=$id", "text" to "Eggs", "amount" to amount)
            assertEquals(amount, 400, response.status)
            assertTrue(amount, response.bodyText().contains("The amount must be a number from 1 to 999."))
        }
        val aisle = post("/tasks/add?project=$id", "text" to "Eggs", "aisle" to "Garage")
        assertEquals(400, aisle.status)
        assertTrue(aisle.bodyText().contains("That aisle isn&#39;t on this list."))
        assertTrue(site.tasks().isEmpty())

        val blank = post("/tasks/add?project=$id", "text" to "Eggs", "amount" to "")
        assertEquals(303, blank.status)
        val eggs = site.tasks().single()
        assertNull(eggs.amount)
        assertNull(eggs.aisle)
    }

    @Test
    fun aTickedShoppingItemMovesToInTheCartAfterTheOpenAisles() {
        val id = shopping()
        val milk = site.seed { add(text = "Milk", projectId = id, aisle = "Dairy")!! }
        site.seed { add(text = "Bread", projectId = id, aisle = "Bakery") }
        val before = page("/tasks?project=$id")
        assertFalse(before.contains("In the cart"))

        val response = post("/tasks/done?project=$id&task=$milk", "done" to "1")
        assertEquals(303, response.status)
        assertEquals(Instant.parse(TasksSite.NOW), site.task(milk)!!.doneAt)
        val html = page("/tasks?project=$id")
        val cart = html.indexOf("""scope="colgroup">In the cart</th>""")
        assertTrue(cart > 0)
        assertTrue(html.indexOf("Bread") < cart)
        assertTrue(cart < html.indexOf("""aria-label="Milk""""))
    }

    @Test
    fun clearCheckedAsksThenRemovesTickedItemsAndRemembersThem() {
        val id = shopping()
        val milk = site.seed { add(text = "Milk", projectId = id)!! }
        val eggs = site.seed { add(text = "Eggs", projectId = id)!! }
        val bread = site.seed { add(text = "Bread", projectId = id)!! }
        val target = "/tasks/clear-checked?project=$id"
        assertFalse(page("/tasks?project=$id").contains("Clear checked"))

        val none = site.get(target, cookie)
        assertEquals(303, none.status)
        assertEquals("/tasks?project=$id", none.header("Location"))

        site.seed { setDone(milk, true) }
        site.seed { setDone(eggs, true) }
        assertTrue(page("/tasks?project=$id").contains("""<a href="/tasks/clear-checked?project=$id">Clear checked</a>"""))
        val shown = site.get(target, cookie)
        assertEquals(200, shown.status)
        assertTrue(shown.bodyText().contains("Clear 2 checked items?"))
        assertTrue(shown.bodyText().contains("They leave the list and come back as suggestions."))
        assertEquals(3, site.tasks().size)

        val response = post(target, "confirm" to "1")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        assertEquals(listOf(bread), site.tasks().map { it.id })
        assertEquals(setOf("Milk", "Eggs"), site.project(id).shopping!!.history.map { it.text }.toSet())
    }

    @Test
    fun shoppingEditChangesTheTextAndKeepsTheAmountAndAisle() {
        val id = shopping()
        val milk = site.seed { add(text = "Milk", projectId = id, amount = 2, aisle = "Dairy")!! }

        val response = post("/tasks/edit?project=$id&task=$milk", "text" to "Oat milk")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        val stored = site.task(milk)!!
        assertEquals("Oat milk", stored.text)
        assertEquals(2, stored.amount)
        assertEquals("Dairy", stored.aisle)
        assertFalse(stored.isDone)
    }

    @Test
    fun shoppingRestoreTakesAnItemOutOfTheCartWithItsAmountAndAisle() {
        val id = shopping()
        val milk = site.seed { add(text = "Milk", projectId = id, amount = 2, aisle = "Dairy")!! }
        site.seed { setDone(milk, true) }
        assertTrue(page("/tasks?project=$id").contains("""scope="colgroup">In the cart</th>"""))

        val response = post("/tasks/done?project=$id&task=$milk", "done" to "0")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        val stored = site.task(milk)!!
        assertNull(stored.doneAt)
        assertEquals(2, stored.amount)
        assertEquals("Dairy", stored.aisle)
        val html = page("/tasks?project=$id")
        assertFalse(html.contains("In the cart"))
        assertTrue(html.contains("""aria-checked="false" aria-label="Milk""""))
    }

    @Test
    fun shoppingDeleteRemovesOnlyThatItemAndTheOthersKeepTheirAmountAndAisle() {
        val id = shopping()
        val milk = site.seed { add(text = "Milk", projectId = id, amount = 2, aisle = "Dairy")!! }
        val eggs = site.seed { add(text = "Eggs", projectId = id, amount = 12, aisle = "Dairy")!! }
        val shown = site.get("/tasks/delete?project=$id&task=$milk", cookie)
        assertEquals(200, shown.status)
        assertTrue(shown.bodyText().contains("Delete this task?"))
        assertEquals(2, site.tasks().size)

        val response = post("/tasks/delete?project=$id&task=$milk")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        assertNull(site.task(milk))
        val kept = site.task(eggs)!!
        assertEquals(12, kept.amount)
        assertEquals("Dairy", kept.aisle)
        assertEquals(listOf(eggs), site.tasks().map { it.id })
    }

    // Checklist

    @Test
    fun checklistAddPutsAStepInAListedGroup() {
        val id = checklist()
        site.seed { addGroup(id, "Pack") }
        site.seed { addGroup(id, "On the day") }
        val response = post("/tasks/add?project=$id", "text" to "Passport", "group" to "pack")
        assertEquals(303, response.status)
        assertEquals("Pack", site.tasks().single().group)

        val refused = post("/tasks/add?project=$id", "text" to "Kayak", "group" to "Garage")
        assertEquals(400, refused.status)
        assertTrue(refused.bodyText().contains("That group isn&#39;t in this checklist."))
        assertEquals(1, site.tasks().size)

        val html = page("/tasks?project=$id")
        assertTrue(html.contains("""scope="colgroup">Pack</th>"""))
        assertTrue(html.contains("""<select class="field" id="add-group" name="group">"""))
        assertTrue(html.contains("""<option value="Pack">Pack</option>"""))
        // The group added last is the one Add uses next, as on the phone.
        assertTrue(html.contains("""<option value="On the day" selected>On the day</option>"""))
    }

    @Test
    fun checklistDateIsSetAndClearedFromItsOwnDialog() {
        val id = checklist()
        site.seed { addGroup(id, "Pack") }
        site.seed { add(text = "Passport", projectId = id, group = "Pack") }
        val shown = site.get("/tasks/date?project=$id", cookie)
        assertEquals(200, shown.status)
        assertTrue(shown.bodyText().contains("""<h2 id="dialog-title">Date</h2>"""))

        val set = post("/tasks/date?project=$id", "date" to "2026-12-19")
        assertEquals(303, set.status)
        assertEquals("/tasks?project=$id", set.header("Location"))
        assertEquals(LocalDate.of(2026, 12, 19), site.project(id).date)
        assertTrue(page("/tasks?project=$id").contains("""<p class="sub" id="status">Sat, Dec 19 · in 9 days · 0 of 1 done</p>"""))

        val cleared = post("/tasks/date?project=$id", "date" to "")
        assertEquals(303, cleared.status)
        assertNull(site.project(id).date)
        assertTrue(page("/tasks?project=$id").contains("""<p class="sub" id="status">0 of 1 done</p>"""))

        val bad = post("/tasks/date?project=$id", "date" to "2026-02-30")
        assertEquals(400, bad.status)
        assertTrue(bad.bodyText().contains("That date couldn&#39;t be read."))
        assertNull(site.project(id).date)
    }

    @Test
    fun resetUntickesEveryStepOfThatChecklistOnly() {
        val id = checklist()
        val other = checklist("Move")
        val one = site.seed { add(text = "One", projectId = id)!! }
        val two = site.seed { add(text = "Two", projectId = id)!! }
        val three = site.seed { add(text = "Three", projectId = id)!! }
        val elsewhere = site.seed { add(text = "Boxes", projectId = other)!! }
        site.seed { setDone(one, true) }
        site.seed { setDone(two, true) }
        site.seed { setDone(elsewhere, true) }

        val shown = site.get("/tasks/reset?project=$id", cookie)
        assertEquals(200, shown.status)
        assertTrue(shown.bodyText().contains("Reset this checklist?"))
        assertTrue(site.task(one)!!.isDone)

        val response = post("/tasks/reset?project=$id", "confirm" to "1")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        assertEquals(4, site.tasks().size)
        for (task in listOf(one, two, three)) assertFalse(site.task(task)!!.isDone)
        assertTrue(site.task(elsewhere)!!.isDone)
    }

    @Test
    fun checklistTickTicksTheStepAndKeepsItsGroup() {
        val id = checklist()
        site.seed { addGroup(id, "Pack") }
        val passport = site.seed { add(text = "Passport", projectId = id, group = "Pack")!! }

        val response = post("/tasks/done?project=$id&task=$passport", "done" to "1")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        val stored = site.task(passport)!!
        assertEquals(Instant.parse(TasksSite.NOW), stored.doneAt)
        assertEquals("Pack", stored.group)
        assertTrue(page("/tasks?project=$id").contains("""aria-checked="true" aria-label="Passport""""))
    }

    @Test
    fun checklistRestoreUntickesTheStepAndKeepsItsGroup() {
        val id = checklist()
        site.seed { addGroup(id, "Pack") }
        val passport = site.seed { add(text = "Passport", projectId = id, group = "Pack")!! }
        site.seed { setDone(passport, true) }

        val response = post("/tasks/done?project=$id&task=$passport", "done" to "0")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        val stored = site.task(passport)!!
        assertNull(stored.doneAt)
        assertEquals("Pack", stored.group)
        assertTrue(page("/tasks?project=$id").contains("""<p class="sub" id="status">0 of 1 done</p>"""))
    }

    @Test
    fun checklistEditChangesTheStepAndKeepsItsGroup() {
        val id = checklist()
        site.seed { addGroup(id, "Pack") }
        val passport = site.seed { add(text = "Passport", projectId = id, group = "Pack")!! }

        val response = post("/tasks/edit?project=$id&task=$passport", "text" to "Passport and visa")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        val stored = site.task(passport)!!
        assertEquals("Passport and visa", stored.text)
        assertEquals("Pack", stored.group)
        assertFalse(stored.isDone)
    }

    @Test
    fun checklistDeleteRemovesOnlyThatStepAndTheOthersKeepTheirGroup() {
        val id = checklist()
        site.seed { addGroup(id, "Pack") }
        val passport = site.seed { add(text = "Passport", projectId = id, group = "Pack")!! }
        val charger = site.seed { add(text = "Charger", projectId = id, group = "Pack")!! }

        val response = post("/tasks/delete?project=$id&task=$passport")
        assertEquals(303, response.status)
        assertEquals("/tasks?project=$id", response.header("Location"))
        assertNull(site.task(passport))
        assertEquals("Pack", site.task(charger)!!.group)
        assertEquals(listOf(charger), site.tasks().map { it.id })
    }

    // Types and safety

    @Test
    fun developmentProjectsOpenOnThePhoneOnlyAndHabitTrackersShowTheirHabits() {
        val dev = site.seed { createProject("Build", ProjectType.DEVELOPMENT)!! }
        val habit = site.seed { createProject("Water", ProjectType.HABIT_TRACKER)!! }
        val devPage = page("/tasks?project=$dev")
        assertTrue(devPage.contains("Development projects open on the phone for now."))
        assertFalse(devPage.contains("""class="add""""))
        val habitPage = page("/tasks?project=$habit")
        assertFalse(habitPage.contains("open on the phone for now"))
        assertTrue(habitPage.contains("""<nav class="tabs" aria-label="View">"""))
        assertTrue(habitPage.contains("""<p class="empty">No habits yet.</p>"""))
        assertFalse(habitPage.contains("""class="add""""))

        val before = site.tasks()
        val add = post("/tasks/add?project=$dev", "text" to "Ship")
        assertEquals(403, add.status)
        val habitAdd = post("/tasks/add?project=$habit", "text" to "Ship")
        assertEquals(403, habitAdd.status)
        assertTrue(habitAdd.bodyText().contains("Habit trackers have no tasks to change here."))
        val inbox = site.seed { add(text = "Anything", projectId = dev) }
        val tick = post("/tasks/done?project=$dev&task=$inbox", "done" to "1")
        assertEquals(403, tick.status)
        assertEquals(before.size + 1, site.tasks().size)
        assertNull(site.task(inbox!!)!!.doneAt)
    }

    @Test
    fun actionsOfAnotherTypeAreRefused() {
        val simple = simple()
        val task = site.seed { add(text = "Plain", projectId = simple)!! }
        val priority = post("/tasks/priority?project=$simple&task=$task", "priority" to "high")
        assertEquals(400, priority.status)
        assertTrue(priority.bodyText().contains("Only To-do tasks have a priority."))
        val date = post("/tasks/date?project=$simple&task=$task", "date" to "2026-12-19")
        assertEquals(400, date.status)
        assertTrue(date.bodyText().contains("Only To-do tasks have a due date."))
        assertNull(site.task(task)!!.dueDate)

        val list = checklist()
        assertEquals(400, site.get("/tasks/clear-checked?project=$list", cookie).status)
        assertEquals(400, post("/tasks/clear-checked?project=$list", "confirm" to "1").status)
        val groceries = shopping()
        assertEquals(400, site.get("/tasks/reset?project=$groceries", cookie).status)
        assertEquals(400, post("/tasks/reset?project=$groceries", "confirm" to "1").status)
    }

    @Test
    fun aTaskOfAnotherProjectOrAnUnknownOneIsNotThere() {
        val a = simple("A")
        val b = simple("B")
        val mine = site.seed { add(text = "Mine", projectId = a)!! }
        val theirs = site.seed { add(text = "Theirs", projectId = b)!! }
        val before = site.tasks()
        for (id in listOf(theirs, 999L)) {
            val response = post("/tasks/done?project=$a&task=$id", "done" to "1")
            assertEquals(404, response.status)
            assertTrue(response.bodyText().contains("This task is no longer on the phone."))
            assertEquals(404, post("/tasks/delete?project=$a&task=$id", "confirm" to "1").status)
            assertEquals(404, site.get("/tasks/edit?project=$a&task=$id", cookie).status)
        }
        assertEquals(before, site.tasks())
        assertNull(site.task(mine)!!.doneAt)
    }

    @Test
    fun namesAndTasksAppearOnlyEscaped() {
        val id = simple("<b>Home & \"Co\"</b>")
        site.seed { add(text = "<script>alert(1)</script>", projectId = id) }
        val html = page("/tasks?project=$id")
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("&lt;b&gt;Home &amp; &quot;Co&quot;&lt;/b&gt;"))
        assertFalse(html.contains("<script>"))
        assertFalse(html.contains("<b>Home"))
    }

    @Test
    fun aisleAndGroupNamesAppearOnlyEscaped() {
        val shop = shopping()
        site.seed { addAisle(shop, "<i>Dairy \"A\"</i>") }
        site.seed { add(text = "Milk", projectId = shop, aisle = "<i>Dairy \"A\"</i>") }
        val shopHtml = page("/tasks?project=$shop")
        val aisle = "&lt;i&gt;Dairy &quot;A&quot;&lt;/i&gt;"
        assertTrue(shopHtml.contains("""<option value="$aisle">$aisle</option>"""))
        assertTrue(shopHtml.contains("""<th colspan="4" scope="colgroup">$aisle</th>"""))
        assertFalse(shopHtml.contains("<i>"))

        val trip = checklist()
        site.seed { addGroup(trip, "<u>Bag's</u>") }
        site.seed { add(text = "Socks", projectId = trip, group = "<u>Bag's</u>") }
        val tripHtml = page("/tasks?project=$trip")
        val group = "&lt;u&gt;Bag&#39;s&lt;/u&gt;"
        assertTrue(tripHtml.contains("""<option value="$group""""))
        assertTrue(tripHtml.contains("""<th colspan="4" scope="colgroup">$group</th>"""))
        assertFalse(tripHtml.contains("<u>"))
    }
}
