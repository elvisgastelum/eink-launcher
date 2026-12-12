package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.tasks.TASK_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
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
 * A Development project's own list on the Tasks route: the state sections, the state box, the Move to pop-up, the Undo
 * bar and the Backlog page. A tap on a task's text opens its page and a long press opens its menu (the page itself is in
 * [DevelopmentTaskPageTest]). A tall screen holds a whole small list.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class DevelopmentRouteTest {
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
        store.shown?.complete(Unit)
        runBlocking { job.cancelAndJoin() }
    }

    /**
     * The tasks store, whose writes wait while [gate] is set and not completed, so a test can act before one lands. While
     * [shown] is set and not completed, the screen is not told about new data yet, so a test can act after a write
     * returns and before the list shows it.
     */
    private class GatedStore(private val inner: DataStore<Preferences>) : DataStore<Preferences> {
        @Volatile
        var gate: CompletableDeferred<Unit>? = null

        @Volatile
        var shown: CompletableDeferred<Unit>? = null

        private val started = AtomicInteger()
        private val ended = AtomicInteger()

        /** True when every write started so far has returned. */
        val settled: Boolean get() = started.get() == ended.get()

        override val data: Flow<Preferences> = inner.data.onEach { shown?.await() }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            started.incrementAndGet()
            try {
                gate?.await()
                return inner.updateData(transform)
            } finally {
                ended.incrementAndGet()
            }
        }
    }

    /** Shows the route on Inbox, switches to Work and waits for its title. */
    private fun show() {
        compose.setContent {
            EInkTheme {
                PopUpHost {
                    TasksRoute(repository, onClose = {}, locale = Locale.US, zone = zone)
                }
            }
        }
        waitForText("Inbox ▾")
        switchTo("Inbox ▾", "Work")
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

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    private fun seed(text: String, state: DevelopmentState?, priority: TaskPriority? = null): Long = runBlocking {
        val id = repository.add(text, projectId = work, state = state)!!
        if (priority != null) repository.setPriority(id, priority)
        id
    }

    /** Adds a task in [state] by moving it there after adding it, so a Done task has its done time. */
    private fun seedMoved(text: String, state: DevelopmentState): Long = runBlocking {
        val id = repository.add(text, projectId = work, state = DevelopmentState.TO_DO)!!
        repository.setState(id, state)
        id
    }

    /** The state box of the task with [text], whatever its state. */
    private fun box(text: String) = compose.onNode(
        hasTestTag(STATE_BOX_TAG) and SemanticsMatcher("describes $text") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("$text, ") } == true
        },
    )

    private fun boxExists(text: String, state: DevelopmentState) = compose.onAllNodes(
        hasTestTag(STATE_BOX_TAG) and SemanticsMatcher("is ${stateBoxDescription(text, state)}") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(stateBoxDescription(text, state)) == true
        },
    ).fetchSemanticsNodes().isNotEmpty()

    private fun waitForBox(text: String, state: DevelopmentState) =
        compose.waitUntil(timeoutMillis = 5_000) { boxExists(text, state) }

    private fun waitForStored(text: String, state: DevelopmentState) =
        compose.waitUntil(timeoutMillis = 5_000) { tasks().any { it.text == text && it.state == state } }

    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    private fun barExists() = compose.onAllNodesWithTag(UNDO_BAR_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun waitForNoBar() = compose.waitUntil(timeoutMillis = 5_000) { !barExists() }

    private fun longPressBox(text: String) {
        box(text).performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun longPressText(text: String) {
        compose.onNodeWithText(text).performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun type(text: String) = compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput(text)

    private fun openBacklog() {
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        // The field's hint: the page shows it whether or not it has tasks.
        waitForText("Add to Backlog")
    }

    @Test
    fun theListShowsInProgressInReviewToDoAndDoneInOrderWithPriorityFirstAndNoBacklogSection() {
        seed("Build", DevelopmentState.IN_PROGRESS)
        seed("Fix", DevelopmentState.IN_PROGRESS, TaskPriority.HIGH)
        seedMoved("Review it", DevelopmentState.IN_REVIEW)
        seed("Plan", DevelopmentState.TO_DO)
        seedMoved("Ship", DevelopmentState.DONE)
        seed("Later", DevelopmentState.BACKLOG)
        show()
        waitForText("Ship")
        val order = listOf("IN PROGRESS", "! Fix", "Build", "IN REVIEW", "Review it", "TO DO", "Plan", "DONE", "Ship", "Backlog · 1")
        val tops = order.map { top(it) }
        assertEquals(tops.sorted(), tops)
        assertEquals(tops.size, tops.toSet().size)
        assertTrue(!exists("Later"))
        assertTrue(!exists("BACKLOG"))
        compose.onNodeWithTag(BACKLOG_LINK_TAG).assertExists()
        assertTrue(exists("›"))
    }

    @Test
    fun eachBoxTapMovesTheTaskOneStateForwardFromTheBacklogToDoneAndDoneStaysDone() {
        seed("Task", DevelopmentState.BACKLOG)
        show()
        openBacklog()
        box("Task").performClick()
        waitForStored("Task", DevelopmentState.TO_DO)
        waitForText("Nothing in the Backlog.")
        pressBackToList()
        waitForBox("Task", DevelopmentState.TO_DO)
        assertTrue(top("TO DO") < top("Task"))
        box("Task").performClick()
        waitForStored("Task", DevelopmentState.IN_PROGRESS)
        waitForBox("Task", DevelopmentState.IN_PROGRESS)
        assertTrue(top("IN PROGRESS") < top("Task"))
        box("Task").performClick()
        waitForStored("Task", DevelopmentState.IN_REVIEW)
        waitForBox("Task", DevelopmentState.IN_REVIEW)
        box("Task").performClick()
        waitForStored("Task", DevelopmentState.DONE)
        waitForBox("Task", DevelopmentState.DONE)
        assertEquals(clock.instant(), stored("Task").doneAt)
        assertTrue(top("DONE") < top("Task"))
        val before = tasks()
        box("Task").performClick()
        compose.waitForIdle()
        assertEquals(before, tasks())
        waitForBox("Task", DevelopmentState.DONE)
    }

    /** Leaves the Backlog page with its Back action and waits for the list. */
    private fun pressBackToList() {
        action("Back").performClick()
        waitForText("Work ▾")
    }

    @Test
    fun longPressingTheBoxOpensMoveToAndTheTextMenuOpensItToo() {
        seed("Plan", DevelopmentState.TO_DO)
        seed("Other", DevelopmentState.TO_DO)
        show()
        waitForBox("Plan", DevelopmentState.TO_DO)
        longPressBox("Plan")
        compose.onNode(inPopUp("MOVE TO")).assertExists()
        DevelopmentState.entries.forEach { popUpAction(it.label()).assertExists() }
        popUpAction("Backlog").performClick()
        waitForGone("Plan")
        waitForText(backlogLinkLabel(1))
        assertEquals(DevelopmentState.BACKLOG, stored("Plan").state)
        // The task menu's "Move to…" opens the same pop-up.
        longPressText("Other")
        popUpAction("Move to…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("MOVE TO") }
        popUpAction("In review").performClick()
        waitForStored("Other", DevelopmentState.IN_REVIEW)
        waitForBox("Other", DevelopmentState.IN_REVIEW)
    }

    @Test
    fun theTaskMenuListsMoveToEffortEditSetDatePriorityAndDelete() {
        seed("Plan", DevelopmentState.TO_DO)
        show()
        waitForText("Plan")
        longPressText("Plan")
        val labels = listOf("Move to…", "Effort…", "Edit", "Set date", "Priority", "Delete", "Cancel")
        val tops = labels.map { popUpAction(it).fetchSemanticsNode().boundsInRoot.top }
        assertEquals(tops.sorted(), tops)
        assertEquals(tops.size, tops.toSet().size)
    }

    @Test
    fun tappingATasksTextOpensItsPageAndLongPressingItOpensItsMenu() {
        seed("Plan", DevelopmentState.TO_DO)
        show()
        waitForText("Plan")
        compose.onNodeWithText("Plan").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag(TASK_PAGE_TAG).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(!popUpOpen())
        assertEquals(null, stored("Plan").doneAt)
        assertEquals(DevelopmentState.TO_DO, stored("Plan").state)
        action("Back").performClick()
        waitForText("Work ▾")
        longPressText("Plan")
        popUpAction("Move to…").assertExists()
        assertTrue(compose.onAllNodesWithTag(TASK_PAGE_TAG).fetchSemanticsNodes().isEmpty())
        assertEquals(null, stored("Plan").doneAt)
        assertEquals(DevelopmentState.TO_DO, stored("Plan").state)
    }

    @Test
    fun theBacklogPageComesBackAfterTheDueDatePageOpenedFromIt() {
        seed("Idea", DevelopmentState.BACKLOG)
        show()
        openBacklog()
        waitForText("Idea")
        longPressText("Idea")
        popUpAction("Set date").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Pick a date…").performClick()
        waitForText("Due date")
        action("Back").performClick()
        waitForText("Add to Backlog")
        assertTrue(exists("Idea"))
        assertTrue(!exists("Work ▾"))
    }

    @Test
    fun leavingTheBacklogByTheSystemBackEndsItsUndo() {
        seed("Idea", DevelopmentState.BACKLOG)
        seed("Other idea", DevelopmentState.BACKLOG)
        show()
        openBacklog()
        waitForBox("Idea", DevelopmentState.BACKLOG)
        box("Idea").performClick()
        waitForText(undoLabel("Idea", DevelopmentState.TO_DO))
        pressBack()
        waitForText("Work ▾")
        waitForBox("Idea", DevelopmentState.TO_DO)
        assertTrue(!barExists())
    }

    @Test
    fun aChangeStoredAfterTheNextActionBringsNoUndoBack() {
        seed("Plan", DevelopmentState.TO_DO)
        show()
        waitForBox("Plan", DevelopmentState.TO_DO)
        val hold = CompletableDeferred<Unit>()
        store.gate = hold
        box("Plan").performClick()
        // The next action, the task's menu, comes before the change is stored.
        longPressText("Plan")
        hold.complete(Unit)
        store.gate = null
        waitForStored("Plan", DevelopmentState.IN_PROGRESS)
        compose.waitForIdle()
        // The open menu hides the screen under it; Cancel closes it without being an action of its own.
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        compose.waitForIdle()
        assertTrue(!barExists())
        waitForBox("Plan", DevelopmentState.IN_PROGRESS)
    }

    @Test
    fun aDoubleTapOnABoxMovesTheTaskOneStateAndKeepsItsUndo() {
        seed("Plan", DevelopmentState.TO_DO)
        show()
        waitForBox("Plan", DevelopmentState.TO_DO)
        val hold = CompletableDeferred<Unit>()
        store.gate = hold
        // The second tap lands before the first change is stored, on the box that still shows To do.
        box("Plan").performClick()
        box("Plan").performClick()
        hold.complete(Unit)
        store.gate = null
        waitForStored("Plan", DevelopmentState.IN_PROGRESS)
        waitForText(undoLabel("Plan", DevelopmentState.IN_PROGRESS))
        waitForBox("Plan", DevelopmentState.IN_PROGRESS)
    }

    @Test
    fun aSecondTapAfterTheChangeIsStoredButBeforeTheListShowsItKeepsItsUndo() {
        seed("Plan", DevelopmentState.TO_DO)
        show()
        waitForBox("Plan", DevelopmentState.TO_DO)
        val shown = CompletableDeferred<Unit>()
        store.shown = shown
        box("Plan").performClick()
        // The change is stored and its Undo is up, while the list still shows To do.
        waitForText(undoLabel("Plan", DevelopmentState.IN_PROGRESS))
        assertTrue(boxExists("Plan", DevelopmentState.TO_DO))
        box("Plan").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { store.settled }
        compose.waitForIdle()
        shown.complete(Unit)
        store.shown = null
        waitForBox("Plan", DevelopmentState.IN_PROGRESS)
        assertTrue(barExists())
        assertEquals(DevelopmentState.IN_PROGRESS, stored("Plan").state)
    }

    @Test
    fun aBoxTapWhileUndoIsBeingStoredChangesNothingMore() {
        seed("Plan", DevelopmentState.TO_DO)
        show()
        waitForBox("Plan", DevelopmentState.TO_DO)
        box("Plan").performClick()
        waitForStored("Plan", DevelopmentState.IN_PROGRESS)
        waitForText(undoLabel("Plan", DevelopmentState.IN_PROGRESS))
        waitForBox("Plan", DevelopmentState.IN_PROGRESS)
        val hold = CompletableDeferred<Unit>()
        store.gate = hold
        action("Undo").performClick()
        // The list still shows In progress: the tap lands before Undo is stored.
        box("Plan").performClick()
        hold.complete(Unit)
        store.gate = null
        compose.waitUntil(timeoutMillis = 5_000) { store.settled }
        waitForBox("Plan", DevelopmentState.TO_DO)
        assertEquals(DevelopmentState.TO_DO, stored("Plan").state)
        assertTrue(!barExists())
    }

    @Test
    fun aBacklogChangeStoredAfterTheSystemBackBringsNoUndoToTheList() {
        seed("Idea", DevelopmentState.BACKLOG)
        show()
        openBacklog()
        waitForBox("Idea", DevelopmentState.BACKLOG)
        val hold = CompletableDeferred<Unit>()
        store.gate = hold
        box("Idea").performClick()
        pressBack()
        waitForText("Work ▾")
        hold.complete(Unit)
        store.gate = null
        compose.waitUntil(timeoutMillis = 5_000) { store.settled }
        waitForBox("Idea", DevelopmentState.TO_DO)
        compose.waitForIdle()
        assertTrue(!barExists())
    }

    @Test
    @Config(qualifiers = "w400dp-h500dp")
    fun aLongListPagesAndABoxTapDoesNotJumpToTheTaskJustAdded() {
        for (n in 1..12) seed("Task %02d".format(n), DevelopmentState.TO_DO)
        show()
        waitForText("Task 01")
        assertTrue(top("TO DO") < top("Task 01"))
        assertTrue(!exists("Task 12"))
        type("Newest")
        action("Add").performClick()
        // The new task's page is shown.
        waitForText("Newest")
        assertTrue(!exists("Task 01"))
        repeat(5) {
            if (!exists("Task 01")) {
                compose.onNodeWithTag("pagedScreen").performTouchInput {
                    swipe(Offset(width / 2f, height * 0.3f), Offset(width / 2f, height * 0.7f), durationMillis = 200)
                }
                compose.waitForIdle()
            }
        }
        waitForText("Task 01")
        box("Task 01").performClick()
        waitForStored("Task 01", DevelopmentState.IN_PROGRESS)
        waitForText("IN PROGRESS")
        compose.waitForIdle()
        // Still the first page: the tap ended keeping the new task in view.
        assertTrue(exists("Task 01"))
        assertTrue(!exists("Newest"))
        assertTrue(top("IN PROGRESS") < top("Task 01"))
    }

    @Test
    fun undoPutsBackTheStoredStateAndDoneTimeAndHidesTheBar() {
        seed("Plan", DevelopmentState.TO_DO)
        seedMoved("Ship", DevelopmentState.DONE)
        show()
        waitForBox("Plan", DevelopmentState.TO_DO)
        val beforeTap = tasks()
        box("Plan").performClick()
        waitForStored("Plan", DevelopmentState.IN_PROGRESS)
        waitForText(undoLabel("Plan", DevelopmentState.IN_PROGRESS))
        action("Undo").performClick()
        waitForNoBar()
        compose.waitUntil(timeoutMillis = 5_000) { tasks() == beforeTap }
        waitForBox("Plan", DevelopmentState.TO_DO)
        // A Done task moved back to To do gets its old done time back.
        val oldDoneAt = stored("Ship").doneAt
        assertNotNull(oldDoneAt)
        val beforeMove = tasks()
        longPressBox("Ship")
        popUpAction("To do").performClick()
        waitForStored("Ship", DevelopmentState.TO_DO)
        assertNull(stored("Ship").doneAt)
        waitForText(undoLabel("Ship", DevelopmentState.TO_DO))
        action("Undo").performClick()
        waitForNoBar()
        compose.waitUntil(timeoutMillis = 5_000) { tasks() == beforeMove }
        assertEquals(oldDoneAt, stored("Ship").doneAt)
        assertEquals(DevelopmentState.DONE, stored("Ship").state)
    }

    @Test
    fun theUndoBarStaysUntilTheNextActionAndTheNextActionRemovesIt() {
        seed("First", DevelopmentState.TO_DO)
        seed("Second", DevelopmentState.TO_DO)
        show()
        waitForBox("First", DevelopmentState.TO_DO)
        box("First").performClick()
        waitForText(undoLabel("First", DevelopmentState.IN_PROGRESS))
        compose.mainClock.advanceTimeBy(10_000)
        compose.waitForIdle()
        assertTrue(barExists())
        assertTrue(exists(undoLabel("First", DevelopmentState.IN_PROGRESS)))
        // A second change replaces it.
        box("Second").performClick()
        waitForText(undoLabel("Second", DevelopmentState.IN_PROGRESS))
        assertTrue(!exists(undoLabel("First", DevelopmentState.IN_PROGRESS)))
        // Adding a task removes it.
        type("Third")
        action("Add").performClick()
        waitForNoBar()
        waitForText("Third")
        // Opening the Backlog removes it.
        box("First").performClick()
        waitForText(undoLabel("First", DevelopmentState.IN_REVIEW))
        openBacklog()
        waitForNoBar()
        pressBackToList()
        // Opening a task menu removes it.
        box("Second").performClick()
        waitForText(undoLabel("Second", DevelopmentState.IN_REVIEW))
        longPressText("Third")
        waitForNoBar()
    }

    @Test
    fun theBacklogPageListsItsTasksUnderNoEpicAndBothBackActionsReturnToTheList() {
        seed("Low", DevelopmentState.BACKLOG)
        seed("Urgent", DevelopmentState.BACKLOG, TaskPriority.HIGH)
        seed("Plan", DevelopmentState.TO_DO)
        show()
        waitForText("Backlog · 2")
        openBacklog()
        assertTrue(exists("Backlog"))
        assertTrue(!exists("Work ▾"))
        assertTrue(!exists("Backlog ▾"))
        action("Back").assertExists()
        assertTrue(exists("NO EPIC"))
        assertTrue(top("NO EPIC") < top("! Urgent"))
        assertTrue(top("! Urgent") < top("Low"))
        assertTrue(!exists("Plan"))
        pressBackToList()
        waitForText("Plan")
        openBacklog()
        pressBack()
        waitForText("Work ▾")
        waitForText("Plan")
    }

    @Test
    fun tappingABacklogBoxMakesTheTaskToDoAndShowsTheUndoBarOnThePage() {
        seed("Later", DevelopmentState.BACKLOG)
        show()
        openBacklog()
        box("Later").performClick()
        waitForText(undoLabel("Later", DevelopmentState.TO_DO))
        waitForText("Nothing in the Backlog.")
        assertTrue(exists("Nothing in the Backlog."))
        assertTrue(barExists())
        pressBackToList()
        waitForBox("Later", DevelopmentState.TO_DO)
        assertTrue(top("TO DO") < top("Later"))
    }

    @Test
    fun addStoresToDoOnTheListAndBacklogOnTheBacklogPage() {
        show()
        waitForText("Add to Work")
        type("Listed")
        action("Add").performClick()
        waitForStored("Listed", DevelopmentState.TO_DO)
        waitForBox("Listed", DevelopmentState.TO_DO)
        assertTrue(top("TO DO") < top("Listed"))
        waitForText("Backlog · 0")
        openBacklog()
        waitForText("Add to Backlog")
        type("Parked")
        action("Add").performClick()
        waitForStored("Parked", DevelopmentState.BACKLOG)
        waitForText("Parked")
        assertTrue(!exists("Listed"))
        pressBackToList()
        waitForText("Backlog · 1")
        assertTrue(!exists("Parked"))
    }

    @Test
    fun anEmptyDevelopmentProjectAndItsBacklogShowTheirEmptyMessages() {
        show()
        waitForText("Nothing to do.")
        waitForText("Backlog · 0")
        compose.onNodeWithTag(BACKLOG_LINK_TAG).performClick()
        waitForText("Nothing in the Backlog.")
        assertTrue(!exists("Nothing to do."))
    }

    @Test
    fun changingTheTypeToSimpleListAndBackKeepsEveryTasksState() {
        seed("Later", DevelopmentState.BACKLOG)
        seed("Plan", DevelopmentState.TO_DO)
        seed("Build", DevelopmentState.IN_PROGRESS)
        seedMoved("Review it", DevelopmentState.IN_REVIEW)
        seedMoved("Ship", DevelopmentState.DONE)
        show()
        waitForBox("Ship", DevelopmentState.DONE)
        val before = tasks()
        openMenu("Change type")
        popUpAction("Simple list").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !boxExists("Plan", DevelopmentState.TO_DO) }
        assertEquals(before, tasks())
        openMenu("Change type")
        popUpAction("Development project").performClick()
        waitForBox("Plan", DevelopmentState.TO_DO)
        assertEquals(before.map { it.text to it.state }, tasks().map { it.text to it.state })
        assertEquals(before, tasks())
        waitForBox("Build", DevelopmentState.IN_PROGRESS)
        waitForBox("Review it", DevelopmentState.IN_REVIEW)
        waitForBox("Ship", DevelopmentState.DONE)
        waitForText("Backlog · 1")
    }
}
