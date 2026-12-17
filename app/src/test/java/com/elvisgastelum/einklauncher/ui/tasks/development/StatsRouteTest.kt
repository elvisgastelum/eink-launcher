package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The Stats page on the Tasks route (MVP-130): the "⋯" menu's Stats entry on a Development project, its two tabs, Back,
 * the months in the phone's zone, that opening and turning it writes nothing, and its paging at the biggest text size.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class StatsRouteTest {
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
    private var zone: ZoneId = ZoneOffset.UTC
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

    /** Opens the repository again over the same file with the phone in [newZone]; one store goes before a second opens. */
    private fun reopenIn(newZone: ZoneId) {
        runBlocking { job.cancelAndJoin() }
        job = Job()
        zone = newZone
        open()
    }

    /** Shows the route on Inbox and, unless [switchTo] is null, switches to that project and waits for its title. */
    private fun show(
        size: TextSize = TextSize.M,
        switchTo: String? = "Work",
        restoration: StateRestorationTester? = null,
    ) {
        val content: @Composable () -> Unit = {
            EInkTheme(textSize = size) {
                PopUpHost {
                    TasksRoute(repository, onClose = {}, locale = Locale.US, zone = zone)
                }
            }
        }
        if (restoration != null) restoration.setContent(content) else compose.setContent(content)
        waitForText("Inbox ▾")
        if (switchTo != null) {
            compose.onNodeWithText("Inbox ▾").performClick()
            compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
            popUpAction(switchTo).performClick()
            waitForText("$switchTo ▾")
        }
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

    private fun statsShown() = compose.onAllNodesWithTag(STATS_PAGE_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun rowsShown() = compose.onAllNodesWithTag(STATS_ROW_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun waitForStats() = compose.waitUntil(timeoutMillis = 5_000) { statsShown() }

    private fun openMenu() {
        compose.onNodeWithContentDescription("Project menu").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    private fun openStats() {
        openMenu()
        popUpAction("Stats").performClick()
        waitForStats()
        waitForText("Planned")
    }

    /** Finishes a task of [work] with [effort] points and [minutes] spent, done at [at]; the clock goes back after. */
    private fun finish(text: String, effort: Int, minutes: Int, at: String): Long {
        val saved = clock.now
        clock.now = Instant.parse(at)
        val id = runBlocking { repository.add(text = text, projectId = work, state = DevelopmentState.TO_DO)!! }
        runBlocking {
            repository.setEffort(id, effort)
            repository.setMinutes(id, minutes)
            repository.setDone(id, true)
        }
        clock.now = saved
        return id
    }

    /**
     * The design's month: four tasks done in December worth 18 planned and 23 spent points at 1 pt = 40 min, and one
     * done in November that sets the rate (five counting tasks learn it: 1240 min over 31 pts).
     */
    private fun seedDesign() {
        finish("Old work", effort = 13, minutes = 320, at = "2026-11-20T10:00:00Z")
        finish("Idle stop", effort = 8, minutes = 520, at = "2026-12-01T10:00:00Z")
        finish("Fix the page dots", effort = 3, minutes = 200, at = "2026-12-02T10:00:00Z")
        finish("Weekly report", effort = 2, minutes = 80, at = "2026-12-03T10:00:00Z")
        finish("Hub PIN page", effort = 5, minutes = 120, at = "2026-12-04T10:00:00Z")
    }

    private fun swipePage(forward: Boolean) {
        val (from, to) = if (forward) 0.7f to 0.3f else 0.3f to 0.7f
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * from), Offset(width / 2f, height * to), durationMillis = 200)
        }
        compose.waitForIdle()
    }

    /** Turns the pages until [text] is on screen, waiting for the page's text before each swipe. */
    private fun reach(text: String) {
        val deadline = System.currentTimeMillis() + 10_000
        do {
            if (exists(text)) return
            compose.waitUntil(timeoutMillis = 5_000) { rowsShown() }
            repeat(8) { if (!exists(text)) swipePage(forward = true) }
            repeat(16) { if (!exists(text)) swipePage(forward = false) }
            if (exists(text)) return
            Thread.sleep(100)
            compose.waitForIdle()
        } while (System.currentTimeMillis() < deadline)
        throw AssertionError("\"$text\" is on no page of Stats")
    }

    private fun pressSystemBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun theMenuOpensStatsWithTheDesignNumbersOnThisMonth() {
        seedDesign()
        show()
        openStats()
        waitForText("18 pts")
        assertTrue(exists("23 pts"))
        assertTrue(exists("+28%"))
        assertTrue(exists("1 pt ≈ 40 min"))
        listOf("Idle stop", "Fix the page dots", "Weekly report", "Hub PIN page").forEach { assertTrue(it, exists(it)) }
        listOf("8 → 13", "3 → 5", "2 → 2", "5 → 3").forEach { assertTrue(it, exists(it)) }
        assertTrue(exists("FINISHED"))
        assertTrue(exists("PLANNED → SPENT"))
        assertTrue(exists("The rate comes from your last 5 finished tasks that have time."))
        // Last month's task is not in this month.
        assertFalse(exists("Old work"))
        assertTrue(exists("Stats"))
        // The crumb names the project.
        assertTrue(exists("Work"))
    }

    @Test
    fun byEpicShowsNoEpicWithTheTaskFinishedLastMonthToo() {
        seedDesign()
        show()
        openStats()
        action("By epic").performClick()
        waitForText("NO EPIC")
        waitForText("Old work")
        // 31 planned (18 + 13) and 31 spent (23 + 8): no difference.
        assertTrue(exists("31 pts"))
        assertTrue(exists("0%"))
        assertTrue(exists("13 → 8"))
        assertTrue(exists("1 pt ≈ 40 min"))
        action("This month").performClick()
        waitForGone("NO EPIC")
        assertFalse(exists("Old work"))
        waitForText("18 pts")
    }

    @Test
    fun theBackButtonReturnsToTheList() {
        show()
        openStats()
        action("Back").performClick()
        waitForText("Work ▾")
        assertFalse(statsShown())
    }

    @Test
    fun theSystemBackReturnsToTheList() {
        show()
        openStats()
        pressSystemBack()
        waitForText("Work ▾")
        assertFalse(statsShown())
    }

    @Test
    fun nothingFinishedShowsZeroPointsADashAndTheNoteWithoutACrash() {
        show()
        openStats()
        assertEquals(2, compose.onAllNodesWithText("0 pts").fetchSemanticsNodes().size)
        assertTrue(exists("–"))
        assertTrue(exists("No finished tasks with effort and time this month."))
        assertTrue(exists("1 pt ≈ 1 h"))
        assertTrue(exists("1 pt is 1 h until 5 finished tasks have effort and time: 0 so far."))
        action("By epic").performClick()
        waitForText("NO EPIC")
        assertTrue(exists("No finished tasks with effort and time."))
    }

    @Test
    fun aSimpleListAndTheInboxMenusHaveNoStats() {
        runBlocking { repository.createProject("Plain", ProjectType.SIMPLE_LIST) }
        show(switchTo = null)
        openMenu()
        assertFalse(popUpExists("Stats"))
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        compose.onNodeWithText("Inbox ▾").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Plain").performClick()
        waitForText("Plain ▾")
        openMenu()
        assertFalse(popUpExists("Stats"))
    }

    @Test
    fun theMonthIsTheOneInThePhonesZone() {
        // 03:00 UTC on Dec 1 is still Nov 30 evening in Mexico City; 07:00 UTC is Dec 1, 01:00 there.
        reopenIn(ZoneId.of("America/Mexico_City"))
        finish("Late November", effort = 3, minutes = 180, at = "2026-12-01T03:00:00Z")
        finish("Early December", effort = 2, minutes = 120, at = "2026-12-01T07:00:00Z")
        show()
        openStats()
        waitForText("Early December")
        assertFalse(exists("Late November"))
        assertTrue(exists("2 pts"))
        action("By epic").performClick()
        waitForText("Late November")
        assertTrue(exists("Early December"))
        assertTrue(exists("5 pts"))
    }

    @Test
    fun openingAndTurningStatsWritesNothing() {
        seedDesign()
        show()
        val before = tasks()
        val writes = store.writes
        openStats()
        action("By epic").performClick()
        waitForText("NO EPIC")
        swipePage(forward = true)
        action("This month").performClick()
        waitForText("18 pts")
        action("Back").performClick()
        waitForText("Work ▾")
        assertEquals(before, tasks())
        assertEquals(writes, store.writes)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun theTabAndThePageSurviveRecreation() {
        (1..20).forEach { finish("Row $it", effort = 2, minutes = 60, at = "2026-11-%02dT10:00:00Z".format(it)) }
        val restoration = StateRestorationTester(compose)
        show(restoration = restoration)
        openStats()
        action("By epic").performClick()
        waitForText("NO EPIC")
        waitForText("Row 20")
        swipePage(forward = true)
        waitForGone("NO EPIC")
        // The rows of the page turned to: the second one, which the first did not show.
        val shown = (1..20).map { "Row $it" }.filter(::exists)
        assertTrue("$shown", shown.isNotEmpty() && "Row 20" !in shown)
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        waitForText(shown.first())
        assertTrue(statsShown())
        assertEquals(shown, (1..20).map { "Row $it" }.filter(::exists))
        assertFalse(exists("NO EPIC"))
        // By epic still: This month (December) lists none of them.
        assertFalse(exists("No finished tasks with effort and time this month."))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun atTheBiggestTextSizeLongNamesKeepTheNumbersInViewAndEveryRowIsOnSomePage() {
        val longName = "Platform rebuild with a very long project name that cannot fit one line of the crumb"
        val project = runBlocking { repository.createProject(longName, ProjectType.DEVELOPMENT)!! }
        work = project
        val longTask = "A very long task name that goes on and on and on and would push the numbers off the screen"
        val fillers = (1..13).map { "Filler $it $longTask" }
        fillers.forEachIndexed { index, text ->
            val at = Instant.parse("2026-12-01T00:00:00Z").plus(Duration.ofHours(index * 5L)).toString()
            finish(text, effort = 2, minutes = 60, at = at)
        }
        finish("Big $longTask", effort = 8, minutes = 780, at = "2026-12-09T10:00:00Z")
        show(size = TextSize.XL, switchTo = longName)
        openStats()
        waitForText("Your rate")
        val min = with(compose.density) { 48.dp.toPx() }
        listOf("This month", "By epic", "Back").forEach { label ->
            val bounds = action(label).fetchSemanticsNode().boundsInRoot
            assertTrue("$label is ${bounds.width} x ${bounds.height} px wide", bounds.width >= min - 1f && bounds.height >= min - 1f)
        }
        // The numbers stay fully on screen, left of the page dots' strip.
        waitForText("8 → 13")
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val value = compose.onNodeWithText("8 → 13").fetchSemanticsNode().boundsInRoot
        assertTrue("left ${value.left}", value.left >= 0f)
        assertTrue("right ${value.right} of ${screen.right - min}", value.right <= screen.right - min + 1f)
        // More than one page: the oldest row is not on the first one, and swiping reaches every row.
        assertFalse(exists(fillers.first()))
        fillers.forEach { reach(it) }
    }
}
