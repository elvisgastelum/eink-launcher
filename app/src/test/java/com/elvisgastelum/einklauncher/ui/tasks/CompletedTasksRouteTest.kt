package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.AutoClear
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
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
class CompletedTasksRouteTest {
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
    private var valueStyle = TextStyle.Default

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
                valueStyle = EInkTheme.typography.value
                PopUpHost {
                    TasksRoute(repository, onClose = {}, locale = locale, zone = zone)
                }
            }
        }
        waitForText("Tasks")
        enterTouchMode()
    }

    /**
     * Robolectric starts the window outside touch mode, where Android gives the focus straight back to the field after
     * it is cleared; a phone is in touch mode once the screen is touched. Compose test input does not pass through the
     * window root, so touch mode is entered directly.
     */
    private fun enterTouchMode() = compose.runOnUiThread {
        val root: Any = compose.activity.window.decorView.parent
        root.javaClass.getDeclaredMethod("ensureTouchModeLocally", Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .invoke(root, true)
    }

    private fun waitForText(text: String) =
        compose.waitUntil(timeoutMillis = 5_000) { exists(text) }

    private fun waitForGone(text: String) =
        compose.waitUntil(timeoutMillis = 5_000) { !exists(text) }

    private fun waitForTag(tag: String) =
        compose.waitUntil(timeoutMillis = 5_000) { tagExists(tag) }

    private fun exists(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun tagExists(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun stored() = runBlocking { repository.tasks.first() }

    private fun autoClear() = runBlocking { repository.autoClear.first() }

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun type(text: String) = compose.onNodeWithTag(TASK_FIELD_TAG).performTextInput(text)

    private fun seed(text: String, priority: TaskPriority = TaskPriority.MEDIUM, due: LocalDate? = null): Long = runBlocking {
        val id = repository.add(text, due)!!
        if (priority != TaskPriority.MEDIUM) repository.setPriority(id, priority)
        id
    }

    /** Seeds a task and marks it done at the current clock time. */
    private fun done(text: String, priority: TaskPriority = TaskPriority.MEDIUM, due: LocalDate? = null): Long {
        val id = seed(text, priority, due)
        runBlocking { repository.setDone(id, true) }
        return id
    }

    /** Opens the Completed page from the Tasks bar and waits for it. */
    private fun openCompleted() {
        compose.onNodeWithTag(COMPLETED_BAR_TAG).performClick()
        waitForTag(COMPLETED_SCREEN_TAG)
    }

    private fun clearList() = compose.onNode(hasText("Clear list") and hasClickAction())

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun popUpAction(label: String) = compose.onNode(inPopUp(label) and hasClickAction())

    private fun popUpOpen() = compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun row(text: String) = compose.onNode(hasTestTag(TASK_ROW_TAG) and hasText(text))

    private fun longPress(text: String) {
        row(text).performTouchInput { longClick() }
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
    }

    /** Long-presses the row showing [text] and picks [item] from its menu. */
    private fun menu(text: String, item: String) {
        longPress(text)
        popUpAction(item).performClick()
    }

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun field() = compose.onNodeWithTag(TASK_FIELD_TAG)

    /** Marks 30 tasks done, "Done 01" the newest, so the Completed page has more than one page. */
    private fun doneMany() {
        for (n in 1..30) {
            clock.now = start.minusSeconds(n.toLong())
            done("Done %02d".format(n))
        }
        clock.now = start
    }

    /** Swipes the Completed page to its next page and waits until its first task has left the screen. */
    private fun nextCompletedPage() {
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
        }
        waitForGone("Done 01")
    }

    /** The text of the top-most task row on screen. */
    private fun topRowText(): String = compose.onAllNodesWithTag(TASK_ROW_TAG).fetchSemanticsNodes()
        .minBy { it.boundsInRoot.top }.config[SemanticsProperties.Text].first().text

    /** Starts an edit from the Completed page, opens the page again from the bar and leaves it with [leave]. */
    private fun leaveTheCompletedPageDuringAnEditThenSave(leave: () -> Unit) {
        done("Water the plants")
        show()
        openCompleted()
        waitForText("Water the plants")
        menu("Water the plants", "Edit")
        waitForTag(TASKS_SCREEN_TAG)
        // The edit keeps its text but the bar only shows once the field has lost the focus.
        compose.runOnUiThread { compose.activity.window.decorView.clearFocus() }
        compose.waitUntil(timeoutMillis = 5_000) { tagExists(COMPLETED_BAR_TAG) }
        openCompleted()
        leave()
        waitForTag(TASKS_SCREEN_TAG)
        field().assert(hasText("Water the plants"))
        field().performTextReplacement("Water the ferns")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().text == "Water the ferns" }
        compose.waitForIdle()
        assertTrue("stays on Tasks", tagExists(TASKS_SCREEN_TAG))
        assertTrue("does not reopen Completed", !tagExists(COMPLETED_SCREEN_TAG))
    }

    @Test
    fun listsDoneTasksNewestFirstWithWhenEachWasDone() {
        clock.now = start.minus(Duration.ofDays(1))
        done("Water the plants")
        clock.now = start
        done("Send invoice")
        show()
        openCompleted()
        waitForText("Send invoice")
        val tops = listOf("Send invoice", "Water the plants").map { row(it).getUnclippedBoundsInRoot().top }
        assertTrue("newest first", tops[0] < tops[1])
        row("Send invoice").assert(hasText("Done today", substring = true))
        row("Water the plants").assert(hasText("Done yesterday", substring = true))
    }

    @Test
    fun theCompletedTaskMenuActionsUseTheSemiBoldValueStyle() {
        done("Water the plants")
        show()
        openCompleted()
        waitForText("Water the plants")
        longPress("Water the plants")
        for (item in listOf("Restore", "Edit", "Delete")) {
            val node = compose.onNode(inPopUp(item), useUnmergedTree = true).fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val style = results.single().layoutInput.style
            assertEquals(item, FontWeight.SemiBold, style.fontWeight)
            assertEquals(item, valueStyle.fontSize, style.fontSize)
        }
    }

    @Test
    fun longPressOffersRestoreEditAndDeleteAndCancelChangesNothing() {
        done("Water the plants")
        show()
        openCompleted()
        waitForText("Water the plants")
        val snapshot = stored()
        longPress("Water the plants")
        compose.onNode(inPopUp("Water the plants"), useUnmergedTree = true).assertExists()
        val tops = listOf("Restore", "Edit", "Delete", "Cancel")
            .map { compose.onNode(inPopUp(it), useUnmergedTree = true).getUnclippedBoundsInRoot().top }
        assertEquals("Restore, Edit, Delete and Cancel from top to bottom", tops.sorted(), tops)
        for (absent in listOf("Move", "Set date", "Priority")) {
            val nodes = compose.onAllNodes(inPopUp(absent), useUnmergedTree = true).fetchSemanticsNodes()
            assertTrue("$absent is not offered", nodes.isEmpty())
        }
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(snapshot, stored())
    }

    @Test
    fun restoreSendsTheTaskBackWithItsDateAndPriority() {
        seed("Buy milk")
        val id = done("Renew passport", TaskPriority.HIGH, LocalDate.of(2026, 12, 12))
        show()
        openCompleted()
        // High tasks keep their "! " mark on the Completed page too.
        waitForText("! Renew passport")
        menu("! Renew passport", "Restore")
        compose.waitUntil(timeoutMillis = 5_000) { !stored().single { it.id == id }.isDone }
        val restored = stored().single { it.id == id }
        assertEquals(TaskPriority.HIGH, restored.priority)
        assertEquals(LocalDate.of(2026, 12, 12), restored.dueDate)
        assertEquals("Renew passport", restored.text)
        assertTrue(tagExists(COMPLETED_SCREEN_TAG))
        waitForGone("! Renew passport")
        pressBack()
        waitForTag(TASKS_SCREEN_TAG)
        waitForText("! Renew passport")
        val first = compose.onAllNodesWithTag(TASK_ROW_TAG).fetchSemanticsNodes().minBy { it.boundsInRoot.top }
        assertTrue("High task is top-most", hasText("! Renew passport").matches(first))
    }

    @Test
    fun editFromCompletedSavesTheTextKeepsItDoneAndReturnsToCompleted() {
        val id = done("Water the plants")
        val doneAt = stored().single().doneAt
        show()
        waitForText("Completed · 1")
        type("Half written")
        pressBack()
        openCompleted()
        waitForText("Water the plants")
        menu("Water the plants", "Edit")
        waitForTag(TASKS_SCREEN_TAG)
        field().assert(hasText("Water the plants"))
        action("Save").assertExists()
        field().performTextReplacement("Water the ferns")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().singleOrNull()?.text == "Water the ferns" }
        val edited = stored().single()
        assertTrue(edited.isDone)
        assertEquals(doneAt, edited.doneAt)
        assertEquals(id, edited.id)
        waitForTag(COMPLETED_SCREEN_TAG)
        waitForText("Water the ferns")
        pressBack()
        waitForTag(TASKS_SCREEN_TAG)
        field().assert(hasText("Half written"))
    }

    @Test
    fun backDuringAnEditFromCompletedReturnsToCompletedWithoutChanges() {
        done("Water the plants")
        show()
        openCompleted()
        waitForText("Water the plants")
        val snapshot = stored()
        menu("Water the plants", "Edit")
        waitForTag(TASKS_SCREEN_TAG)
        pressBack()
        waitForTag(COMPLETED_SCREEN_TAG)
        assertEquals(snapshot, stored())
        assertTrue(compose.onAllNodesWithTag(TASK_FIELD_TAG).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun deleteAsksFirstAndOnlyTheConfirmedDeleteRemovesTheTask() {
        seed("Buy milk")
        done("Send invoice")
        done("Water the plants")
        show()
        openCompleted()
        waitForText("Water the plants")
        val snapshot = stored()
        menu("Water the plants", "Delete")
        compose.onNode(inPopUp("Delete this task?")).assertExists()
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(snapshot, stored())
        menu("Water the plants", "Delete")
        popUpAction("Delete").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().none { it.text == "Water the plants" } }
        assertEquals(snapshot.filter { it.text != "Water the plants" }, stored())
        waitForGone("Water the plants")
    }

    @Test
    fun autoClearIsOffWithSevenDaysPresetAndTheBoxTurnsItOnAndOff() {
        clock.now = start.minus(Duration.ofDays(10))
        done("Old task")
        clock.now = start.minus(Duration.ofDays(1))
        done("Young task")
        clock.now = start
        seed("Open task")
        show()
        openCompleted()
        waitForText("Old task")
        assertEquals(AutoClear(), autoClear())
        compose.onNodeWithTag(AUTO_CLEAR_DELAY_TAG).assert(hasText("Auto clear after 7 days"))
        compose.onNodeWithTag(AUTO_CLEAR_BOX_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        compose.onNodeWithTag(AUTO_CLEAR_BOX_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { autoClear() == AutoClear(true, AutoClearDelay.SEVEN_DAYS) }
        compose.onNodeWithTag(AUTO_CLEAR_BOX_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        assertTrue(!popUpOpen())
        // Ticking clears at once the done tasks older than the delay; newer done tasks and open tasks stay.
        waitForGone("Old task")
        compose.onNodeWithText("Young task").assertExists()
        assertEquals(setOf("Young task", "Open task"), stored().map { it.text }.toSet())
        // Unticking deletes nothing, even a done task that has since expired.
        clock.now = start.plus(Duration.ofDays(10))
        compose.onNodeWithTag(AUTO_CLEAR_BOX_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { autoClear() == AutoClear(false, AutoClearDelay.SEVEN_DAYS) }
        compose.onNodeWithTag(AUTO_CLEAR_BOX_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        assertEquals(setOf("Young task", "Open task"), stored().map { it.text }.toSet())
        compose.onNodeWithText("Young task").assertExists()
    }

    @Test
    fun pickingADelayClearsTheDoneTasksOlderThanItAtOnce() {
        clock.now = start.minus(Duration.ofDays(3))
        done("Three days ago")
        clock.now = start.minus(Duration.ofHours(12))
        done("This morning")
        clock.now = start
        seed("Open task")
        show()
        openCompleted()
        waitForText("Three days ago")
        compose.onNodeWithTag(AUTO_CLEAR_DELAY_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("2 days").performClick()
        waitForGone("Three days ago")
        compose.onNodeWithText("This morning").assertExists()
        assertEquals(setOf("This morning", "Open task"), stored().map { it.text }.toSet())
        assertEquals(AutoClear(true, AutoClearDelay.TWO_DAYS), autoClear())
    }

    @Test
    fun tappingTheTextOpensTheDelayPopUpAndPickingADelayTurnsAutoClearOn() {
        done("Water the plants")
        show()
        openCompleted()
        compose.onNodeWithTag(AUTO_CLEAR_DELAY_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        compose.onNode(inPopUp("CLEAR COMPLETED TASKS AFTER")).assertExists()
        val tops = listOf("1 day", "2 days", "5 days", "7 days")
            .map { popUpAction(it).getUnclippedBoundsInRoot().top }
        assertEquals("1, 2, 5 and 7 days from top to bottom", tops.sorted(), tops)
        popUpAction("7 days").assertIsSelected()
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(AutoClear(), autoClear())
        compose.onNodeWithTag(AUTO_CLEAR_DELAY_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("2 days").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { autoClear() == AutoClear(true, AutoClearDelay.TWO_DAYS) }
        compose.onNodeWithTag(AUTO_CLEAR_DELAY_TAG).assert(hasText("Auto clear after 2 days"))
        compose.onNodeWithTag(AUTO_CLEAR_BOX_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        compose.onNodeWithTag(AUTO_CLEAR_DELAY_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("2 days").assertIsSelected()
        popUpAction("1 day").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { autoClear().delay == AutoClearDelay.ONE_DAY }
        compose.onNodeWithTag(AUTO_CLEAR_DELAY_TAG).assert(hasText("Auto clear after 1 day"))
    }

    @Test
    fun clearListAsksFirstAndOnlyTheConfirmedClearDeletesEveryDoneTask() {
        seed("Buy milk")
        done("Send invoice")
        done("Water the plants")
        show()
        openCompleted()
        waitForText("Water the plants")
        val snapshot = stored()
        clearList()
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
            .assertIsEnabled()
            .performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        compose.onNode(inPopUp("Clear 2 completed tasks?")).assertExists()
        compose.onNode(inPopUp("They are deleted from the phone.")).assertExists()
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(snapshot, stored())
        clearList().performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Clear").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().none { it.isDone } }
        assertEquals(snapshot.filter { !it.isDone }, stored())
        assertTrue(compose.onAllNodesWithTag(TASK_ROW_TAG).fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Clear list").assertIsNotEnabled()
    }

    @Test
    fun clearListNamesASingleTaskInTheSingular() {
        done("Water the plants")
        show()
        openCompleted()
        waitForText("Water the plants")
        clearList().performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        compose.onNode(inPopUp("Clear 1 completed task?")).assertExists()
        compose.onNode(inPopUp("It is deleted from the phone.")).assertExists()
    }

    @Test
    fun clearListIsDisabledWithNoCompletedTasks() {
        seed("Buy milk")
        show()
        openCompleted()
        compose.onNodeWithText("Clear list").assertIsNotEnabled()
        compose.onNodeWithText("Clear list").performTouchInput { click() }
        compose.waitForIdle()
        assertTrue(!popUpOpen())
    }

    @Test
    fun anEditFromCompletedStaysOnTasksOnceTheCompletedPageWasLeftByItsBack() =
        leaveTheCompletedPageDuringAnEditThenSave { action("Back").performClick() }

    @Test
    fun anEditFromCompletedStaysOnTasksOnceTheCompletedPageWasLeftBySystemBack() =
        leaveTheCompletedPageDuringAnEditThenSave { pressBack() }

    @Test
    fun anEditFromALaterPageReturnsToThatPage() {
        doneMany()
        show()
        openCompleted()
        waitForText("Done 01")
        nextCompletedPage()
        val shown = topRowText()
        menu(shown, "Edit")
        waitForTag(TASKS_SCREEN_TAG)
        pressBack()
        waitForTag(COMPLETED_SCREEN_TAG)
        waitForText(shown)
        assertTrue("still on the later page", !exists("Done 01"))
    }

    @Test
    fun reopeningTheCompletedPageStartsOnItsFirstPage() {
        doneMany()
        show()
        openCompleted()
        waitForText("Done 01")
        nextCompletedPage()
        action("Back").performClick()
        waitForTag(TASKS_SCREEN_TAG)
        openCompleted()
        waitForText("Done 01")
    }
}
