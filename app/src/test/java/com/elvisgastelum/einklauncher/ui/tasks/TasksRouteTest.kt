package com.elvisgastelum.einklauncher.ui.tasks

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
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
    private var locale: Locale = Locale.US
    private val job = Job()
    private lateinit var repository: TasksRepository
    private var closes = 0
    private var callerBacks = 0
    private var doubleTaps = 0
    private var visible by mutableStateOf(true)
    private var contentColour = Color.Unspecified
    private var greyColour = Color.Unspecified
    private var keyboardHides = 0
    private val keyboard = object : SoftwareKeyboardController {
        override fun show() {}

        override fun hide() {
            keyboardHides++
        }
    }

    @Before
    fun setUp() {
        val store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb"))
        repository = TasksRepository(store, clock, { zone }, { locale })
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    /** Shows the route in touch mode, as on a phone after a tap, unless [touch] is false (a hardware keyboard or D-pad). */
    private fun show(touch: Boolean = true) {
        compose.setContent {
            EInkTheme {
                contentColour = EInkTheme.colors.content
                greyColour = EInkTheme.colors.divider
                // Back on the Tasks list is left to the caller, as the app shell does; registered first, so it loses
                // to every handler the route and its pop-ups add.
                BackHandler { callerBacks++ }
                PopUpHost {
                    if (visible) {
                        ProvideLauncherGestures(
                            LauncherGestureActions(
                                onDoubleTap = { doubleTaps++ },
                            ),
                        ) {
                            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                                TasksRoute(repository, onClose = { closes++ }, locale = locale, zone = zone)
                            }
                        }
                    }
                }
            }
        }
        waitForText("Inbox ▾")
        if (touch) enterTouchMode()
    }

    /**
     * Robolectric starts the window outside touch mode, where Android gives the focus straight back to the field after
     * it is cleared; a phone is in touch mode once the screen is touched. Compose test input does not pass through the
     * window root, so touch mode is entered directly.
     */
    private fun enterTouchMode(on: Boolean = true) = compose.runOnUiThread {
        val root: Any = compose.activity.window.decorView.parent
        root.javaClass.getDeclaredMethod("ensureTouchModeLocally", Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .invoke(root, on)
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

    private fun pressBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun seed(text: String, priority: TaskPriority = TaskPriority.MEDIUM, due: LocalDate? = null): Long = runBlocking {
        val id = repository.add(text, due)!!
        if (priority != TaskPriority.MEDIUM) repository.setPriority(id, priority)
        id
    }

    @Test
    fun opensWithTitleCloseTabsAndDisabledMainAdd() {
        show()
        compose.onNodeWithText("Inbox ▾").assertExists()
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
    fun todayAddsTodaysDateAndThisWeekAddsTheWeeksLastDay() {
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
        assertEquals(LocalDate.of(2026, 12, 12), stored().first { it.text == "Water plants" }.dueDate)
        waitForText("Water plants")
        tab("This week").assertIsSelected()
        tab("Today").performClick()
        waitForGone("Water plants")
        assertTrue(exists("Pay rent"))
    }

    @Test
    fun thisWeekAddWithAMondayFirstLocaleIsDueOnSunday() {
        locale = Locale.UK
        show()
        tab("This week").performClick()
        type("Water plants")
        action("Add").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertEquals(LocalDate.of(2026, 12, 13), stored().single().dueDate)
    }

    @Test
    fun aThisWeekAddShowsOnTodayOnlyOnTheWeeksLastDay() {
        clock.now = Instant.parse("2026-12-12T10:00:00Z")
        show()
        tab("This week").performClick()
        type("Water plants")
        action("Add").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertEquals(LocalDate.of(2026, 12, 12), stored().single().dueDate)
        tab("Today").performClick()
        waitForText("Water plants")
    }

    // Not a tap: a tap in touch mode starts the text magnifier, which Robolectric cannot draw or dismiss.
    private fun focusField() = compose.onNodeWithTag(TASK_FIELD_TAG).performSemanticsAction(SemanticsActions.RequestFocus)

    private fun tabsExist() = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        .fetchSemanticsNodes().isNotEmpty()

    private fun barExists() = compose.onAllNodesWithTag(COMPLETED_BAR_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun assertAdding() {
        compose.waitUntil(timeoutMillis = 5_000) { !tabsExist() && !exists("Close") && !barExists() }
        compose.onNodeWithTag(TASK_FIELD_TAG).assertIsFocused()
    }

    private fun assertNotAdding() {
        compose.waitUntil(timeoutMillis = 5_000) { tabsExist() && exists("Close") && barExists() }
        compose.onNodeWithTag(TASK_FIELD_TAG).assertIsNotFocused()
    }

    @Test
    fun addingHidesTheTabsCloseAndTheCompletedBarUntilAddingEnds() {
        show()
        assertTrue(tabsExist() && exists("Close") && barExists())
        focusField()
        assertAdding()
        type("Buy milk")
        action("Add").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertNotAdding()
        focusField()
        assertAdding()
        type("Half")
        pressBack()
        assertNotAdding()
        compose.onNodeWithTag(TASK_FIELD_TAG).assert(hasText("Half"))
        assertEquals(0, closes)
        focusField()
        assertAdding()
        compose.onNodeWithTag(TASK_FIELD_TAG).performImeAction()
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 2 }
        assertNotAdding()
        assertEquals("Buy milk", stored().first().text)
        assertEquals("Half", stored().last().text)
    }

    @Test
    fun outsideTouchModeNothingHidesAndBackIsLeftToTheCaller() {
        show(touch = false)
        focusField()
        compose.onNodeWithTag(TASK_FIELD_TAG).assertIsFocused()
        assertTrue(tabsExist() && exists("Close") && barExists())
        type("Buy milk")
        action("Add").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertTrue(tabsExist() && exists("Close") && barExists())
        pressBack()
        compose.waitUntil(timeoutMillis = 5_000) { callerBacks == 1 }
        assertTrue(tabsExist() && exists("Close") && barExists())
    }

    @Test
    fun switchingBetweenKeysAndTouchWhileTheFieldHasTheFocusLeavesTheLayoutAsItIs() {
        show(touch = false)
        focusField()
        compose.onNodeWithTag(TASK_FIELD_TAG).assertIsFocused()
        enterTouchMode()
        compose.waitForIdle()
        assertTrue("focus taken with keys: nothing hides on a later tap", tabsExist() && exists("Close") && barExists())
        pressBack()
        compose.waitUntil(timeoutMillis = 5_000) { callerBacks == 1 }
    }

    @Test
    fun usingKeysWhileAddingKeepsAddingModeUntilItEnds() {
        show()
        focusField()
        assertAdding()
        enterTouchMode(on = false)
        compose.waitForIdle()
        assertAdding()
        pressBack()
        // Outside touch mode Android hands the focus straight back to the field, which then counts as not adding.
        compose.waitUntil(timeoutMillis = 5_000) { tabsExist() && exists("Close") && barExists() }
        assertEquals(0, callerBacks)
    }

    private fun fieldText() =
        compose.onNodeWithTag(TASK_FIELD_TAG).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    /**
     * Presses [key] on a hardware keyboard. On a phone such a key first takes the window out of touch mode, unless the
     * key comes with [keepTouchMode] (as one the on-screen keyboard passes on does); Compose test input does not pass
     * through the window root, so that step is done here.
     */
    @OptIn(ExperimentalTestApi::class)
    private fun pressHardwareKey(key: Key, keepTouchMode: Boolean = false) {
        if (!keepTouchMode) enterTouchMode(on = false)
        compose.onNodeWithTag(TASK_FIELD_TAG).performKeyInput { pressKey(key) }
    }

    @Test
    fun aHardwareEnterWhileAddingAddsTheTaskAndEndsAddingLikeTheKeyboardsDoneKey() {
        show()
        focusField()
        assertAdding()
        type("Buy milk")
        pressHardwareKey(Key.Enter)
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertEquals("Buy milk", stored().single().text)
        assertNotAdding()
        assertEquals("", fieldText())
        compose.onNodeWithText("Add a task").assertExists()
        assertTrue("the on-screen keyboard is asked to close", keyboardHides > 0)
    }

    @Test
    fun aNumberPadEnterThatKeepsTouchModeAddsTheTaskAndEndsAddingToo() {
        show()
        focusField()
        assertAdding()
        type("Buy milk")
        pressHardwareKey(Key.NumPadEnter, keepTouchMode = true)
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertEquals("Buy milk", stored().single().text)
        assertNotAdding()
        assertEquals("", fieldText())
        assertTrue("the on-screen keyboard is asked to close", keyboardHides > 0)
    }

    @Test
    fun aHardwareEnterOnAnEmptyFieldDoesNothingAndLeavesTheKeyboardUp() {
        show()
        focusField()
        assertAdding()
        pressHardwareKey(Key.Enter)
        compose.waitForIdle()
        assertAdding()
        assertEquals("", fieldText())
        assertTrue(stored().isEmpty())
        assertEquals(0, keyboardHides)
    }

    @Test
    fun aHardwareEnterSavesAnEditAndEndsIt() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        menu("Buy coffee filters", "Edit")
        assertAdding()
        field().performTextReplacement("Buy paper filters")
        pressHardwareKey(Key.Enter)
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().text == "Buy paper filters" }
        waitForText("Add")
        assertNotAdding()
        assertEquals("", fieldText())
        assertTrue("the on-screen keyboard is asked to close", keyboardHides > 0)
    }

    @Test
    fun aHardwareEnterOutsideTouchModeAddsTheTaskAndLeavesTheFieldReadyLikeDone() {
        show(touch = false)
        focusField()
        compose.onNodeWithTag(TASK_FIELD_TAG).assertIsFocused()
        type("Buy milk")
        pressHardwareKey(Key.Enter)
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertEquals("Buy milk", stored().single().text)
        assertEquals("", fieldText())
        assertTrue(tabsExist() && exists("Close") && barExists())
        // As after Done outside touch mode, Android hands the focus straight back, so the next task can be typed.
        compose.onNodeWithTag(TASK_FIELD_TAG).assertIsFocused()
    }

    @Test
    fun theKeyboardsDoneKeyStillAddsTheTaskAndEndsAddingAsBefore() {
        show()
        focusField()
        assertAdding()
        type("Buy milk")
        field().performImeAction()
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 1 }
        assertEquals("Buy milk", stored().single().text)
        assertNotAdding()
        assertEquals("", fieldText())
        // Done on an empty field still ends adding and adds nothing.
        focusField()
        assertAdding()
        field().performImeAction()
        assertNotAdding()
        assertEquals(1, stored().size)
    }

    /** Presses Back through the window, as the key arrives on a phone, so a focused node could take it first. */
    private fun pressBackKey() = compose.runOnUiThread {
        val decor = compose.activity.window.decorView
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            decor.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_BACK))
        }
    }

    @Test
    fun afterAHardwareEnterTheBackKeyStillGoesToTheCaller() {
        show()
        focusField()
        assertAdding()
        type("Buy milk")
        pressHardwareKey(Key.Enter)
        assertNotAdding()
        pressBackKey()
        compose.waitUntil(timeoutMillis = 5_000) { callerBacks == 1 }
    }

    @Test
    fun afterAHardwareEnterTheFieldTakesTheFocusAgainForTheNextTask() {
        show()
        focusField()
        assertAdding()
        type("Buy milk")
        pressHardwareKey(Key.Enter)
        assertNotAdding()
        // The next tap on the field puts the phone back in touch mode.
        enterTouchMode()
        focusField()
        assertAdding()
        type("Call mum")
        pressHardwareKey(Key.Enter)
        compose.waitUntil(timeoutMillis = 5_000) { stored().size == 2 }
        assertNotAdding()
        assertEquals(listOf("Buy milk", "Call mum"), stored().map { it.text })
    }

    @Test
    fun startingAnotherAddStopsFollowingTheLastNewTask() {
        for (n in 1..30) seed("Task %02d".format(n))
        show()
        waitForText("Task 01")
        type("Zebra")
        action("Add").performClick()
        waitForText("Zebra")
        // Back to the first page, which always starts with Task 01 however the rows split.
        repeat(10) {
            if (!exists("Task 01")) {
                compose.onNodeWithTag("pagedScreen").performTouchInput {
                    swipe(Offset(width / 2f, height * 0.3f), Offset(width / 2f, height * 0.7f), durationMillis = 200)
                }
                compose.waitForIdle()
            }
        }
        waitForText("Task 01")
        // Adding makes the list taller, so the rows split again; the list must not jump back to the new task's page.
        focusField()
        assertAdding()
        assertTrue(exists("Task 01") && !exists("Zebra"))
        pressBack()
        assertNotAdding()
        assertTrue(exists("Task 01") && !exists("Zebra"))
    }

    @Test
    fun addShowsThePageThatHoldsTheNewTask() {
        for (n in 1..30) seed("Task %02d".format(n))
        show()
        waitForText("Task 01")
        type("Zebra")
        action("Add").performClick()
        waitForText("Zebra")
        waitForGone("Task 01")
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
        waitForText("Inbox ▾")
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
        waitForText("Inbox ▾")
        waitForText("Buy milk")
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertExists()
    }

    @Test
    fun unsentTextSurvivesOpeningAndClosingTheCompletedPage() {
        show()
        waitForText("Completed · 0")
        type("Half written")
        pressBack()
        compose.onNodeWithTag(COMPLETED_BAR_TAG).performClick()
        waitForText("Back")
        action("Back").performClick()
        waitForText("Inbox ▾")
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
        waitForText("Inbox ▾")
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

    private fun swipeSideways(tag: String, rightToLeft: Boolean) {
        compose.onNodeWithTag(tag).performTouchInput {
            val (from, to) = if (rightToLeft) 0.8f to 0.2f else 0.2f to 0.8f
            swipe(Offset(width * from, height / 2f), Offset(width * to, height / 2f), durationMillis = 200)
        }
        compose.waitForIdle()
    }

    @Test
    fun rightToLeftSwipeOnTheListReturnsHome() {
        show()
        swipeSideways("pagedScreen", rightToLeft = true)
        compose.waitUntil(timeoutMillis = 5_000) { closes == 1 }
    }

    @Test
    fun leftToRightSwipeOnTheListIsBackAndLeavesTheCallerToHandleIt() {
        show()
        swipeSideways("pagedScreen", rightToLeft = false)
        compose.waitUntil(timeoutMillis = 5_000) { callerBacks == 1 }
        assertEquals(0, closes)
    }

    @Test
    fun leftToRightSwipeOnTheCompletedPageIsBackToTheList() {
        show()
        waitForText("Completed · 0")
        compose.onNodeWithTag(COMPLETED_BAR_TAG).performClick()
        waitForText("Back")
        swipeSideways(COMPLETED_SCREEN_TAG, rightToLeft = false)
        waitForGone("Back")
        compose.onNodeWithText("Add a task").assertExists()
        assertEquals(0, callerBacks)
        assertEquals(0, closes)
    }

    @Test
    fun rightToLeftSwipeOnTheCompletedPageReturnsHome() {
        show()
        waitForText("Completed · 0")
        compose.onNodeWithTag(COMPLETED_BAR_TAG).performClick()
        waitForText("Back")
        swipeSideways(COMPLETED_SCREEN_TAG, rightToLeft = true)
        compose.waitUntil(timeoutMillis = 5_000) { closes == 1 }
    }

    @Test
    fun rightToLeftSwipeOnTheDatePageReturnsHome() {
        seed("Pay rent")
        show()
        waitForText("Pay rent")
        menu("Pay rent", "Set date")
        popUpAction("Pick a date…").performClick()
        waitForText("December 2026")
        swipeSideways(TASK_DATE_PAGE_TAG, rightToLeft = true)
        compose.waitUntil(timeoutMillis = 5_000) { closes == 1 }
    }

    @Test
    fun swipeUpAndDownStillTurnPagesOnTheTasksList() {
        for (n in 1..30) seed("Task %02d".format(n))
        show()
        waitForText("Task 01")
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
        }
        waitForGone("Task 01")
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * 0.3f), Offset(width / 2f, height * 0.7f), durationMillis = 200)
        }
        waitForText("Task 01")
        assertEquals(0, closes)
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

    private fun field() = compose.onNodeWithTag(TASK_FIELD_TAG)

    private fun openTexts() = TaskRules.sortedOpen(stored()).map { it.text }

    private fun colourInPopUp(label: String): Color {
        val node = compose.onNode(inPopUp(label), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.style.color
    }

    @Test
    fun theMenuIsASheetAtTheBottomWithTheTaskAsTitleAndCancelLast() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        longPress("Buy coffee filters")
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        // The sheet dims the whole screen, as the app menu does.
        assertEquals(root, compose.onNode(hasTestTag(POP_UP_TAG)).getUnclippedBoundsInRoot())
        val tops = listOf("Buy coffee filters", "Edit", "Move", "Set date", "Priority", "Delete", "Cancel")
            .map { compose.onNode(inPopUp(it), useUnmergedTree = true).getUnclippedBoundsInRoot().top }
        assertEquals("title, items, then Cancel from top to bottom", tops.sorted(), tops)
        val cancel = compose.onNode(inPopUp("Cancel") and hasClickAction()).getUnclippedBoundsInRoot()
        val delete = compose.onNode(inPopUp("Delete") and hasClickAction()).getUnclippedBoundsInRoot()
        // Anchored at the bottom edge (only the panel's padding below Cancel), not centred.
        assertTrue(root.bottom - cancel.bottom <= 16.dp)
        // Cancel sits at the bottom right, the items on the left.
        assertTrue(cancel.right > delete.right)
    }

    @Test
    fun lowIsDrawnGreyInThePriorityChoice() {
        seed("Alpha")
        show()
        waitForText("Alpha")
        menu("Alpha", "Priority")
        compose.onNode(inPopUp("PRIORITY")).assertExists()
        assertEquals(greyColour, colourInPopUp("Low"))
        assertEquals(contentColour, colourInPopUp("Medium"))
        assertEquals(contentColour, colourInPopUp("! High"))
    }

    @Test
    fun editPutsTheCursorAtTheEndOfTheText() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        menu("Buy coffee filters", "Edit")
        field().assert(hasText("Buy coffee filters"))
        compose.waitForIdle()
        assertEquals(
            TextRange("Buy coffee filters".length),
            field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange],
        )
        field().performTextInput(" today")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().text == "Buy coffee filters today" }
    }

    private fun styleInPopUp(label: String): TextStyle {
        val node = compose.onNode(inPopUp(label), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.style
    }

    @Test
    fun theTaskMenuActionsUseTheMenuSizeInSemiBold() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        longPress("Buy coffee filters")
        for (item in listOf("Edit", "Move", "Set date", "Priority", "Delete")) {
            val style = styleInPopUp(item)
            assertEquals(item, FontWeight.SemiBold, style.fontWeight)
            assertEquals(item, 28.sp, style.fontSize)
            assertEquals(item, 36.sp, style.lineHeight)
        }
    }

    @Test
    fun longPressOpensTheMenuNamedAfterTheTask() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        longPress("Buy coffee filters")
        compose.onNode(inPopUp("Buy coffee filters")).assertExists()
        listOf("Edit", "Move", "Set date", "Priority", "Delete", "Cancel").forEach { popUpAction(it).assertExists() }
        popUpAction("Cancel").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(listOf("Buy coffee filters"), stored().map { it.text })
        assertNull(stored().single().doneAt)
    }

    @Test
    fun editPutsTheTextInTheFieldAndSaveChangesIt() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        menu("Buy coffee filters", "Edit")
        field().assert(hasText("Buy coffee filters"))
        assertTrue(!exists("Add"))
        action("Save").assertIsEnabled()
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        field().performTextReplacement("Buy paper filters")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().text == "Buy paper filters" }
        assertEquals(1, stored().size)
        waitForText("Add")
        compose.onNodeWithText("Add a task").assertExists()
    }

    @Test
    fun saveIsDisabledForBlankTextAndKeepsTheTask() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        menu("Buy coffee filters", "Edit")
        field().performTextReplacement("   ")
        action("Save").assertIsNotEnabled()
        field().performImeAction()
        assertEquals("Buy coffee filters", stored().single().text)
    }

    @Test
    fun editKeepsUnsentTextAndBackCancelsTheEdit() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        type("Call mum")
        menu("Buy coffee filters", "Edit")
        field().assert(hasText("Buy coffee filters"))
        pressBack()
        waitForText("Add")
        field().assert(hasText("Call mum"))
        assertEquals("Buy coffee filters", stored().single().text)
        assertEquals(0, closes)
    }

    @Test
    fun savingAnEditBringsBackTheUnsentText() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        type("Call mum")
        menu("Buy coffee filters", "Edit")
        field().performTextReplacement("Buy filters")
        action("Save").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().text == "Buy filters" }
        waitForText("Add")
        field().assert(hasText("Call mum"))
    }

    @Test
    fun deletingTheTaskBeingEditedEndsTheEdit() {
        seed("Buy coffee filters")
        show()
        waitForText("Buy coffee filters")
        type("Call mum")
        menu("Buy coffee filters", "Edit")
        menu("Buy coffee filters", "Delete")
        popUpAction("Delete").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().isEmpty() }
        waitForText("Add")
        field().assert(hasText("Call mum"))
    }

    @Test
    fun moveHidesTheFieldTabsAndBarAndMovesWithinThePriorityGroup() {
        seed("Call the bank", TaskPriority.HIGH)
        seed("Alpha")
        seed("Bravo")
        seed("Charlie")
        seed("Zulu", TaskPriority.LOW)
        show()
        waitForText("Bravo")
        menu("Bravo", "Move")
        waitForText("Moving \"Bravo\"")
        field().assertDoesNotExist()
        compose.onNodeWithTag(COMPLETED_BAR_TAG).assertDoesNotExist()
        assertTrue(!exists("All") && !exists("Close"))
        action("Done").assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))

        action("Up").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { openTexts() == listOf("Call the bank", "Bravo", "Alpha", "Charlie", "Zulu") }
        // First of the Medium group: Up stops at the High task.
        action("Up").assertIsNotEnabled()
        action("Down").performClick()
        action("Down").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { openTexts() == listOf("Call the bank", "Alpha", "Charlie", "Bravo", "Zulu") }
        // Last of the Medium group: Down stops at the Low task.
        action("Down").assertIsNotEnabled()

        action("Done").performClick()
        waitForGone("Moving \"Bravo\"")
        field().assertExists()
        compose.onNodeWithTag(COMPLETED_BAR_TAG).assertExists()
        action("Close").assertExists()
    }

    @Test
    fun theMovedTaskStaysInViewWhenTheMoveChangesHowManyRowsFit() {
        for (n in 1..30) seed("Task %02d".format(n))
        show()
        waitForText("Task 01")
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
        }
        waitForGone("Task 01")
        // The first row of page 2; the move frees the field, tabs and bar, so it may now fit on page 1.
        val first = compose.onAllNodesWithTag(TASK_ROW_TAG).fetchSemanticsNodes()
            .first().config[SemanticsProperties.Text].single().text
        menu(first, "Move")
        waitForText("Moving \"$first\"")
        row(first).assertExists()
    }

    @Test
    fun backEndsTheMoveAndRowsNeitherTickNorOpenTheMenu() {
        seed("Alpha")
        seed("Bravo")
        show()
        waitForText("Bravo")
        menu("Bravo", "Move")
        waitForText("Moving \"Bravo\"")
        compose.onNodeWithText("Alpha").performTouchInput { longClick() }
        compose.waitForIdle()
        assertTrue(!popUpOpen())
        pressBack()
        waitForGone("Moving \"Bravo\"")
        field().assertExists()
        assertEquals(0, closes)

        menu("Bravo", "Move")
        waitForText("Moving \"Bravo\"")
        compose.onNodeWithText("Alpha").performClick()
        waitForGone("Moving \"Bravo\"")
        assertTrue(stored().none { it.isDone })
    }

    @Test
    fun setDateUnderlinesTheCurrentChoiceAndSetsTheDate() {
        seed("Pay rent")
        show()
        waitForText("Pay rent")
        menu("Pay rent", "Set date")
        compose.onNode(inPopUp("DUE DATE")).assertExists()
        listOf("Today", "Tomorrow", "Next Monday", "Pick a date…", "No date").forEach { popUpAction(it).assertExists() }
        popUpAction("No date").assertIsSelected()
        popUpAction("Tomorrow").assertIsNotSelected().performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().dueDate == LocalDate.of(2026, 12, 11) }
        waitForText("Pay rent")
        compose.onNodeWithText("Pay rent").assert(hasText("Fri, Dec 11", substring = true))

        menu("Pay rent", "Set date")
        popUpAction("Tomorrow").assertIsSelected()
        popUpAction("Next Monday").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().dueDate == LocalDate.of(2026, 12, 14) }

        menu("Pay rent", "Set date")
        popUpAction("No date").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().dueDate == null }
    }

    @Test
    fun pickADateOpensTheMonthPageAndSetsTheChosenDay() {
        seed("Pay rent")
        show()
        waitForText("Pay rent")
        menu("Pay rent", "Set date")
        popUpAction("Pick a date…").performClick()
        waitForText("December 2026")
        compose.onNodeWithText("Due date").assertExists()
        // Without a date the page starts on today.
        action("Set Thu, Dec 10").assertExists()
        compose.onNodeWithText("12").performClick()
        action("Set Sat, Dec 12").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().dueDate == LocalDate.of(2026, 12, 12) }
        waitForText("Pay rent")
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertExists()
    }

    @Test
    fun theMonthPageBackKeepsTheDateAndClearRemovesIt() {
        seed("Pay rent", due = LocalDate.of(2026, 12, 18))
        show()
        waitForText("Pay rent")
        menu("Pay rent", "Set date")
        popUpAction("Pick a date…").assertIsSelected().performClick()
        waitForText("December 2026")
        action("Set Fri, Dec 18").assertExists()
        pressBack()
        waitForText("Pay rent")
        assertEquals(LocalDate.of(2026, 12, 18), stored().single().dueDate)

        menu("Pay rent", "Set date")
        popUpAction("Pick a date…").performClick()
        waitForText("December 2026")
        action("Back").performClick()
        waitForText("Pay rent")
        assertEquals(LocalDate.of(2026, 12, 18), stored().single().dueDate)

        menu("Pay rent", "Set date")
        popUpAction("Pick a date…").performClick()
        waitForText("December 2026")
        action("Clear").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().single().dueDate == null }
        waitForText("Pay rent")
    }

    @Test
    fun priorityUnderlinesTheCurrentOneAndSendsTheTaskToTheEndOfItsNewGroup() {
        seed("Alpha")
        seed("Bravo")
        seed("Call the bank", TaskPriority.HIGH)
        seed("Pay bills", TaskPriority.HIGH)
        show()
        waitForText("Alpha")
        menu("Alpha", "Priority")
        compose.onNode(inPopUp("PRIORITY")).assertExists()
        popUpAction("Medium").assertIsSelected()
        popUpAction("Low").assertIsNotSelected()
        popUpAction("! High").assertIsNotSelected().performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().first { it.text == "Alpha" }.priority == TaskPriority.HIGH }
        // At the end of the High group, after the tasks that were High already.
        assertEquals(listOf("Call the bank", "Pay bills", "Alpha", "Bravo"), openTexts())
        waitForText("! Alpha")

        menu("! Alpha", "Priority")
        popUpAction("! High").assertIsSelected()
        popUpAction("Low").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().first { it.text == "Alpha" }.priority == TaskPriority.LOW }
        assertEquals(listOf("Call the bank", "Pay bills", "Bravo", "Alpha"), openTexts())
    }

    @Test
    fun deleteAsksFirstAndCancelKeepsTheTask() {
        seed("Old task")
        seed("Keep me")
        show()
        waitForText("Old task")
        menu("Old task", "Delete")
        compose.onNode(inPopUp("Delete this task?")).assertExists()
        compose.onNode(inPopUp("\"Old task\" is deleted from the phone.")).assertExists()
        popUpAction("Cancel")
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Plain))
            .performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        assertEquals(listOf("Old task", "Keep me"), stored().map { it.text })

        menu("Old task", "Delete")
        popUpAction("Delete")
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
            .performClick()
        compose.waitUntil(timeoutMillis = 5_000) { stored().map { it.text } == listOf("Keep me") }
        waitForGone("Old task")
        assertTrue(!popUpOpen())
    }
}
