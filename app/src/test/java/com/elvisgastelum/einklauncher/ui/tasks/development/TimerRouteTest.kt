package com.elvisgastelum.einklauncher.ui.tasks.development

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The Development task timer on the Tasks route (MVP-129): the menu's Start task and Pause, the task page's time part and
 * its Time spent page, the running row's tag, and the minutes read again only when the clock's minute changes.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class TimerRouteTest {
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
    private var job = Job()
    private lateinit var store: GatedStore
    private lateinit var repository: TasksRepository
    private var work = 0L

    @Before
    fun setUp() {
        open()
        work = runBlocking { repository.createProject("Work", ProjectType.DEVELOPMENT)!! }
    }

    @After
    fun tearDown() {
        store.gate?.complete(Unit)
        runBlocking { job.cancelAndJoin() }
    }

    /** A repository over the one tasks file, as the app builds it on a start. */
    private fun open() {
        store = GatedStore(TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb")))
        repository = TasksRepository(store, clock, { zone }, { Locale.US })
    }

    private fun show(size: TextSize = TextSize.M) {
        compose.setContent {
            EInkTheme(textSize = size) {
                PopUpHost {
                    TasksRoute(repository, onClose = {}, locale = Locale.US, zone = zone)
                }
            }
        }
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

    private fun tasks() = runBlocking { repository.tasks.first() }

    private fun stored(text: String) = tasks().first { it.text == text }

    private fun waitForStored(text: String, check: (Task) -> Boolean) =
        compose.waitUntil(timeoutMillis = 5_000) { tasks().any { it.text == text && check(it) } }

    private fun seed(text: String, state: DevelopmentState = DevelopmentState.TO_DO): Long =
        runBlocking { repository.add(text = text, projectId = work, state = state)!! }

    private fun minutesLater(minutes: Long) {
        clock.now = clock.now.plus(Duration.ofMinutes(minutes))
    }

    /** The clock reads its minutes again only on a clock broadcast, as it does on the phone each minute. */
    private fun tick() {
        ApplicationProvider.getApplicationContext<Context>().sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun longPressText(text: String) {
        compose.onNodeWithText(text).performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun openPage(rowText: String) {
        compose.onNodeWithText(rowText).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { pageExists() }
    }

    private fun pageExists() = compose.onAllNodesWithTag(TASK_PAGE_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun onPage(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG)))

    private fun onPageExists(text: String, substring: Boolean = false) =
        compose.onAllNodes(hasText(text, substring = substring) and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG)))
            .fetchSemanticsNodes().isNotEmpty()

    private fun onPageButton(text: String) =
        compose.onNode(hasText(text) and hasClickAction() and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG)))

    private fun swipePage(forward: Boolean) {
        val (from, to) = if (forward) 0.7f to 0.3f else 0.3f to 0.7f
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * from), Offset(width / 2f, height * to), durationMillis = 200)
        }
        compose.waitForIdle()
    }

    /**
     * Waits a little for [text] to be stored and shown on the page in view, and only then turns the task page's pages
     * until it is on screen: swiping while a tap is still being saved can fail to inject the touch.
     */
    private fun reach(text: String) {
        runCatching { compose.waitUntil(timeoutMillis = 500) { onPageExists(text) } }
        val deadline = System.currentTimeMillis() + 6_000
        do {
            if (onPageExists(text)) return
            repeat(6) { if (!onPageExists(text)) swipePage(forward = true) }
            repeat(12) { if (!onPageExists(text)) swipePage(forward = false) }
            if (onPageExists(text)) return
            Thread.sleep(100)
            compose.waitForIdle()
        } while (System.currentTimeMillis() < deadline)
        throw AssertionError("\"$text\" is on no page of the task page")
    }

    private fun nodeText(node: SemanticsNode): String =
        node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: node.children.joinToString("") { nodeText(it) }

    private fun tagNodes() = compose.onAllNodesWithTag("timer_tag", useUnmergedTree = true).fetchSemanticsNodes()

    private fun tagTexts() = tagNodes().map { nodeText(it) }

    private fun waitForTag(text: String) = compose.waitUntil(timeoutMillis = 5_000) { text in tagTexts() }

    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    private fun pressBackOnTimePage() = action("Back").performClick()

    @Test
    fun aStoppedTasksMenuListsStartTaskFirstAndARunningOnesListsPauseFirst() {
        val plan = seed("Plan")
        seed("Other")
        show()
        waitForText("Plan")
        longPressText("Plan")
        val labels = listOf("Start task", "Move to…", "Effort…", "Edit", "Set date", "Priority", "Delete", "Cancel")
        val tops = labels.map { popUpAction(it).fetchSemanticsNode().boundsInRoot.top }
        assertEquals(tops.sorted(), tops)
        assertEquals(tops.size, tops.toSet().size)
        assertTrue(!popUpExists("Pause"))
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        runBlocking { repository.startTimer(plan) }
        waitForTag("0m")
        longPressText("Plan")
        val running = listOf("Pause", "Move to…", "Effort…", "Edit", "Set date", "Priority", "Delete", "Cancel")
        val runningTops = running.map { popUpAction(it).fetchSemanticsNode().boundsInRoot.top }
        assertEquals(runningTops.sorted(), runningTops)
        assertEquals(runningTops.size, runningTops.toSet().size)
        assertTrue(!popUpExists("Start task"))
    }

    @Test
    fun startTaskFromTheMenuStartsTheMinutesAndTheRowShowsThem() {
        seed("Other", DevelopmentState.IN_PROGRESS)
        seed("Plan")
        show()
        waitForText("Plan")
        longPressText("Plan")
        popUpAction("Start task").performClick()
        waitForStored("Plan") { it.state == DevelopmentState.IN_PROGRESS && it.startedAt != null }
        assertEquals(clock.instant(), stored("Plan").startedAt)
        waitForTag("0m")
        assertEquals(listOf("0m"), tagTexts())
        // The running task is the first row of In progress.
        assertTrue(top("Plan") < top("Other"))
        minutesLater(38)
        tick()
        waitForTag("38m")
    }

    @Test
    fun startTaskFromAnotherTasksMenuPausesTheRunningOneAndOnlyTheNewRowHasTheTag() {
        val a = seed("Alpha")
        seed("Beta")
        runBlocking { repository.startTimer(a) }
        minutesLater(7)
        show()
        waitForText("Beta")
        waitForTag("7m")
        longPressText("Beta")
        popUpAction("Start task").performClick()
        waitForStored("Beta") { it.startedAt != null }
        assertNull(stored("Alpha").startedAt)
        assertEquals(7, stored("Alpha").spentMinutes)
        assertEquals(1, tasks().count { it.startedAt != null })
        compose.waitUntil(timeoutMillis = 5_000) { tagTexts() == listOf("0m") }
        assertEquals(1, tagNodes().size)
        assertTrue(tagNodes().single().boundsInRoot.top >= top("Beta") - 1f)
        assertTrue(tagNodes().single().boundsInRoot.top < top("Beta") + 200f)
    }

    @Test
    fun theTaskPageTimesTheTaskWithStartPauseMinusFivePlusFiveAndTheMinutesNeverBelowZero() {
        seed("Plan")
        show()
        waitForText("Plan")
        openPage("Plan")
        reach("TIME SPENT")
        reach("0 min")
        reach("Start task")
        onPageButton("Start task").performClick()
        reach("Pause")
        // In the clock's 12- or 24-hour time: "10:00" or "10:00 AM".
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText("Running since 10:00", substring = true) and hasAnyAncestor(hasTestTag(TASK_PAGE_TAG)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        minutesLater(3)
        tick()
        reach("3 min")
        // +5 and −5 change the total; "Running since" keeps the time the task started.
        onPageButton("+5").performClick()
        reach("8 min")
        assertTrue(onPageExists("Running since 10:00", substring = true))
        onPageButton("−5").performClick()
        reach("3 min")
        assertTrue(onPageExists("Running since 10:00", substring = true))
        onPageButton("−5").performClick()
        reach("0 min")
        assertTrue(!onPageExists("3 min"))
        waitForStored("Plan") { it.spentMinutes == 0 && it.startedAt != null }
        onPageButton("+5").performClick()
        reach("5 min")
        onPageButton("Pause").performClick()
        reach("Start task")
        waitForStored("Plan") { it.startedAt == null }
        assertEquals(5, stored("Plan").spentMinutes)
        minutesLater(10)
        tick()
        assertTrue(onPageExists("5 min"))
        assertTrue(!onPageExists("15 min"))
    }

    @Test
    fun setOpensTheTimeSpentPageThatSavesOnTheImeActionAndBackLeavesTheMinutesAlone() {
        seed("Plan")
        show()
        waitForText("Plan")
        openPage("Plan")
        reach("Set…")
        onPageButton("Set…").performClick()
        waitForText("Time spent")
        // A section label, drawn uppercase.
        assertTrue(exists("MINUTES"))
        assertTrue(exists("Back"))
        compose.onNode(hasSetTextAction()).performTextReplacement("90")
        compose.onNode(hasSetTextAction()).performImeAction()
        waitForGone("Time spent")
        compose.waitUntil(timeoutMillis = 5_000) { pageExists() }
        reach("1 h 30 min")
        waitForStored("Plan") { it.spentMinutes == 90 }
        reach("Set…")
        onPageButton("Set…").performClick()
        waitForText("Time spent")
        compose.onNode(hasSetTextAction()).performTextReplacement("5")
        pressBackOnTimePage()
        waitForGone("Time spent")
        compose.waitUntil(timeoutMillis = 5_000) { pageExists() }
        reach("1 h 30 min")
        assertEquals(90, stored("Plan").spentMinutes)
    }

    @Test
    fun movingTheRunningTaskToInReviewStopsItAndUndoRunsItAgain() {
        val plan = seed("Plan", DevelopmentState.IN_PROGRESS)
        runBlocking { repository.startTimer(plan) }
        show()
        waitForText("Plan")
        waitForTag("0m")
        minutesLater(7)
        tick()
        waitForTag("7m")
        longPressText("Plan")
        popUpAction("Move to…").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("MOVE TO") }
        popUpAction("In review").performClick()
        waitForStored("Plan") { it.state == DevelopmentState.IN_REVIEW && it.startedAt == null }
        compose.waitUntil(timeoutMillis = 5_000) { tagNodes().isEmpty() }
        // The hour before the Undo is not counted: its 7 minutes run again from the Undo, at 11:07.
        waitForText("Undo")
        minutesLater(60)
        tick()
        action("Undo").performClick()
        waitForStored("Plan") { it.state == DevelopmentState.IN_PROGRESS && it.startedAt != null }
        waitForTag("7m")
        assertEquals(Instant.parse("2026-12-10T11:07:00Z"), stored("Plan").startedAt)
        assertEquals(7, stored("Plan").spentMinutes)
        minutesLater(3)
        tick()
        waitForTag("10m")
        openPage("Plan")
        reach("10 min")
        assertTrue(onPageExists("Running since 11:07", substring = true))
    }

    @Test
    fun aTapOnABoxMovesATaskToInProgressAndStartsNoMinutes() {
        val running = seed("Alpha")
        seed("Plan")
        runBlocking { repository.startTimer(running) }
        show()
        waitForText("Plan")
        waitForTag("0m")
        compose.onNode(
            hasTestTag(STATE_BOX_TAG) and
                hasContentDescription(stateBoxDescription("Plan", DevelopmentState.TO_DO)),
        ).performClick()
        waitForStored("Plan") { it.state == DevelopmentState.IN_PROGRESS }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasContentDescription(stateBoxDescription("Plan", DevelopmentState.IN_PROGRESS)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        minutesLater(4)
        tick()
        waitForTag("4m")
        // Only the task that was running counts, and only its row has a tag.
        assertEquals(listOf("4m"), tagTexts())
        assertNull(stored("Plan").startedAt)
        assertEquals(0, stored("Plan").spentMinutes)
        assertEquals(Instant.parse("2026-12-10T10:00:00Z"), stored("Alpha").startedAt)
    }

    @Test
    fun theSystemBackOnTheTimeSpentPageReturnsToTheTaskPageAndChangesNothing() {
        val plan = seed("Plan")
        runBlocking {
            repository.setMinutes(plan, 12)
            repository.startTimer(plan)
        }
        val before = tasks()
        show()
        waitForText("Plan")
        openPage("Plan")
        reach("Set…")
        onPageButton("Set…").performClick()
        waitForText("Time spent")
        compose.onNode(hasSetTextAction()).performTextReplacement("90")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForGone("Time spent")
        compose.waitUntil(timeoutMillis = 5_000) { pageExists() }
        reach("12 min")
        assertEquals(before, tasks())
    }

    @Test
    fun aRestartReadsTheRunningTaskMinutesFromTheClockAndTheRowShowsThem() {
        val plan = seed("Plan")
        runBlocking { repository.startTimer(plan) }
        // The first store goes before a second opens on the same file: DataStore allows one instance per file.
        runBlocking { job.cancelAndJoin() }
        job = Job()
        minutesLater(125)
        open()
        compose.waitUntil(timeoutMillis = 5_000) { stored("Plan").startedAt != null }
        show()
        waitForText("Plan")
        waitForTag("2h 5m")
        assertEquals(listOf("2h 5m"), tagTexts())
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun atTheLargestFontEveryTimerButtonOnTheTaskPageIsA48DpTarget() {
        seed("Plan")
        show(TextSize.XL)
        waitForText("Plan")
        openPage("Plan")
        val min = with(compose.density) { 48.dp.toPx() }
        listOf("Start task", "−5", "+5", "Set…").forEach { label ->
            reach(label)
            val bounds = onPageButton(label).fetchSemanticsNode().boundsInRoot
            assertTrue("$label is ${bounds.width} x ${bounds.height}", bounds.width >= min && bounds.height >= min)
        }
        assertTrue(compose.onRoot().fetchSemanticsNode().boundsInRoot.width > 0f)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun atTheLargestFontEveryControlOnTheTimeSpentPageIsA48DpTarget() {
        // Two lines, the most the page shows of a name.
        val name = "Write the hub copy for the Tasks pages and check it on the phone"
        seed(name)
        show(TextSize.XL)
        waitForText(name)
        openPage(name)
        reach("Set…")
        onPageButton("Set…").performClick()
        waitForText("Time spent")
        val min = with(compose.density) { 48.dp.toPx() }
        val controls = mapOf(
            "Back" to action("Back"),
            "Save" to action("Save"),
            "the minutes field" to compose.onNode(hasSetTextAction()),
        )
        controls.forEach { (label, control) ->
            // Clipped to the screen, so a control pushed off it is too small as well.
            val bounds = control.fetchSemanticsNode().boundsInRoot
            assertTrue("$label is ${bounds.width} x ${bounds.height}", bounds.width >= min && bounds.height >= min)
        }
    }

    /** Finished tasks of [project], each [minutes] long at [points], for the learned rate (MVP-130). */
    private fun finish(project: Long, count: Int, points: Int, minutes: Int) {
        repeat(count) { index ->
            val text = "Done $project $index"
            val id = runBlocking { repository.add(text = text, projectId = project, state = DevelopmentState.TO_DO)!! }
            runBlocking {
                repository.setEffort(id, points)
                repository.setMinutes(id, minutes)
                repository.setState(id, DevelopmentState.DONE)
            }
            waitForStored(text) { it.effort == points && it.spentMinutes == minutes && it.isDone }
        }
    }

    @Test
    fun theTaskPageShowsSpentEffortOnlyOnceMinutesAreSpentAtTheDefaultRate() {
        seed("Plan")
        show()
        waitForText("Plan")
        openPage("Plan")
        reach("0 min")
        assertTrue(!onPageExists("Spent effort"))
        onPageButton("+5").performClick()
        reach("5 min")
        waitForStored("Plan") { it.spentMinutes == 5 }
        onPageButton("+5").performClick()
        reach("10 min")
        waitForStored("Plan") { it.spentMinutes == 10 }
        runBlocking { repository.setMinutes(stored("Plan").id, 72) }
        waitForStored("Plan") { it.spentMinutes == 72 }
        reach("1 h 12 min")
        reach("Spent effort")
        reach("≈ 1 pt")
    }

    @Test
    fun theSpentEffortFollowsTheProjectsLearnedRateAndNotAnotherProjects() {
        val other = runBlocking { repository.createProject("Other", ProjectType.DEVELOPMENT)!! }
        finish(project = other, count = 5, points = 1, minutes = 600)
        finish(project = work, count = 5, points = 3, minutes = 120)
        seed("Plan")
        runBlocking { repository.setMinutes(stored("Plan").id, 72) }
        waitForStored("Plan") { it.spentMinutes == 72 }
        show()
        waitForText("Plan")
        openPage("Plan")
        reach("1 h 12 min")
        reach("Spent effort")
        reach("≈ 2 pts")
    }

    @Test
    fun theSpentEffortFollowsTheRunningTimerAfterATick() {
        seed("Plan")
        show()
        waitForText("Plan")
        openPage("Plan")
        reach("Start task")
        onPageButton("Start task").performClick()
        reach("Pause")
        waitForStored("Plan") { it.startedAt != null }
        minutesLater(72)
        tick()
        reach("1 h 12 min")
        reach("≈ 1 pt")
        minutesLater(60)
        tick()
        reach("2 h 12 min")
        reach("≈ 2 pts")
    }
}
