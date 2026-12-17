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
import androidx.compose.ui.unit.Dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.tasks.PROJECT_NAME_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_DATE_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASKS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_ROW_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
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
        val id = repository.add(text, null, projectId, group = group)!!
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

    /** Presses Back through the activity, as the system Back button does. */
    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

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
        // Made before the route shows, so the switcher, which lists the projects it opens with, has them.
        makeProject("Ideas", ProjectType.SIMPLE_LIST)
        makeProject("Chores", ProjectType.TO_DO)
        showChecklist()
        waitForText("Charger")
        statusLine().assert(hasText("1 of 3 done"))
        assertTrue(!exists("today") && !exists("tomorrow"))
        // A Simple list and a To-do show no such line.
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

    @Test
    fun groupsPopUpPagesWithMoreBeyondFiveGroups() {
        val id = makeProject("Lisbon trip")
        groups(id, "A", "B", "C", "D", "E", "F")
        showChecklist()
        waitForText("Add to F")
        openMenu("Groups")
        compose.waitUntil(timeoutMillis = 5_000) { exists("ADD STEPS TO") }
        // The pop-up opens on the page holding the group used last.
        listOf("E", "F", "More", "New group…").forEach { popUpAction(it).assertExists() }
        assertTrue(compose.onAllNodes(inPopUp("A")).fetchSemanticsNodes().isEmpty())
        popUpAction("More").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("ADD STEPS TO") }
        listOf("A", "B", "C", "D", "More", "New group…").forEach { popUpAction(it).assertExists() }
        assertTrue(compose.onAllNodes(inPopUp("E")).fetchSemanticsNodes().isEmpty())
        popUpAction("B").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { project("Lisbon trip").lastGroup == "B" }
        waitForText("Add to B")
    }

    @Test
    fun pickADateOpensTheMonthPageWhichSetsClearsOrLeavesTheDate() {
        val id = makeProject("Lisbon trip")
        showChecklist()
        openMenu("Set date")
        compose.waitUntil(timeoutMillis = 5_000) { exists("DATE") }
        popUpAction("Pick a date…").performClick()
        waitForText("December 2026")
        compose.onNodeWithTag(TASK_DATE_PAGE_TAG).assertExists()
        compose.onNodeWithText("19").performClick()
        action("Set Sat, Dec 19").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { project("Lisbon trip").date == LocalDate.of(2026, 12, 19) }
        waitForGone("December 2026")
        waitForText("Sat, Dec 19 · in 7 days · 0 of 0 done")
        statusLine().assert(hasText("Sat, Dec 19 · in 7 days · 0 of 0 done"))
        // Back changes nothing.
        openMenu("Set date")
        compose.waitUntil(timeoutMillis = 5_000) { exists("DATE") }
        popUpAction("Pick a date…").performClick()
        waitForText("December 2026")
        action("Back").performClick()
        waitForGone("December 2026")
        assertEquals(LocalDate.of(2026, 12, 19), projects().first { it.id == id }.date)
        // Clear removes the date.
        openMenu("Set date")
        compose.waitUntil(timeoutMillis = 5_000) { exists("DATE") }
        popUpAction("Pick a date…").performClick()
        waitForText("December 2026")
        action("Clear").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { projects().first { it.id == id }.date == null }
        waitForGone("December 2026")
        waitForText("0 of 0 done")
        statusLine().assert(hasText("0 of 0 done"))
    }

    @Test
    fun systemBackClosesTheNewGroupAndDatePagesWithoutAChange() {
        val id = makeProject("Lisbon trip")
        showChecklist()
        waitForText("Add to Lisbon trip")
        // New group page: Back by the system button closes it and adds nothing.
        openMenu("Groups")
        waitForText("New group")
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("Pack")
        pressBack()
        waitForText("Add to Lisbon trip")
        assertTrue(projects().first { it.id == id }.groups.isEmpty())
        // Date page: system Back closes the month page and leaves the date unset.
        openMenu("Set date")
        compose.waitUntil(timeoutMillis = 5_000) { exists("DATE") }
        popUpAction("Pick a date…").performClick()
        waitForText("December 2026")
        pressBack()
        waitForGone("December 2026")
        assertEquals(null, projects().first { it.id == id }.date)
        waitForText("Add to Lisbon trip")
    }

    @Config(qualifiers = "w400dp-h500dp")
    @Test
    fun aGroupHeaderAlwaysShowsOnThePageOfItsFirstStep() {
        val id = makeProject("Lisbon trip")
        // Five steps fill the first page so that what is left under them is at least the PACK header's height but
        // less than that header plus the Passport row: a layout that paged the header apart from its first step
        // would put PACK alone at the bottom of that page.
        (1..5).forEach { step("Step $it", id) }
        groups(id, "Pack")
        step("Passport", id, "Pack")
        step("Charger", id, "Pack")
        showChecklist()
        waitForText("Step 1")
        val (first, count) = compose.pageDotsPosition()
        assertEquals(0, first)
        assertTrue("the list should page on a short screen, not $count page", count > 1)
        var lastBottom: Dp? = null
        var pagesWithBoth = 0
        for (page in 0 until count) {
            val header = exists("PACK")
            val passport = exists("Passport")
            assertEquals("page ${page + 1} of $count: PACK shows exactly when Passport does", passport, header)
            if (header && passport) {
                pagesWithBoth++
                val before = checkNotNull(lastBottom) { "PACK should not be on the first page" }
                // The PACK node is the header's whole slot: the 16 dp gap above, the text and the 4 dp gap below.
                val headerHeight = compose.onNodeWithText("PACK").getUnclippedBoundsInRoot().let { it.bottom - it.top }
                val headerBounds = compose.onNodeWithText("PACK").getUnclippedBoundsInRoot()
                val passportBounds = row("Passport").getUnclippedBoundsInRoot()
                // The header stacks above its first step, never over it.
                assertTrue(
                    "PACK ($headerBounds) should end where the Passport row ($passportBounds) starts",
                    headerBounds.bottom <= passportBounds.top,
                )
                val passportRow = passportBounds.bottom - passportBounds.top
                // The paged list ends at the screen's bottom less its bottom padding (EInkSizes.Margin).
                val listBottom = compose.onNodeWithTag(TASKS_SCREEN_TAG).getUnclippedBoundsInRoot().bottom - EInkSizes.Margin
                val room = listBottom - before
                assertTrue(
                    "room left on the page before PACK ($room) should be at least the header ($headerHeight) " +
                        "and less than header plus Passport row (${headerHeight + passportRow})",
                    room >= headerHeight && room < headerHeight + passportRow,
                )
            }
            if (!header) {
                lastBottom = compose.onAllNodes(hasTestTag(TASK_ROW_TAG)).fetchSemanticsNodes().indices
                    .maxOf { compose.onAllNodes(hasTestTag(TASK_ROW_TAG))[it].getUnclippedBoundsInRoot().bottom }
            }
            if (page + 1 < count) compose.tapPageDots(compose::waitForIdle)
        }
        assertTrue("at least one page should show the header with its first step", pagesWithBoth >= 1)
    }
}
