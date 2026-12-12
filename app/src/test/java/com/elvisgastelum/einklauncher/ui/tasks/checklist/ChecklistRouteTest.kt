package com.elvisgastelum.einklauncher.ui.tasks.checklist

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.tasks.PROJECT_NAME_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_ROW_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val STATUS_LINE_TAG = "tasksStatusLine"

/**
 * The Checklist project screen of the Tasks route: the status line, steps under group headers, the group used last,
 * the ⋯ menu (Set date, Groups, Reset), and the New group page. A tall screen holds the whole page.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ChecklistRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val zone: ZoneId = ZoneOffset.UTC
    private val job = Job()
    private lateinit var repository: TasksRepository

    @Before
    fun setUp() {
        val store: DataStore<Preferences> =
            TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb"))
        repository = TasksRepository(store, clock, { zone }, { Locale.US })
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    /** Shows the route and waits for [title], the title of the project it opens on. */
    private fun show(title: String = "Inbox ▾") {
        compose.setContent {
            EInkTheme {
                PopUpHost {
                    TasksRoute(repository, onClose = {}, locale = Locale.US, zone = zone)
                }
            }
        }
        waitForText(title)
    }

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) { exists(text) }

    private fun waitForGone(text: String) = compose.waitUntil(timeoutMillis = 5_000) { !exists(text) }

    private fun exists(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun popUpAction(label: String) = compose.onNode(inPopUp(label) and hasClickAction())

    private fun popUpOpen() = compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun row(text: String) = compose.onNode(hasTestTag(TASK_ROW_TAG) and hasText(text))

    private fun top(text: String) = compose.onNode(hasText(text)).getUnclippedBoundsInRoot().top

    private fun statusLine() = compose.onNodeWithTag(STATUS_LINE_TAG)

    private fun statusLineExists() = compose.onAllNodesWithTag(STATUS_LINE_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun projects() = runBlocking { repository.projects.first() }

    private fun tasks() = runBlocking { repository.tasks.first() }

    private fun project(name: String) = projects().first { it.name == name }

    private fun task(text: String) = tasks().first { it.text == text }

    private fun makeProject(name: String, type: ProjectType = ProjectType.CHECKLIST): Long =
        runBlocking { repository.createProject(name, type)!! }

    /** Adds a step to [projectId] in [group], done when [done]. */
    private fun step(text: String, projectId: Long, group: String? = null, done: Boolean = false): Long = runBlocking {
        val id = repository.add(text, null, projectId, group)!!
        if (done) repository.setDone(id, true)
        id
    }

    private fun groups(id: Long, vararg names: String) = runBlocking { names.forEach { repository.addGroup(id, it) } }

    private fun openSwitcher(title: String) {
        compose.onNodeWithText(title).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun switchTo(from: String, name: String) {
        openSwitcher(from)
        popUpAction(name).performClick()
        waitForText("$name ▾")
    }

    private fun openMenu(item: String) {
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction(item).performClick()
    }

    private fun showChecklist(name: String = "Lisbon trip") {
        show()
        switchTo("Inbox ▾", name)
    }

    @Test
    fun stepsShowUnderTheirGroupsWithTheDateAndProgressLine() {
        val id = makeProject("Lisbon trip")
        runBlocking { repository.setProjectDate(id, LocalDate.of(2026, 12, 19)) }
        groups(id, "Before you go", "Pack")
        step("Book the hotel", id, "Before you go", done = true)
        step("Passport", id, "Pack", done = true)
        step("Charger", id, "Pack")
        step("Water the plants", id)
        showChecklist()
        waitForText("Charger")
        statusLine().assert(hasText("Sat, Dec 19 · in 7 days · 2 of 4 done"))
        waitForText("BEFORE YOU GO")
        waitForText("PACK")
        val order = listOf("Water the plants", "BEFORE YOU GO", "Book the hotel", "PACK", "Passport", "Charger")
        val tops = order.map { top(it) }
        assertEquals(order.joinToString(), order.zip(tops).sortedBy { it.second }.joinToString { it.first })
        assertTrue(tops.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun withoutADateTheLineShowsOnlyTheProgress() {
        val id = makeProject("Lisbon trip")
        step("Passport", id, done = true)
        step("Charger", id)
        step("Tickets", id)
        showChecklist()
        waitForText("Charger")
        statusLine().assert(hasText("1 of 3 done"))
        assertTrue(!exists("today") && !exists("tomorrow"))
        // A Simple list and a To-do show no such line.
        makeProject("Ideas", ProjectType.SIMPLE_LIST)
        makeProject("Chores", ProjectType.TO_DO)
        switchTo("Lisbon trip ▾", "Ideas")
        assertTrue(!statusLineExists())
        switchTo("Ideas ▾", "Chores")
        assertTrue(!statusLineExists())
    }

    @Test
    fun setDateFromTheMenuSetsAndClearsTheDate() {
        val id = makeProject("Lisbon trip")
        showChecklist()
        statusLine().assert(hasText("0 of 0 done"))
        openMenu("Set date")
        compose.waitUntil(timeoutMillis = 5_000) { exists("DATE") }
        listOf("Today", "Tomorrow", "Next Monday", "Pick a date…", "No date").forEach { popUpAction(it).assertExists() }
        popUpAction("Tomorrow").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { project("Lisbon trip").date == LocalDate.of(2026, 12, 13) }
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        waitForText("Sun, Dec 13 · tomorrow · 0 of 0 done")
        openMenu("Set date")
        compose.waitUntil(timeoutMillis = 5_000) { exists("DATE") }
        popUpAction("No date").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { projects().first { it.id == id }.date == null }
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        waitForText("0 of 0 done")
        statusLine().assert(hasText("0 of 0 done"))
        assertEquals(null, project("Lisbon trip").date)
    }

    @Test
    fun resetAsksFirstAndUnticksEveryStepOfThisChecklistOnly() {
        val id = makeProject("Lisbon trip")
        step("Passport", id, done = true)
        step("Charger", id, done = true)
        step("Tickets", id)
        val other = makeProject("Other trip")
        step("Sunscreen", other, done = true)
        showChecklist()
        waitForText("Passport")
        statusLine().assert(hasText("2 of 3 done"))
        openMenu("Reset")
        compose.waitUntil(timeoutMillis = 5_000) { exists("Reset this checklist?") }
        assertTrue(exists("""Every step of "Lisbon trip" is unticked. Nothing is deleted."""))
        // Cancel changes nothing.
        val before = tasks()
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(before, tasks())
        statusLine().assert(hasText("2 of 3 done"))
        // Reset unticks this checklist's steps and deletes none.
        openMenu("Reset")
        compose.waitUntil(timeoutMillis = 5_000) { exists("Reset this checklist?") }
        popUpAction("Reset").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { tasks().filter { it.projectId == id }.none { it.isDone } }
        waitForText("0 of 3 done")
        assertEquals(3, tasks().count { it.projectId == id })
        assertEquals(4, tasks().size)
        assertTrue(task("Sunscreen").isDone)
    }

    @Test
    fun addPutsTheStepInTheGroupUsedLast() {
        val id = makeProject("Lisbon trip")
        groups(id, "Before you go", "Pack")
        runBlocking { repository.useGroup(id, "Pack") }
        showChecklist()
        waitForText("Add to Pack")
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("Passport")
        action("Add").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { tasks().any { it.text == "Passport" } }
        assertEquals("Pack", task("Passport").group)
        waitForText("PACK")
        assertTrue(top("PACK") < top("Passport"))
        // Groups > a group makes it the group used last.
        openMenu("Groups")
        compose.waitUntil(timeoutMillis = 5_000) { exists("ADD STEPS TO") }
        popUpAction("Pack").assertExists()
        popUpAction("New group…").assertExists()
        popUpAction("Before you go").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { project("Lisbon trip").lastGroup == "Before you go" }
        waitForText("Add to Before you go")
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("Book the hotel")
        action("Add").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { tasks().any { it.text == "Book the hotel" } }
        assertEquals("Before you go", task("Book the hotel").group)
        assertEquals("Pack", task("Passport").group)
    }

    @Test
    fun newGroupNamesAGroupAndAddGoesIntoIt() {
        val id = makeProject("Lisbon trip")
        showChecklist()
        waitForText("Add to Lisbon trip")
        // No groups: Groups opens the New group page directly.
        openMenu("Groups")
        waitForText("New group")
        assertTrue(!popUpOpen())
        action("Back").assertExists()
        compose.onNode(hasText("NAME")).assertExists()
        action("Create").assertIsNotEnabled()
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("   ")
        action("Create").assertIsNotEnabled()
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("Pack")
        action("Create").assertIsEnabled()
        action("Create").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { projects().first { it.id == id }.groups == listOf("Pack") }
        assertEquals("Pack", project("Lisbon trip").lastGroup)
        waitForText("Add to Pack")
        waitForGone("Add to Lisbon trip")
        // Groups lists the group and New group….
        openMenu("Groups")
        compose.waitUntil(timeoutMillis = 5_000) { exists("ADD STEPS TO") }
        popUpAction("Pack").assertExists()
        popUpAction("New group…").performClick()
        waitForText("New group")
        // Back adds nothing.
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("Ignored")
        action("Back").performClick()
        waitForText("Add to Pack")
        assertEquals(listOf("Pack"), project("Lisbon trip").groups)
        assertEquals("Pack", project("Lisbon trip").lastGroup)
    }

    @Test
    fun theMenuOfAChecklistHoldsItsOwnItemsAndASimpleListKeepsItsThree() {
        makeProject("Lisbon trip")
        makeProject("Ideas", ProjectType.SIMPLE_LIST)
        showChecklist()
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        val own = listOf("Rename", "Change type", "Set date", "Groups", "Reset", "Delete")
        val tops = own.map { popUpAction(it).getUnclippedBoundsInRoot().top }
        assertTrue(own.joinToString(), tops.zipWithNext().all { (a, b) -> a < b })
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        switchTo("Lisbon trip ▾", "Ideas")
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        listOf("Rename", "Change type", "Delete").forEach { popUpAction(it).assertExists() }
        listOf("Set date", "Groups", "Reset").forEach {
            assertTrue(it, compose.onAllNodes(inPopUp(it)).fetchSemanticsNodes().isEmpty())
        }
    }

    @Test
    fun changingTheTypeAwayAndBackShowsTheGroupsAndTheDateAgain() {
        val id = makeProject("Lisbon trip")
        runBlocking { repository.setProjectDate(id, LocalDate.of(2026, 12, 19)) }
        groups(id, "Pack")
        step("Passport", id, "Pack")
        showChecklist()
        waitForText("PACK")
        statusLine().assert(hasText("Sat, Dec 19 · in 7 days · 0 of 1 done"))
        openMenu("Change type")
        compose.waitUntil(timeoutMillis = 5_000) { exists("TYPE") }
        popUpAction("Simple list").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { project("Lisbon trip").type == ProjectType.SIMPLE_LIST }
        waitForGone("PACK")
        assertTrue(!statusLineExists())
        waitForText("Passport")
        openMenu("Change type")
        compose.waitUntil(timeoutMillis = 5_000) { exists("TYPE") }
        popUpAction("Checklist").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { project("Lisbon trip").type == ProjectType.CHECKLIST }
        waitForText("PACK")
        statusLine().assert(hasText("Sat, Dec 19 · in 7 days · 0 of 1 done"))
        assertEquals(listOf("Pack"), project("Lisbon trip").groups)
        assertEquals(LocalDate.of(2026, 12, 19), project("Lisbon trip").date)
        assertEquals("Pack", task("Passport").group)
    }
}
