package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.tasks.PROJECT_NAME_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_FIELD_TAG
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Epics on the Tasks route (MVP-131): the four tabs of a Development list, the Epics tab, the New epic, epic and Edit epic
 * pages, the epic's menu and Backlog, the task menu's Epic…, the task page's line, the Backlog's groups, Stats by epic,
 * that nothing is written by looking, and turning the phone.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class EpicsRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-10T10:00:00Z"))
    private val zone: ZoneId = ZoneOffset.UTC
    private val today: LocalDate = LocalDate.of(2026, 12, 10)
    private val job = Job()
    private lateinit var store: GatedStore
    private lateinit var repository: TasksRepository
    private var work = 0L
    private var hub = 0L

    @Before
    fun setUp() {
        store = GatedStore(TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb")))
        repository = TasksRepository(store, clock, { zone }, { Locale.US })
        work = runBlocking { repository.createProject("Work", ProjectType.DEVELOPMENT)!! }
    }

    @After
    fun tearDown() {
        store.gate?.complete(Unit)
        runBlocking { job.cancelAndJoin() }
    }

    private fun show(restoration: StateRestorationTester? = null) {
        val content: @Composable () -> Unit = {
            EInkTheme {
                PopUpHost {
                    TasksRoute(repository, onClose = {}, locale = Locale.US, zone = zone)
                }
            }
        }
        if (restoration != null) restoration.setContent(content) else compose.setContent(content)
        waitForText("Inbox ▾")
        compose.onNodeWithText("Inbox ▾").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Work").performClick()
        waitForText("Work ▾")
    }

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) { exists(text) }

    private fun waitForGone(text: String) = compose.waitUntil(timeoutMillis = 5_000) { !exists(text) }

    private fun exists(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun popUpAction(label: String) = compose.onNode(inPopUp(label) and hasClickAction())

    private fun popUpOpen() = compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun popUpExists(label: String) = compose.onAllNodes(inPopUp(label)).fetchSemanticsNodes().isNotEmpty()

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun tab(label: String) =
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun tasks() = runBlocking { repository.tasks.first() }

    private fun stored(text: String) = tasks().first { it.text == text }

    private fun waitForStored(text: String, check: (Task) -> Boolean) =
        compose.waitUntil(timeoutMillis = 5_000) { tasks().any { it.text == text && check(it) } }

    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    private fun longPressText(text: String) {
        compose.onNodeWithText(text).performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun pressSystemBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun type(text: String) = compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput(text)

    private fun taskPageExists() = compose.onAllNodesWithTag(TASK_PAGE_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun onTaskPage(text: String) = compose.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG)))
        .fetchSemanticsNodes().isNotEmpty()

    private fun fieldText(tag: String) =
        compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun add(text: String, state: DevelopmentState, epic: Long? = null, due: LocalDate? = null): Long = runBlocking {
        repository.add(text = text, dueDate = due, projectId = work, state = state, epicId = epic)!!
    }

    /** A done task of [work] with [points] and [minutes], in [epic] or none. */
    private fun done(text: String, points: Int, minutes: Int, epic: Long? = null) {
        val id = add(text, DevelopmentState.TO_DO)
        runBlocking {
            repository.setEffort(id, points)
            repository.setMinutes(id, minutes)
            repository.setState(id, DevelopmentState.DONE)
            if (epic != null) repository.setEpic(taskId = id, epicId = epic)
        }
    }

    /**
     * "Hub launch" with goal "Ship the hub": 34 planned points, 21 done, 580 minutes spent. Seven finished tasks learn
     * the rate: (1620 + 380) min over (29 + 21) pts is 40 min a point. Two tasks of the epic are in the Backlog.
     */
    private fun seedHub() {
        hub = runBlocking { repository.createEpic(work, name = "Hub launch", goal = "Ship the hub")!! }
        listOf(8 to 330, 8 to 330, 5 to 330, 5 to 330, 3 to 300).forEachIndexed { i, (pts, min) -> done("Old $i", points = pts, minutes = min) }
        done("Ship PIN", points = 13, minutes = 200, hub)
        done("Fix dots", points = 8, minutes = 180, hub)
        val draft = add("Draft copy", DevelopmentState.IN_PROGRESS, hub)
        runBlocking {
            repository.setEffort(draft, 3)
            repository.setMinutes(draft, 200)
        }
        val review = add("Review flow", DevelopmentState.IN_REVIEW, hub)
        val plan = add("Plan rollout", DevelopmentState.TO_DO, hub)
        val laterA = add("Later A", DevelopmentState.BACKLOG, hub)
        val laterB = add("Later B", DevelopmentState.BACKLOG, hub)
        runBlocking {
            repository.setEffort(review, 2)
            repository.setEffort(plan, 3)
            repository.setEffort(laterA, 3)
            repository.setEffort(laterB, 2)
        }
    }

    private fun openEpicsTab() {
        tab("Epics").performClick()
        waitForText("+ New epic")
    }

    private fun openHubPage() {
        openEpicsTab()
        waitForText("Hub launch")
        compose.onNodeWithText("Hub launch").performClick()
        waitForText("Goal: Ship the hub")
    }

    @Test
    fun aDevelopmentListHasFourTabsWithAllSelectedFirstAndThePlainTabsDoNotStoreTheLastTab() {
        show()
        listOf("All", "Epics", "Today", "This week").forEach { tab(it).assertExists() }
        val tops = listOf("All", "Epics", "Today", "This week").map { tab(it).fetchSemanticsNode().boundsInRoot.left }
        assertEquals(tops.sorted(), tops)
        compose.onNode(hasText("All") and isSelected()).assertExists()
        val last = runBlocking { repository.lastTab.first() }
        val writes = store.writes
        tab("Epics").performClick()
        waitForText("+ New epic")
        compose.onNode(hasText("Epics") and isSelected()).assertExists()
        tab("Today").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(hasText("Today") and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        tab("This week").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(hasText("This week") and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(last, runBlocking { repository.lastTab.first() })
        assertEquals(writes, store.writes)
    }

    @Test
    fun todayAndThisWeekListOpenTasksDueByThenAndAddGivesThemThatDate() {
        add("Overdue", DevelopmentState.TO_DO, due = today.minusDays(3))
        add("Due today", DevelopmentState.IN_PROGRESS, due = today)
        add("Saturday", DevelopmentState.TO_DO, due = LocalDate.of(2026, 12, 12))
        add("Next week", DevelopmentState.TO_DO, due = LocalDate.of(2026, 12, 13))
        add("Undated", DevelopmentState.TO_DO)
        add("Backlogged", DevelopmentState.BACKLOG, due = today)
        done("Finished", points = 1, minutes = 10)
        runBlocking { repository.setDueDate(stored("Finished").id, today) }
        show()
        tab("Today").performClick()
        waitForText("Due today")
        assertTrue(exists("Overdue"))
        listOf("Saturday", "Next week", "Undated", "Finished").forEach { assertFalse(it, exists(it)) }
        assertTrue(exists("Backlog · 1"))
        type("Fresh")
        compose.onNodeWithTag(TASK_FIELD_TAG).performImeAction()
        waitForStored("Fresh") { it.dueDate == today }
        waitForText("Fresh")
        tab("This week").performClick()
        waitForText("Saturday")
        assertTrue(exists("Overdue") && exists("Due today") && exists("Fresh"))
        listOf("Next week", "Undated", "Finished").forEach { assertFalse(it, exists(it)) }
        assertTrue(exists("Backlog · 1"))
        type("Later")
        compose.onNodeWithTag(TASK_FIELD_TAG).performImeAction()
        waitForStored("Later") { it.dueDate == LocalDate.of(2026, 12, 12) }
        tab("All").performClick()
        waitForText("Undated")
        assertTrue(exists("Next week"))
    }

    @Test
    fun theEpicsTabListsEachEpicWithItsLineAndNewEpicLastAndHasNoAddField() {
        seedHub()
        runBlocking {
            val docs = repository.createEpic(work, "Docs")!!
            repository.createEpic(work, "Empty")
            done("Write docs", points = 13, minutes = 495, docs)
        }
        show()
        openEpicsTab()
        waitForText("21 of 34 pts · 9 h 40 m spent · ≈ 9 h left")
        assertTrue(exists("13 of 13 pts · done · 8 h 15 m spent"))
        assertTrue(exists("No points planned · 0 m spent"))
        assertTrue(top("Hub launch") < top("Docs") && top("Docs") < top("Empty") && top("Empty") < top("+ New epic"))
        assertEquals(0, compose.onAllNodesWithTag(TASK_FIELD_TAG).fetchSemanticsNodes().size)
        assertFalse(exists("No epics yet."))
    }

    @Test
    fun withoutEpicsTheTabShowsTheNoteAndNewEpicCreatesOneThatIsListedAndBackWritesNothing() {
        show()
        openEpicsTab()
        assertTrue(exists("No epics yet."))
        action("+ New epic").performClick()
        waitForText("New epic")
        action("Back").assertExists()
        action("Create").assertIsNotEnabled()
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("Hub launch")
        compose.onNodeWithTag("epicGoalField").performTextInput("Ship the hub")
        action("Back").performClick()
        waitForText("+ New epic")
        assertTrue(runBlocking { repository.projects.first() }.first { it.id == work }.epics.isEmpty())
        action("+ New epic").performClick()
        waitForText("New epic")
        pressSystemBack()
        waitForText("No epics yet.")
        action("+ New epic").performClick()
        waitForText("New epic")
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("Hub launch")
        compose.onNodeWithTag("epicGoalField").performTextInput("Ship the hub")
        action("Create").assertIsEnabled().performClick()
        waitForText("No points planned · 0 m spent")
        assertTrue(exists("Hub launch"))
        val epic = runBlocking { repository.projects.first() }.first { it.id == work }.epics.single()
        assertEquals("Hub launch", epic.name)
        assertEquals("Ship the hub", epic.goal)
    }

    @Test
    fun anEpicPageShowsTheNumbersTheTasksBySectionAndItsOwnBacklogCount() {
        seedHub()
        show()
        openHubPage()
        assertTrue(exists("Work"))
        action("Back").assertExists()
        compose.onNodeWithContentDescription("Epic menu").assertExists()
        listOf("Planned" to "34 pts", "Done" to "21 pts", "Spent" to "9 h 40 m", "Left" to "≈ 9 h", "Total" to "≈ 18 h 40 m")
            .forEach { (label, value) -> assertTrue("$label $value", exists(label) && exists(value)) }
        val order = listOf("IN PROGRESS", "Draft copy", "IN REVIEW", "Review flow", "TO DO", "Plan rollout", "DONE", "Ship PIN", "Backlog · 2")
        order.forEach { waitForText(it) }
        assertEquals(order.map(::top).sorted(), order.map(::top))
        assertFalse(exists("Old 0"))
        action("Back").performClick()
        waitForText("+ New epic")
        compose.onNodeWithText("Hub launch").performClick()
        waitForText("Goal: Ship the hub")
        pressSystemBack()
        waitForText("+ New epic")
    }

    @Test
    fun anEpicWithNoPointsShowsDashesForLeftAndTotal() {
        runBlocking { repository.createEpic(work, "Empty") }
        show()
        openEpicsTab()
        compose.onNodeWithText("Empty").performClick()
        waitForText("Planned")
        assertEquals(2, compose.onAllNodesWithText("–").fetchSemanticsNodes().size)
        assertTrue(exists("Backlog · 0"))
    }

    @Test
    fun theEpicsBacklogShowsOnlyItsTasksAddsInItAndBackReturnsToTheEpicPage() {
        seedHub()
        add("Other later", DevelopmentState.BACKLOG)
        show()
        openHubPage()
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        waitForText("Add to Backlog")
        assertTrue(exists("Later A") && exists("Later B"))
        assertFalse(exists("Other later"))
        type("Fresh idea")
        compose.onNodeWithTag(TASK_FIELD_TAG).performImeAction()
        waitForStored("Fresh idea") { it.state == DevelopmentState.BACKLOG && it.epicId == hub }
        waitForText("Fresh idea")
        action("Back").performClick()
        waitForText("Goal: Ship the hub")
        waitForText("Backlog · 3")
    }

    @Test
    fun theEpicMenuEditsTheEpicAndDeleteAsksThenKeepsTheTasksWithNoEpic() {
        seedHub()
        show()
        openHubPage()
        compose.onNodeWithContentDescription("Epic menu").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Edit").performClick()
        waitForText("Edit epic")
        assertEquals("Hub launch", fieldText(PROJECT_NAME_FIELD_TAG))
        assertEquals("Ship the hub", fieldText("epicGoalField"))
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextReplacement("Hub 2")
        action("Save").performClick()
        waitForText("Goal: Ship the hub")
        waitForText("Hub 2")
        assertEquals("Hub 2", runBlocking { repository.projects.first() }.first { it.id == work }.epics.single().name)
        compose.onNodeWithContentDescription("Epic menu").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Delete").performClick()
        waitForText("Delete this epic?")
        assertTrue(compose.onAllNodes(hasText("stay, with no epic", substring = true)).fetchSemanticsNodes().isNotEmpty())
        action("Cancel").performClick()
        waitForGone("Delete this epic?")
        compose.onNodeWithContentDescription("Epic menu").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Delete").performClick()
        waitForText("Delete this epic?")
        action("Delete").performClick()
        waitForText("No epics yet.")
        assertNull(stored("Draft copy").epicId)
        assertTrue(runBlocking { repository.projects.first() }.first { it.id == work }.epics.isEmpty())
    }

    @Test
    fun theTaskMenuHasEpicAfterEffortAndPicksNoEpicAnEpicOrANewEpic() {
        runBlocking { repository.createEpic(work, "Hub launch") }
        add("Plan", DevelopmentState.TO_DO)
        show()
        waitForText("Plan")
        longPressText("Plan")
        val effort = popUpAction("Effort…").fetchSemanticsNode().boundsInRoot.top
        val epic = popUpAction("Epic…").fetchSemanticsNode().boundsInRoot.top
        assertTrue(effort < epic)
        popUpAction("Epic…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpExists("EPIC") }
        assertTrue(popUpExists("No epic") && popUpExists("Hub launch") && popUpExists("New epic…"))
        popUpAction("Hub launch").performClick()
        waitForStored("Plan") { it.epicId != null }
        longPressText("Plan")
        assertTrue(popUpExists("Hub launch"))
        popUpAction("Epic…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpExists("EPIC") }
        popUpAction("No epic").performClick()
        waitForStored("Plan") { it.epicId == null }
        longPressText("Plan")
        popUpAction("Epic…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpExists("EPIC") }
        popUpAction("New epic…").performClick()
        waitForText("New epic")
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("Fresh")
        action("Create").performClick()
        waitForStored("Plan") { it.epicId != null }
        val fresh = runBlocking { repository.projects.first() }.first { it.id == work }.epics.single { it.name == "Fresh" }
        assertEquals(fresh.id, stored("Plan").epicId)
    }

    @Test
    fun theEpicPopUpCutsLongNamesAndTurnsPagesWithMoreAndPickingStoresTheEpic() {
        runBlocking {
            repository.createEpic(work, "Platform rebuild plan")
            (1..5).forEach { repository.createEpic(work, "Epic $it") }
        }
        add("Plan", DevelopmentState.TO_DO)
        show()
        waitForText("Plan")
        longPressText("Plan")
        popUpAction("Epic…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpExists("EPIC") }
        assertTrue(popUpExists("Platform rebuil…"))
        assertFalse(popUpExists("Platform rebuild plan"))
        assertTrue(popUpExists("More"))
        assertFalse(popUpExists("Epic 5"))
        var turns = 0
        while (!popUpExists("Epic 5") && turns++ < 4) {
            popUpAction("More").performClick()
            compose.waitForIdle()
        }
        popUpAction("Epic 5").performClick()
        val epic5 = runBlocking { repository.projects.first() }.first { it.id == work }.epics.first { it.name == "Epic 5" }
        waitForStored("Plan") { it.epicId == epic5.id }
    }

    @Test
    fun anEpicDeletedWhileThePopUpIsOpenLeavesTheTaskWithNoEpicAndNoCrash() {
        val gone = runBlocking { repository.createEpic(work, "Gone")!! }
        add("Plan", DevelopmentState.TO_DO)
        show()
        waitForText("Plan")
        longPressText("Plan")
        popUpAction("Epic…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpExists("Gone") }
        runBlocking { repository.deleteEpic(projectId = work, id = gone) }
        popUpAction("Gone").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        compose.waitUntil(timeoutMillis = 5_000) { store.settled }
        assertNull(stored("Plan").epicId)
        assertTrue(exists("Plan"))
    }

    @Test
    fun theTaskMenuShowsTheEpicsNameInTheEpicRow() {
        seedHub()
        show()
        openHubPage()
        longPressText("Plan rollout")
        val row = popUpAction("Epic…").fetchSemanticsNode().boundsInRoot
        val name = compose.onNode(inPopUp("Hub launch")).fetchSemanticsNode().boundsInRoot
        assertTrue(name.top < row.bottom && name.bottom > row.top)
    }

    @Test
    fun theTaskPageShowsWorkThenTheEpicAndBackFromAnEpicPageTaskReturnsThere() {
        seedHub()
        add("Loose", DevelopmentState.TO_DO)
        show()
        waitForText("Loose")
        compose.onNodeWithText("Loose").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { taskPageExists() }
        assertTrue(onTaskPage("Work"))
        assertFalse(onTaskPage("Hub launch"))
        action("Back").performClick()
        waitForText("Work ▾")
        openHubPage()
        compose.onNodeWithText("Plan rollout").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { taskPageExists() }
        assertTrue(onTaskPage("Work") && onTaskPage("Hub launch"))
        action("Back").performClick()
        waitForText("Goal: Ship the hub")
        assertFalse(taskPageExists())
    }

    @Test
    fun editFromATaskMenuOnTheEpicPageSavesAndReturnsToTheEpicPage() {
        seedHub()
        show()
        openHubPage()
        longPressText("Plan rollout")
        popUpAction("Edit").performClick()
        waitForText("Save")
        assertEquals("Plan rollout", fieldText(TASK_FIELD_TAG))
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextReplacement("Plan the rollout")
        action("Save").performClick()
        waitForText("Goal: Ship the hub")
        waitForText("Plan the rollout")
        assertEquals(hub, stored("Plan the rollout").epicId)
    }

    @Test
    fun theBacklogGroupsByEpicWithPointsThenNoEpic() {
        hub = runBlocking { repository.createEpic(work, "Hub launch")!! }
        val laterA = add("Later A", DevelopmentState.BACKLOG, hub)
        val laterB = add("Later B", DevelopmentState.BACKLOG, hub)
        runBlocking {
            repository.setEffort(laterA, 3)
            repository.setEffort(laterB, 2)
        }
        val second = runBlocking { repository.createEpic(work, "Docs")!! }
        add("Doc idea", DevelopmentState.BACKLOG, second)
        add("Loose idea", DevelopmentState.BACKLOG)
        add("Not in an epic", DevelopmentState.BACKLOG, epic = 9_999L)
        show()
        waitForText("Backlog · 5")
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        waitForText("Add to Backlog")
        waitForText("HUB LAUNCH")
        assertTrue(exists("5 pts"))
        assertTrue(top("HUB LAUNCH") < top("DOCS") && top("DOCS") < top("NO EPIC"))
        assertTrue(top("Not in an epic") > top("NO EPIC") && top("Loose idea") > top("NO EPIC"))
        assertTrue(top("Later A") < top("DOCS") && top("Doc idea") < top("NO EPIC"))
    }

    @Test
    fun statsByEpicHasAGroupPerEpicInOrderThenNoEpic() {
        seedHub()
        val docs = runBlocking { repository.createEpic(work, "Docs")!! }
        done("Write docs", points = 3, minutes = 120, docs)
        show()
        compose.onNodeWithContentDescription("Project menu").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Stats").performClick()
        waitForText("Planned")
        action("By epic").performClick()
        waitForText("NO EPIC")
        assertTrue(top("HUB LAUNCH") < top("DOCS") && top("DOCS") < top("NO EPIC"))
    }

    @Test
    fun theUndoBarWorksOnTheEpicPageAfterABoxTap() {
        seedHub()
        show()
        openHubPage()
        compose.onNode(hasTestTag(STATE_BOX_TAG) and SemanticsMatcher("is Plan rollout") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("Plan rollout, ") } == true
        }).performClick()
        waitForStored("Plan rollout") { it.state == DevelopmentState.IN_PROGRESS }
        waitForText("Plan rollout → In progress")
        action("Undo").performClick()
        waitForStored("Plan rollout") { it.state == DevelopmentState.TO_DO }
        waitForGone("Plan rollout → In progress")
    }

    @Test
    fun openingAndClosingTheEpicsTabTheEpicPageAndItsPagesWritesNothing() {
        seedHub()
        show()
        val before = tasks()
        val projects = runBlocking { repository.projects.first() }
        val writes = store.writes
        openHubPage()
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        waitForText("Add to Backlog")
        action("Back").performClick()
        waitForText("Goal: Ship the hub")
        compose.onNodeWithContentDescription("Epic menu").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Edit").performClick()
        waitForText("Edit epic")
        pressSystemBack()
        waitForText("Goal: Ship the hub")
        compose.onNodeWithContentDescription("Epic menu").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        action("Back").performClick()
        waitForText("+ New epic")
        action("+ New epic").performClick()
        waitForText("New epic")
        action("Back").performClick()
        waitForText("+ New epic")
        tab("All").performClick()
        waitForText("Plan rollout")
        assertEquals(before, tasks())
        assertEquals(projects, runBlocking { repository.projects.first() })
        assertEquals(writes, store.writes)
    }

    @Test
    fun anOpenEpicPageAndAHalfTypedNewEpicPageSurviveRotation() {
        seedHub()
        val restoration = StateRestorationTester(compose)
        show(restoration)
        openHubPage()
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        waitForText("Goal: Ship the hub")
        assertTrue(exists("Plan rollout"))
        action("Back").performClick()
        waitForText("+ New epic")
        action("+ New epic").performClick()
        waitForText("New epic")
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("Half typed")
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        waitForText("New epic")
        assertEquals("Half typed", fieldText(PROJECT_NAME_FIELD_TAG))
    }

    @Test
    fun aSecondTapOnCreateMakesOneEpicAndLeavesTheEpicWithTheTasksIdAlone() {
        repeat(3) { runBlocking { repository.createEpic(work, name = "Epic ${it + 1}", goal = "Goal ${it + 1}") } }
        val task = add("Plan rollout", DevelopmentState.TO_DO)
        assertTrue("an epic has the task's id", task in 1L..3L)
        show()
        longPressText("Plan rollout")
        popUpAction("Epic…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpExists("New epic…") }
        popUpAction("New epic…").performClick()
        waitForText("Create")
        compose.onNodeWithTag(PROJECT_NAME_FIELD_TAG).performTextInput("Hub launch")
        val create = action("Create").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        // Both taps land before the page is drawn again.
        compose.runOnUiThread { repeat(2) { create() } }
        waitForStored("Plan rollout") { it.epicId == 4L }
        compose.waitForIdle()
        // A second write would still be on its way.
        compose.waitUntil(timeoutMillis = 5_000) { store.settled }
        val epics = runBlocking { repository.projects.first() }.single { it.id == work }.epics
        assertEquals(listOf("Epic 1", "Epic 2", "Epic 3", "Hub launch"), epics.map { it.name })
        assertEquals(listOf("Goal 1", "Goal 2", "Goal 3", null), epics.map { it.goal })
    }

    /** Edit a task of the open epic's page, with the keyboard closed so the tabs show. */
    private fun editFromHubPageWithTheTabsShown() {
        hub = runBlocking { repository.createEpic(work, name = "Hub launch", goal = "Ship the hub")!! }
        add("Plan rollout", DevelopmentState.TO_DO, hub)
        add("Later A", DevelopmentState.BACKLOG, hub)
        add("Loose idea", DevelopmentState.BACKLOG)
        show()
        openHubPage()
        longPressText("Plan rollout")
        popUpAction("Edit").performClick()
        waitForText("Save")
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextReplacement("")
        compose.onNodeWithTag(TASK_FIELD_TAG).performImeAction()
        waitForText("This week")
    }

    @Test
    fun anotherTabTakenDuringAnEditLeavesTheEpicSoItsBacklogShowsEveryTask() {
        editFromHubPageWithTheTabsShown()
        tab("Today").performClick()
        pressSystemBack()
        waitForText("Add")
        tab("Today").assert(isSelected())
        waitForText("Backlog · 2")
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        waitForText("Add to Backlog")
        assertTrue(exists("Later A") && exists("Loose idea"))
        type("New idea")
        action("Add").performClick()
        waitForStored("New idea") { it.epicId == null }
    }

    @Test
    fun theBacklogOpenedFromTheListDuringAnEditShowsEveryTask() {
        editFromHubPageWithTheTabsShown()
        waitForText("Backlog · 2")
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        waitForText("Later A")
        assertTrue(exists("Loose idea"))
    }

    @Test
    fun epicsTappedDuringAnEditEndsItAndShowsTheEpics() {
        editFromHubPageWithTheTabsShown()
        tab("Epics").performClick()
        waitForText("+ New epic")
        assertFalse(exists("Goal: Ship the hub"))
        assertTrue(tasks().any { it.text == "Plan rollout" })
    }
}
