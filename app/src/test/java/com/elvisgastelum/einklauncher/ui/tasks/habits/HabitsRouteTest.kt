package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitGroup
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.io.File
import java.time.Clock
import java.time.DayOfWeek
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

/**
 * The Habit tracker project on the Tasks route: the habit list, today's box, the last 7 days, the line under a name, the
 * groups and the New habit page. "Today" is Saturday 2026-12-12 and the locale is UK, so a week starts on Monday.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class HabitsRouteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val today = LocalDate.of(2026, 12, 12)
    private val clock = TestClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val job = Job()
    private lateinit var store: DataStore<Preferences>
    private lateinit var repository: TasksRepository
    private var habitsId = 0L

    @Before
    fun setUp() {
        store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb"))
        repository = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        habitsId = runBlocking { repository.createProject("Habits", ProjectType.HABIT_TRACKER)!! }
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    /** Shows the route at [textSize] and opens the Habits project through the title switcher. */
    private fun show(textSize: TextSize = TextSize.DEFAULT) {
        compose.setContent {
            EInkTheme(textSize = textSize) {
                PopUpHost {
                    TasksRoute(repository, onClose = {}, locale = Locale.UK, zone = ZoneOffset.UTC)
                }
            }
        }
        waitForText("Inbox ▾")
        compose.onNodeWithText("Inbox ▾").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Habits").performClick()
        waitForText("Habits ▾")
    }

    /**
     * Robolectric starts the window outside touch mode; a phone is in touch mode once the screen is touched. Compose
     * test input does not pass through the window root, so touch mode is entered directly, as TasksRouteTest does.
     */
    private fun enterTouchMode() = compose.runOnUiThread {
        val root: Any = compose.activity.window.decorView.parent
        root.javaClass.getDeclaredMethod("ensureTouchModeLocally", Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .invoke(root, true)
    }

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) { exists(text) }

    private fun waitForGone(text: String) = compose.waitUntil(timeoutMillis = 5_000) { !exists(text) }

    private fun exists(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun popUpAction(label: String) = compose.onNode(inPopUp(label) and hasClickAction())

    private fun popUpOpen() = compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun habitRow(name: String) =
        compose.onNode(hasTestTag(HABIT_ROW_TAG) and hasAnyDescendant(hasText(name)))

    private fun box(name: String) = compose.onNode(hasTestTag(HABIT_BOX_TAG) and hasContentDescription(name))

    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    private fun habits() = runBlocking { repository.habits.first() }

    private fun history() = runBlocking { repository.habitHistory.first() }

    private fun at(date: LocalDate) {
        clock.now = date.atTime(10, 0).toInstant(ZoneOffset.UTC)
    }

    /** Makes a habit in the Habits project on the day [since] (today when null); returns its id. */
    private fun makeHabit(
        name: String,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        group: HabitGroup? = null,
        since: LocalDate = today,
    ): Long {
        at(since)
        val id = runBlocking { repository.addHabit(habitsId, HabitDraft(name, kind, target, schedule, group))!! }
        at(today)
        return id
    }

    /** Taps the habit's box [times] times on [date]. */
    private fun tickOn(id: Long, date: LocalDate, times: Int = 1) {
        at(date)
        repeat(times) { runBlocking { repository.tickHabit(id) } }
        at(today)
    }

    /** Opens a pop-up setting of the New habit page and picks [option]. */
    private fun choose(setting: String, option: String) {
        action(setting).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction(option).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
    }

    /** Types [name] in the Add field and opens the New habit page. */
    private fun startNewHabit(name: String) {
        compose.onNodeWithTag("taskField").performTextInput(name)
        action("Add").performClick()
        waitForText("New habit")
    }

    private fun create() {
        action("Create").performClick()
        waitForGone("New habit")
        compose.waitUntil(timeoutMillis = 5_000) { habits().isNotEmpty() }
    }

    @Test
    fun aHabitTrackerProjectShowsTheHabitListNotTheSimpleList() {
        runBlocking { repository.add("Old item", projectId = habitsId) }
        show()
        waitForText("Add a habit")
        assertTrue(!exists("Add to Habits"))
        assertTrue(!exists("Old item"))
        compose.onNodeWithText("No habits yet.").assertExists()
        compose.onNodeWithText("Type above to add a habit.").assertExists()
    }

    @Test
    fun aYesOrNoEveryDayHabitIsMadeFromTheTypedName() {
        show()
        startNewHabit("Read 20 pages")
        compose.onNodeWithTag("newHabitName").assertTextEquals("Read 20 pages")
        action("Create").assertIsEnabled()
        create()
        waitForText("0-day streak")
        habitRow("Read 20 pages").assertExists()
        val habit = habits().single()
        assertEquals("Read 20 pages", habit.name)
        assertEquals(HabitKind.YES_NO, habit.kind)
        assertEquals(HabitSchedule.EveryDay, habit.schedule)
        assertEquals(null, habit.group)
        assertEquals(habitsId, habit.projectId)
        // The list's field is empty again.
        compose.onNodeWithText("Add a habit").assertExists()
    }

    @Test
    fun aCountHabitNeedsATargetAndTakesAGroup() {
        show()
        startNewHabit("Drink water")
        choose("Kind", "Count")
        action("Create").assertIsNotEnabled()
        compose.onNodeWithTag("newHabitTarget").performTextInput("8")
        action("Create").assertIsEnabled()
        choose("Group", "Morning")
        create()
        waitForText("0/8")
        waitForText("Average 0 a day")
        waitForText("MORNING")
        val habit = habits().single()
        assertEquals(HabitKind.COUNT, habit.kind)
        assertEquals(8, habit.target)
        assertEquals(HabitGroup.MORNING, habit.group)
    }

    @Test
    fun theTargetTakesOnlyDigitsAndAtMostFourOfThem() {
        show()
        startNewHabit("Steps")
        choose("Kind", "Count")
        compose.onNodeWithTag("newHabitTarget").performTextInput("1a2b3c4d5")
        compose.onNodeWithTag("newHabitTarget").assertTextEquals("1234")
    }

    @Test
    fun aDaysHabitNeedsAPickedWeekday() {
        show()
        startNewHabit("Gym")
        choose("How often", "Days")
        action("Create").assertIsNotEnabled()
        listOf("Monday", "Wednesday", "Saturday").forEach { compose.onNode(hasContentDescription(it)).performClick() }
        compose.onNode(hasContentDescription("Monday")).assertIsOn()
        compose.onNode(hasContentDescription("Tuesday")).assertIsOff()
        action("Create").assertIsEnabled()
        create()
        waitForText("Mon, Wed, Sat · 0 weeks in a row")
        assertEquals(
            HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)),
            habits().single().schedule,
        )
    }

    @Test
    fun aTimesAWeekHabitAsksHowManyTimes() {
        show()
        startNewHabit("Swim")
        action("How often").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Times a week").performClick()
        // The times pop-up follows, with 1 time to 6 times.
        compose.waitUntil(timeoutMillis = 5_000) { exists("6 times") }
        popUpAction("4 times").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        compose.onNode(hasText("4 times a week") and hasClickAction()).assertExists()
        create()
        waitForText("0 of 4 times this week")
        assertEquals(HabitSchedule.TimesAWeek(4), habits().single().schedule)
    }

    @Test
    fun backOnTheNewHabitPageMakesNothing() {
        show()
        startNewHabit("Walk")
        action("Back").performClick()
        waitForGone("New habit")
        waitForText("Add a habit")
        assertTrue(habits().isEmpty())
        startNewHabit("Run")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        waitForGone("New habit")
        waitForText("Add a habit")
        assertTrue(habits().isEmpty())
    }

    @Test
    fun aTapOnTheBoxTicksAYesOrNoHabitOnAndOff() {
        val id = makeHabit("Read")
        show()
        waitForText("Read")
        box("Read").assertIsOff()
        box("Read").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, today) == 1 }
        box("Read").assertIsOn()
        box("Read").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, today) == 0 }
        box("Read").assertIsOff()
    }

    @Test
    fun aTapOnACountHabitsBoxAddsOneEachTime() {
        val id = makeHabit("Water", HabitKind.COUNT, target = 8)
        show()
        waitForText("0/8")
        box("Water").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, today) == 1 }
        box("Water").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, today) == 2 }
        waitForText("2/8")
        box("Water").assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Indeterminate))
        box("Water").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2 of 8"))
    }

    /** Seeds four habits with days of history; returns nothing, as the list is what the tests read. */
    private fun seedHistory() {
        val streak = makeHabit("Streak", since = LocalDate.of(2026, 12, 1))
        (1..12).forEach { tickOn(streak, LocalDate.of(2026, 12, it)) }
        val gym = makeHabit(
            "Gym",
            schedule = HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)),
            since = LocalDate.of(2026, 11, 30),
        )
        listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 7),
            LocalDate.of(2026, 12, 9), today).forEach { tickOn(gym, it) }
        val water = makeHabit("Water", HabitKind.COUNT, target = 8, since = LocalDate.of(2026, 12, 10))
        tickOn(water, LocalDate.of(2026, 12, 10), times = 8)
        tickOn(water, LocalDate.of(2026, 12, 11), times = 5)
        val swim = makeHabit("Swim", schedule = HabitSchedule.TimesAWeek(3), since = LocalDate.of(2026, 12, 7))
        tickOn(swim, LocalDate.of(2026, 12, 8))
        tickOn(swim, LocalDate.of(2026, 12, 10))
    }

    @Test
    fun theListLinesComeFromTheStoredHistory() {
        seedHistory()
        show()
        waitForText("12-day streak")
        waitForText("Mon, Wed, Sat · 2 weeks in a row")
        waitForText("Average 6.5 a day")
        waitForText("2 of 3 times this week")
        compose.onNodeWithText("Saturday · 2 of 4 done today").assertExists()
        // Streak is done on each of the last 7 days; Gym on 3 of them.
        compose.onNode(hasContentDescription("Last 7 days: 7 done")).assertExists()
        compose.onNode(hasContentDescription("Last 7 days: 3 done")).assertExists()
    }

    @Test
    fun theGroupsComeAfterTheHabitsWithoutOne() {
        makeHabit("Evening walk", group = HabitGroup.EVENING)
        makeHabit("Wake up", group = HabitGroup.MORNING)
        makeHabit("Read")
        makeHabit("Stretch", group = HabitGroup.MORNING)
        makeHabit("Journal")
        show()
        waitForText("EVENING")
        val order = listOf("Read", "Journal", "MORNING", "Wake up", "Stretch", "EVENING", "Evening walk")
        val tops = order.map(::top)
        assertEquals(tops.sorted(), tops)
        assertEquals(order.size, tops.toSet().size)
    }

    @Test
    fun noHeaderShowsWhenNoHabitHasAGroup() {
        makeHabit("Read")
        show()
        waitForText("Read")
        assertTrue(!exists("MORNING") && !exists("EVENING"))
    }

    @Test
    fun changingTheTypeAwayAndBackKeepsTheHabitsAndTheirLines() {
        seedHistory()
        show()
        waitForText("12-day streak")
        val before = habits() to history()
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Change type").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() && exists("To-do") }
        popUpAction("To-do").performClick()
        waitForText("Nothing to do.")
        assertTrue(!exists("12-day streak"))
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Change type").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() && exists("Habit tracker") }
        popUpAction("Habit tracker").performClick()
        waitForText("12-day streak")
        waitForText("Mon, Wed, Sat · 2 weeks in a row")
        waitForText("Average 6.5 a day")
        waitForText("2 of 3 times this week")
        assertEquals(before, habits() to history())
    }

    @Test
    fun deleteNamesTheHabitsAsItemsAndRemovesThemWithTheirHistory() {
        val read = makeHabit("Read")
        makeHabit("Run")
        tickOn(read, today)
        show()
        waitForText("Read")
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Delete").performClick()
        compose.onNode(inPopUp("\"Habits\" and its 2 items are deleted from the phone.")).assertExists()
        popUpAction("Delete").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { habits().isEmpty() }
        assertTrue(history().counts.isEmpty())
    }

    @Test
    fun aLongListHasMorePagesAndTheLaterHabitsAreOnTheNextOne() {
        (1..20).forEach { makeHabit("Habit %02d".format(it)) }
        show()
        waitForText("Habit 01")
        assertTrue("a page dot strip is shown", compose.hasPageDots())
        assertTrue(!exists("Habit 20"))
        repeat(5) { if (!exists("Habit 20")) compose.tapPageDots(compose::waitForIdle) }
        assertTrue(exists("Habit 20"))
        assertTrue(!exists("Habit 01"))
    }

    @Test
    fun typingHidesCloseAndTheMenuAndBackOnlyEndsIt() {
        show()
        enterTouchMode()
        val field = compose.onNodeWithTag("taskField")
        field.performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitUntil(timeoutMillis = 5_000) { !exists("Close") && !exists("⋯") }
        field.assertIsFocused()
        field.performTextInput("Half")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(timeoutMillis = 5_000) { exists("Close") && exists("⋯") }
        field.assertIsNotFocused()
        field.assert(hasText("Half"))
        assertTrue(exists("Habits ▾"))
    }

    @Test
    fun outsideTouchModeTypingHidesNothing() {
        // A hardware keyboard or D-pad: Android hands the focus straight back to the field, so it never counts as typing.
        show()
        val field = compose.onNodeWithTag("taskField")
        field.performSemanticsAction(SemanticsActions.RequestFocus)
        field.assertIsFocused()
        compose.waitForIdle()
        assertTrue(exists("Close") && exists("⋯"))
    }

    @Test
    fun theTimesPopUpUnderlinesTheTimesTheHabitWillHave() {
        show()
        startNewHabit("Swim")
        action("How often").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Times a week").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("6 times") }
        popUpAction("3 times").assertIsSelected()
        popUpAction("4 times").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !popUpOpen() }
        action("How often").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Times a week").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { exists("6 times") }
        popUpAction("4 times").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun atTextSizeXlCreateStaysOnScreenWithCountAndDays() {
        show(TextSize.XL)
        startNewHabit("Water")
        choose("Kind", "Count")
        choose("How often", "Days")
        compose.onNode(hasContentDescription("Monday") and hasClickAction()).performClick()
        compose.onNodeWithTag(NEW_HABIT_TARGET_TAG).performTextInput("8")
        // The keyboard's Done puts the keyboard down.
        compose.onNodeWithTag(NEW_HABIT_TARGET_TAG).performImeAction()
        compose.waitForIdle()
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val create = action("Create").assertIsDisplayed().assertIsEnabled()
        val bounds = create.getUnclippedBoundsInRoot()
        assertTrue("Create ends at ${bounds.bottom}, below the screen's ${screen.bottom}", bounds.bottom <= screen.bottom)
        create.performClick()
        waitForGone("New habit")
        compose.waitUntil(timeoutMillis = 5_000) { habits().isNotEmpty() }
        assertEquals(HabitKind.COUNT, habits().single().kind)
    }

    @Test
    fun aNewHabitOnALaterPageIsShownAfterCreate() {
        repeat(20) { makeHabit("Habit ${it + 1}") }
        show()
        waitForText("Habit 1")
        startNewHabit("Stretch")
        choose("Group", "Evening")
        action("Create").performClick()
        waitForGone("New habit")
        compose.waitUntil(timeoutMillis = 5_000) { habits().size == 21 }
        // The Evening group comes after the habits with no group, so Stretch is past the first page.
        compose.waitUntil(timeoutMillis = 5_000) { exists("Stretch") }
        habitRow("Stretch").assertIsDisplayed()
        assertTrue(exists("EVENING"))
        assertTrue("the first page is no longer shown", !exists("Habit 1"))
    }

    private fun hiddenLines() =
        compose.onAllNodesWithText("hidden · Change type to see them", substring = true).fetchSemanticsNodes()

    @Test
    fun oneLeftoverListItemShowsTheSingularHiddenLineAsPlainText() {
        runBlocking { repository.add("Old item", projectId = habitsId) }
        makeHabit("Read")
        show()
        waitForText("1 list item hidden · Change type to see them")
        compose.onNodeWithText("1 list item hidden · Change type to see them").assert(!hasClickAction())
        assertTrue(!exists("Old item"))
    }

    @Test
    fun openAndDoneLeftoverItemsAreAllCountedInThePlural() {
        runBlocking {
            val milk = repository.add("Milk", projectId = habitsId)!!
            repository.add("Eggs", projectId = habitsId)
            repository.setDone(milk, true)
        }
        show()
        waitForText("2 list items hidden · Change type to see them")
        assertTrue(exists("No habits yet."))
    }

    @Test
    fun withNoListItemsThereIsNoHiddenLine() {
        makeHabit("Read")
        show()
        waitForText("Read")
        assertTrue(hiddenLines().isEmpty())
    }

    @Test
    fun theHiddenLineGoesOnceTheItemsAreDeletedAsASimpleList() {
        val old = runBlocking { repository.add("Old item", projectId = habitsId)!! }
        makeHabit("Read")
        show()
        waitForText("1 list item hidden · Change type to see them")
        runBlocking { repository.setProjectType(habitsId, ProjectType.SIMPLE_LIST) }
        waitForText("Old item")
        runBlocking {
            repository.delete(old)
            repository.setProjectType(habitsId, ProjectType.HABIT_TRACKER)
        }
        waitForText("Read")
        assertTrue(hiddenLines().isEmpty())
    }
}
