package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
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
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TasksRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val start = Instant.parse("2026-12-10T10:00:00Z")
    private val clock = TestClock(start)
    private val zone: ZoneId = ZoneOffset.UTC
    private val locale = Locale.US
    private val job = Job()
    private lateinit var repository: TasksRepository
    private var closes = 0
    private var visible by mutableStateOf(true)

    @Before
    fun setUp() {
        val store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb"))
        repository = TasksRepository(store, clock, { zone }, { locale })
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun show() {
        compose.setContent {
            EInkTheme {
                if (visible) {
                    TasksRoute(repository, onClose = { closes++ }, locale = locale, zone = zone)
                }
            }
        }
        waitForText("Tasks")
    }

    private fun waitForText(text: String) =
        compose.waitUntil(timeoutMillis = 5_000) { exists(text) }

    private fun waitForGone(text: String) =
        compose.waitUntil(timeoutMillis = 5_000) { !exists(text) }

    private fun exists(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun stored() = runBlocking { repository.tasks.first() }

    private fun tab(label: String) =
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun type(text: String) = compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput(text)

    private fun seed(text: String, priority: TaskPriority = TaskPriority.MEDIUM, due: LocalDate? = null): Long = runBlocking {
        val id = repository.add(text, due)!!
        if (priority != TaskPriority.MEDIUM) repository.setPriority(id, priority)
        id
    }

    @Test
    fun opensWithTitleCloseTabsAndDisabledMainAdd() {
        show()
        compose.onNodeWithText("Tasks").assertExists()
        compose.onNodeWithText("Add a task").assertExists()
        tab("All").assertIsSelected()
        tab("Today").assertIsNotSelected()
        tab("This week").assertIsNotSelected()
        action("Add").assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        action("Close").performClick()
        assertEquals(1, closes)
    }

    @Test
    fun addIsEnabledOnlyForNonBlankText() {
        show()
        action("Add").assertIsNotEnabled()
        type("   ")
        action("Add").assertIsNotEnabled()
        compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput("x")
        action("Add").assertIsEnabled()
    }

    @Test
    fun addAndKeyboardDoneAddUndatedTasksAndClearTheField() {
        show()
        type("Buy milk")
        action("Add").assertIsEnabled().performClick()
        waitForText("Buy milk")
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertEquals("Buy milk", stored().single().text)
        assertNull(stored().single().dueDate)
        compose.onNodeWithText("Add a task").assertExists()
        type("Call mum")
        compose.onNodeWithTag(TASK_FIELD_TAG).performImeAction()
        waitForText("Call mum")
        assertEquals(listOf("Buy milk", "Call mum"), stored().map { it.text })
    }

    @Test
    fun todayAddsDatedTasksAndThisWeekAddsUndatedOnes() {
        show()
        tab("Today").performClick()
        type("Pay rent")
        action("Add").performClick()
        waitForText("Pay rent")
        assertEquals(LocalDate.of(2026, 12, 10), stored().single().dueDate)
        compose.onNodeWithText("Pay rent").assert(hasText("Today", substring = true))
        tab("This week").performClick()
        type("Water plants")
        action("Add").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 2 }
        assertNull(stored().first { it.text == "Water plants" }.dueDate)
    }

    @Test
    fun theTabIsRemembered() {
        show()
        tab("Today").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { runBlocking { repository.lastTab.first() } == TaskFilter.TODAY }
        tab("Today").assertIsSelected()
        visible = false
        compose.waitForIdle()
        visible = true
        waitForText("Tasks")
        tab("Today").assertIsSelected()
        tab("All").assertIsNotSelected()
    }

    @Test
    fun rowsShowPriorityAndDueLabelsAndAreUnchecked() {
        seed("Renew passport", TaskPriority.HIGH, LocalDate.of(2026, 12, 8))
        seed("File taxes", due = LocalDate.of(2026, 12, 18))
        show()
        waitForText("! Renew passport")
        compose.onNodeWithText("! Renew passport").assert(hasText("Overdue · Dec 8", substring = true))
        compose.onNodeWithText("File taxes").assert(hasText("Dec 18", substring = true))
        compose.onAllNodesWithTag(TASK_ROW_TAG).fetchSemanticsNodes().forEach {
            assertEquals(ToggleableState.Off, it.config[SemanticsProperties.ToggleableState])
        }
    }

    @Test
    fun tappingARowMarksItDone() {
        seed("Buy milk")
        show()
        waitForText("Buy milk")
        compose.onNodeWithText("Buy milk").performClick()
        waitForGone("Buy milk")
        assertNotNull(stored().single().doneAt)
        waitForText("Completed · 1")
    }

    @Test
    fun completedPageListsRestoresAndGoesBack() {
        seed("Buy milk")
        runBlocking { repository.setDone(stored().single().id, true) }
        show()
        waitForText("Completed · 1")
        compose.onNodeWithTag(COMPLETED_BAR_TAG).performClick()
        waitForText("Completed")
        compose.onNodeWithTag(COMPLETED_SCREEN_TAG).assertExists()
        action("Back").assertExists()
        waitForText("Buy milk")
        compose.onNodeWithText("Buy milk").assert(hasText("Done today", substring = true))
        compose.onNodeWithTag(TASK_ROW_TAG).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On),
        )
        compose.onNodeWithText("Buy milk").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !stored().single().isDone }
        action("Back").performClick()
        waitForText("Tasks")
        waitForText("Buy milk")
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertExists()
    }

    @Test
    fun unsentTextSurvivesOpeningAndClosingTheCompletedPage() {
        show()
        waitForText("Completed · 0")
        type("Half written")
        compose.onNodeWithTag(COMPLETED_BAR_TAG).performClick()
        waitForText("Back")
        action("Back").performClick()
        waitForText("Tasks")
        compose.onNodeWithTag(TASK_FIELD_TAG).assert(hasText("Half written"))
        action("Add").assertIsEnabled()
    }

    @Test
    fun systemBackLeavesTheCompletedPage() {
        show()
        waitForText("Completed · 0")
        compose.onNodeWithTag(COMPLETED_BAR_TAG).performClick()
        waitForText("Back")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        waitForText("Tasks")
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertExists()
        assertEquals(0, closes)
    }

    @Test
    fun emptyTabShowsTheEmptyStateAndTheBarStays() {
        val id = seed("Buy milk")
        runBlocking { repository.setDone(id, true) }
        seed("Old report")
        runBlocking { repository.setDueDate(stored().first { it.text == "Old report" }.id, LocalDate.of(2026, 12, 25)) }
        show()
        tab("Today").performClick()
        waitForText("Nothing to do.")
        compose.onNodeWithText("Type above to add a task.").assertExists()
        compose.onNodeWithText("Completed · 1").assertExists()
    }

    @Test
    fun manyTasksPageAndSwipeUpShowsALaterOne() {
        for (n in 1..30) seed("Task %02d".format(n))
        show()
        waitForText("Task 01")
        compose.onNodeWithTag("pageDots").assertExists()
        assertTrue(!exists("Task 30"))
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
        }
        waitForGone("Task 01")
        assertTrue(compose.onAllNodesWithTag(TASK_ROW_TAG).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun autoClearRunsWhenTasksOpens() {
        clock.now = start.minus(Duration.ofDays(3))
        val id = seed("Old task")
        runBlocking { repository.setDone(id, true) }
        clock.now = start
        runBlocking { repository.setAutoClearDelay(AutoClearDelay.ONE_DAY) }
        show()
        waitForText("Completed · 0")
        assertTrue(stored().isEmpty())
    }
}
