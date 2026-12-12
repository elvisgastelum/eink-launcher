package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.tasks.TASK_DATE_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A Development task's page (MVP-128): opened by a tap on the task's text, with the five state boxes, the planned effort
 * chips, the due date and the priority; the planned effort boxed at the right of the row; and the task menu's Effort….
 * A tall screen holds a whole small list.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class DevelopmentTaskPageTest {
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

    /** Shows the route on Inbox and, when [into] is set, switches to that project and waits for its title. */
    private fun show(into: String? = "Work") {
        compose.setContent {
            EInkTheme {
                PopUpHost {
                    TasksRoute(repository, onClose = {}, locale = Locale.US, zone = zone)
                }
            }
        }
        waitForText("Inbox ▾")
        if (into != null) {
            compose.onNodeWithText("Inbox ▾").performClick()
            compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
            popUpAction(into).performClick()
            waitForText("$into ▾")
        }
    }

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) { exists(text) }

    private fun waitForGone(text: String) = compose.waitUntil(timeoutMillis = 5_000) { !exists(text) }

    private fun exists(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun popUpAction(label: String) = compose.onNode(inPopUp(label) and hasClickAction())

    private fun popUpOpen() = compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun tasks() = runBlocking { repository.tasks.first() }

    private fun stored(text: String) = tasks().first { it.text == text }

    private fun waitForStored(text: String, check: (com.elvisgastelum.einklauncher.domain.tasks.Task) -> Boolean) =
        compose.waitUntil(timeoutMillis = 5_000) { tasks().any { it.text == text && check(it) } }

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    private fun seed(
        text: String,
        state: DevelopmentState? = DevelopmentState.TO_DO,
        priority: TaskPriority? = null,
        due: LocalDate? = null,
        effort: Int? = null,
    ): Long = runBlocking {
        val id = repository.add(text = text, dueDate = due, projectId = work, state = state)!!
        if (priority != null) repository.setPriority(id, priority)
        if (effort != null) repository.setEffort(id, effort)
        id
    }

    private fun pageExists() = compose.onAllNodesWithTag(TASK_PAGE_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun waitForPage() = compose.waitUntil(timeoutMillis = 5_000) { pageExists() }

    private fun waitForNoPage() = compose.waitUntil(timeoutMillis = 5_000) { !pageExists() }

    /** A node with [text] inside the task page. */
    private fun onPage(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG)))

    private fun onPageExists(text: String) = compose.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG)))
        .fetchSemanticsNodes().isNotEmpty()

    private fun chip(points: Int) = compose.onNode(hasTestTag(EFFORT_CHIP_TAG) and hasText(points.toString()))

    /** The points of the chips shown selected. */
    private fun selectedChips(): List<String> = compose.onAllNodes(hasTestTag(EFFORT_CHIP_TAG) and isSelected())
        .fetchSemanticsNodes().map { node -> node.config.getOrNull(SemanticsProperties.Text)!!.joinToString("") { it.text } }

    private fun stateCell(state: DevelopmentState) = compose.onNode(hasText(state.shortLabel()) and hasClickAction())

    private fun stateCellSelected(state: DevelopmentState) =
        compose.onAllNodes(hasText(state.shortLabel()) and isSelected()).fetchSemanticsNodes().isNotEmpty()

    private fun longPressText(text: String) {
        compose.onNodeWithText(text).performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun openPage(rowText: String) {
        compose.onNodeWithText(rowText).performClick()
        waitForPage()
    }

    private fun badges() = compose.onAllNodesWithTag(EFFORT_BADGE_TAG).fetchSemanticsNodes()

    private fun barExists() = compose.onAllNodesWithTag(UNDO_BAR_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun badgeText(node: androidx.compose.ui.semantics.SemanticsNode) =
        node.config.getOrNull(SemanticsProperties.Text)!!.joinToString("") { it.text }

    @Test
    fun tappingATasksTextOpensItsPage() {
        seed("Plan", DevelopmentState.IN_PROGRESS, TaskPriority.HIGH, due = today, effort = 5)
        show()
        waitForText("! Plan")
        openPage("! Plan")
        onPage("Work").assertExists()
        onPage("Plan").assertExists()
        assertTrue(onPageExists("STATE"))
        DevelopmentState.entries.forEach { assertTrue(it.shortLabel(), onPageExists(it.shortLabel())) }
        assertTrue(onPageExists("PLANNED EFFORT"))
        listOf(1, 2, 3, 5, 8, 13).forEach { chip(it).assertExists() }
        assertEquals(listOf("5"), selectedChips())
        assertTrue(onPageExists("DUE · PRIORITY"))
        assertTrue(onPageExists("Today"))
        assertTrue(onPageExists("High"))
        assertTrue(stateCellSelected(DevelopmentState.IN_PROGRESS))
        assertTrue(!stateCellSelected(DevelopmentState.TO_DO))
        // Back returns to the list.
        action("Back").performClick()
        waitForNoPage()
        waitForText("! Plan")
        assertTrue(exists("Work ▾"))
        // The system Back does too.
        openPage("! Plan")
        pressBack()
        waitForNoPage()
        waitForText("! Plan")
        assertTrue(exists("Work ▾"))
    }

    @Test
    fun longPressingATasksTextStillOpensItsMenu() {
        seed("Plan")
        show()
        waitForText("Plan")
        longPressText("Plan")
        popUpAction("Move to…").assertExists()
        assertTrue(!pageExists())
    }

    @Test
    fun tappingAStateOnThePageStoresItAndDoneSetsTheDoneTimeWithAnUndo() {
        seed("Plan", DevelopmentState.IN_PROGRESS)
        show()
        waitForText("Plan")
        openPage("Plan")
        stateCell(DevelopmentState.IN_REVIEW).performClick()
        waitForStored("Plan") { it.state == DevelopmentState.IN_REVIEW }
        compose.waitUntil(timeoutMillis = 5_000) { stateCellSelected(DevelopmentState.IN_REVIEW) }
        stateCell(DevelopmentState.DONE).performClick()
        waitForStored("Plan") { it.state == DevelopmentState.DONE }
        assertEquals(clock.instant(), stored("Plan").doneAt)
        val bar = hasTestTag(UNDO_BAR_TAG) and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG))
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(bar).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Undo") and hasClickAction()).performClick()
        waitForStored("Plan") { it.state == DevelopmentState.IN_REVIEW }
        assertNull(stored("Plan").doneAt)
        compose.waitUntil(timeoutMillis = 5_000) { stateCellSelected(DevelopmentState.IN_REVIEW) }
    }

    @Test
    fun tappingAnEffortChipStoresItAndTappingItAgainClearsIt() {
        seed("Plan")
        show()
        waitForText("Plan")
        openPage("Plan")
        assertEquals(emptyList<String>(), selectedChips())
        chip(8).performClick()
        waitForStored("Plan") { it.effort == 8 }
        compose.waitUntil(timeoutMillis = 5_000) { selectedChips() == listOf("8") }
        chip(8).performClick()
        waitForStored("Plan") { it.effort == null }
        compose.waitUntil(timeoutMillis = 5_000) { selectedChips().isEmpty() }
        assertNull(stored("Plan").effort)
    }

    @Test
    fun theDueDateValueOpensTheDueDateChoiceAndPickADateComesBackToThePage() {
        seed("Plan")
        show()
        waitForText("Plan")
        openPage("Plan")
        action("No date").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        compose.onNode(inPopUp("DUE DATE")).assertExists()
        popUpAction("Tomorrow").performClick()
        waitForStored("Plan") { it.dueDate == today.plusDays(1) }
        compose.waitUntil(timeoutMillis = 5_000) { onPageExists("Fri, Dec 11") }
        assertTrue(!onPageExists("No date"))
        action("Fri, Dec 11").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Pick a date…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag(TASK_DATE_PAGE_TAG).fetchSemanticsNodes().isNotEmpty()
        }
        action("Back").performClick()
        waitForPage()
        assertTrue(compose.onAllNodesWithTag(TASK_DATE_PAGE_TAG).fetchSemanticsNodes().isEmpty())
        assertTrue(onPageExists("Fri, Dec 11"))
    }

    @Test
    fun thePriorityValueOpensThePriorityChoice() {
        seed("Plan")
        show()
        waitForText("Plan")
        openPage("Plan")
        action("Medium").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        compose.onNode(inPopUp("PRIORITY")).assertExists()
        popUpAction("! High").performClick()
        waitForStored("Plan") { it.priority == TaskPriority.HIGH }
        compose.waitUntil(timeoutMillis = 5_000) { onPageExists("High") }
        assertTrue(!onPageExists("Medium"))
    }

    private fun swipeToNextPage() {
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
        }
        compose.waitForIdle()
    }

    private fun swipeUntil(text: String) {
        repeat(6) { if (!exists(text)) swipeToNextPage() }
        waitForText(text)
    }

    /** MVP-128: the list was on a later page when the task page opened; closing the page brings that page back. */
    @Test
    @Config(qualifiers = "w400dp-h500dp")
    fun backFromATaskPageOnALaterPageOfTheListReturnsToThatPage() {
        for (n in 1..12) seed("Task %02d".format(n), DevelopmentState.TO_DO)
        show()
        waitForText("Task 01")
        swipeUntil("Task 12")
        assertTrue(!exists("Task 01"))
        openPage("Task 12")
        action("Back").performClick()
        waitForNoPage()
        waitForText("Task 12")
        assertTrue(!exists("Task 01"))
        // The system Back does too.
        openPage("Task 12")
        pressBack()
        waitForNoPage()
        waitForText("Task 12")
        assertTrue(!exists("Task 01"))
    }

    @Test
    @Config(qualifiers = "w400dp-h500dp")
    fun aTaskMovedToAnotherSectionOnItsPageComesBackOnThePageThatHoldsIt() {
        for (n in 1..12) seed("Task %02d".format(n), DevelopmentState.TO_DO)
        show()
        waitForText("Task 01")
        openPage("Task 01")
        stateCell(DevelopmentState.DONE).performClick()
        waitForStored("Task 01") { it.state == DevelopmentState.DONE }
        action("Back").performClick()
        waitForNoPage()
        // Done is the last section: the list opens on the last page, not the first.
        waitForText("Task 01")
        assertTrue(!exists("Task 02"))
    }

    /** Acceptance 14.68: leaving the page, by its Back or the system Back, ends its Undo; the list shows none. */
    @Test
    fun leavingThePageEndsItsUndo() {
        seed("Plan", DevelopmentState.IN_PROGRESS)
        seed("Other")
        show()
        waitForText("Plan")
        openPage("Plan")
        stateCell(DevelopmentState.IN_REVIEW).performClick()
        waitForText(undoLabel("Plan", DevelopmentState.IN_REVIEW))
        pressBack()
        waitForNoPage()
        waitForText("Plan")
        compose.waitForIdle()
        assertTrue(!barExists())
        // The page's own Back does too.
        openPage("Plan")
        stateCell(DevelopmentState.DONE).performClick()
        waitForText(undoLabel("Plan", DevelopmentState.DONE))
        action("Back").performClick()
        waitForNoPage()
        waitForText("Plan")
        compose.waitForIdle()
        assertTrue(!barExists())
        assertEquals(DevelopmentState.DONE, stored("Plan").state)
    }

    @Test
    fun aStateChangeStoredAfterTheSystemBackBringsNoUndoToTheList() {
        seed("Plan", DevelopmentState.TO_DO)
        show()
        waitForText("Plan")
        openPage("Plan")
        val hold = CompletableDeferred<Unit>()
        store.gate = hold
        stateCell(DevelopmentState.IN_REVIEW).performClick()
        pressBack()
        waitForNoPage()
        waitForText("Work ▾")
        hold.complete(Unit)
        store.gate = null
        compose.waitUntil(timeoutMillis = 5_000) { store.settled }
        waitForStored("Plan") { it.state == DevelopmentState.IN_REVIEW }
        compose.waitForIdle()
        assertTrue(!barExists())
    }

    @Test
    fun aDoubleTapOnAStateOnThePageIsOneChangeWithItsUndo() {
        seed("Plan", DevelopmentState.IN_PROGRESS)
        show()
        waitForText("Plan")
        openPage("Plan")
        val writes = store.writes
        val hold = CompletableDeferred<Unit>()
        store.gate = hold
        // The second tap lands before the first change is stored, while the page still shows In progress.
        stateCell(DevelopmentState.DONE).performClick()
        stateCell(DevelopmentState.DONE).performClick()
        hold.complete(Unit)
        store.gate = null
        waitForStored("Plan") { it.state == DevelopmentState.DONE }
        compose.waitUntil(timeoutMillis = 5_000) { store.settled }
        assertEquals(writes + 1, store.writes)
        waitForText(undoLabel("Plan", DevelopmentState.DONE))
        action("Undo").performClick()
        waitForStored("Plan") { it.state == DevelopmentState.IN_PROGRESS }
        assertNull(stored("Plan").doneAt)
    }

    @Test
    fun aTaskWithEffortShowsItBoxedAtTheRightOfItsRow() {
        seed("Plan", effort = 8)
        seed("Other")
        seed("Idea", DevelopmentState.BACKLOG, effort = 2)
        show()
        waitForText("Plan")
        val found = badges()
        assertEquals(1, found.size)
        assertEquals("8", badgeText(found.single()))
        val rootRight = compose.onRoot().fetchSemanticsNode().boundsInRoot.right
        val badge = found.single().boundsInRoot
        assertTrue(badge.right <= rootRight)
        assertTrue(rootRight - badge.right < rootRight * 0.15f)
        // The badge sits right of the text column, not over it.
        assertTrue(badge.left >= compose.onNodeWithText("Plan").fetchSemanticsNode().boundsInRoot.right)
        // The row without effort has no badge, and the Backlog page shows its tasks' too.
        assertTrue(exists("Other"))
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        waitForText("Add to Backlog")
        compose.waitUntil(timeoutMillis = 5_000) { badges().size == 1 }
        assertEquals("2", badgeText(badges().single()))
    }

    @Test
    fun theMenusEffortSetsAndClearsThePlannedEffort() {
        seed("Plan")
        show()
        waitForText("Plan")
        longPressText("Plan")
        val labels = listOf("Move to…", "Effort…", "Edit", "Set date", "Priority", "Delete")
        val tops = labels.map { popUpAction(it).fetchSemanticsNode().boundsInRoot.top }
        assertEquals(tops.sorted(), tops)
        assertEquals(tops.size, tops.toSet().size)
        popUpAction("Effort…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("EFFORT") }
        val options = listOf("1 pt", "2 pts", "3 pts", "5 pts", "8 pts", "13 pts")
        val optionTops = options.map { popUpAction(it).fetchSemanticsNode().boundsInRoot.top }
        assertEquals(optionTops.sorted(), optionTops)
        popUpAction("3 pts").performClick()
        waitForStored("Plan") { it.effort == 3 }
        compose.waitUntil(timeoutMillis = 5_000) { badges().size == 1 }
        assertEquals("3", badgeText(badges().single()))
        // Choosing the current one clears it.
        longPressText("Plan")
        popUpAction("Effort…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("EFFORT") }
        popUpAction("3 pts").assertIsSelected()
        popUpAction("3 pts").performClick()
        waitForStored("Plan") { it.effort == null }
        compose.waitUntil(timeoutMillis = 5_000) { badges().isEmpty() }
    }

    @Test
    fun thePageClosesWhenItsTaskIsDeleted() {
        val id = seed("Plan")
        seed("Other")
        show()
        waitForText("Plan")
        openPage("Plan")
        runBlocking { repository.delete(id) }
        waitForNoPage()
        waitForText("Work ▾")
        waitForText("Other")
        assertTrue(!exists("Plan"))
    }

    @Test
    fun thePageClosesWhenItsProjectStopsBeingADevelopmentProject() {
        seed("Plan")
        show()
        waitForText("Plan")
        openPage("Plan")
        // A change made elsewhere (the LAN hub, say): the page goes, and does not come back with the type.
        runBlocking { repository.setProjectType(work, ProjectType.SIMPLE_LIST) }
        waitForNoPage()
        compose.waitForIdle()
        runBlocking { repository.setProjectType(work, ProjectType.DEVELOPMENT) }
        // Back on the list: its state boxes show, not the page.
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithTag(STATE_BOX_TAG).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(!pageExists())
    }

    @Test
    fun otherProjectTypesKeepTheirTap() {
        // Inbox: the row toggles done, as before.
        runBlocking { repository.add(text = "Buy milk") }
        show(into = null)
        waitForText("Buy milk")
        compose.onNodeWithText("Buy milk").performClick()
        waitForGone("Buy milk")
        assertNotNull(stored("Buy milk").doneAt)
        assertTrue(!pageExists())
    }

    @Test
    fun aSimpleListKeepsItsTap() {
        val ideas = runBlocking { repository.createProject("Ideas", ProjectType.SIMPLE_LIST)!! }
        runBlocking { repository.add(text = "Spark", projectId = ideas) }
        show(into = "Ideas")
        waitForText("Spark")
        compose.onNodeWithText("Spark").performClick()
        waitForStored("Spark") { it.doneAt != null }
        assertNotNull(stored("Spark").doneAt)
        assertTrue(!pageExists())
    }
}
