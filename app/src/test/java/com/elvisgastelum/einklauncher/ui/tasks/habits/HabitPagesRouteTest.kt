package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.assertIsEnabled
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.habits.HabitShade
import com.elvisgastelum.einklauncher.domain.habits.HeatMap
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.paging.assertPageDotsShow
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.tasks.dayDescription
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
 * A habit's page, its month page and the year page of the Habit tracker project on the Tasks route (MVP-135): the heat
 * map's shades and today's outline, paging back, fixing a past day but not a future one, and the year. "Today" is
 * Saturday 2026-12-12 and the locale is UK, so a week starts on Monday and Sunday the 13th is in today's week.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class HabitPagesRouteTest {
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
    private val tomorrow = LocalDate.of(2026, 12, 13)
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

    /** Shows the route and opens the Habits project through the title switcher. */
    private fun show() {
        compose.setContent {
            EInkTheme {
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

    private fun waitForText(text: String) = compose.waitUntil(timeoutMillis = 5_000) { exists(text) }

    private fun waitForGone(text: String) = compose.waitUntil(timeoutMillis = 5_000) { !exists(text) }

    private fun exists(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun existsTag(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun waitForTag(tag: String) = compose.waitUntil(timeoutMillis = 5_000) { existsTag(tag) }

    private fun waitForNoTag(tag: String) = compose.waitUntil(timeoutMillis = 5_000) { !existsTag(tag) }

    private fun existsDescription(text: String) =
        compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty()

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun popUpAction(label: String) = compose.onNode(inPopUp(label) and hasClickAction())

    private fun popUpOpen() = compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun box(name: String) = compose.onNode(hasTestTag(HABIT_BOX_TAG) and hasContentDescription(name))

    /** The row's name, which opens the habit's page; the box beside it ticks today instead. */
    private fun rowName(name: String) =
        compose.onNode(hasText(name) and hasClickAction() and hasAnyAncestor(hasTestTag(HABIT_ROW_TAG)))

    private fun day(date: LocalDate) =
        compose.onNode(hasTestTag(HABIT_DAY_TAG) and hasContentDescription(dayDescription(date, Locale.UK)))

    private fun history() = runBlocking { repository.habitHistory.first() }

    /** Waits until [node] is on: the store is written before the screen redraws, so a stored change is not yet shown. */
    private fun waitUntilOn(node: SemanticsNodeInteraction) =
        compose.waitUntil(timeoutMillis = 5_000) { runCatching { node.assertIsOn() }.isSuccess }

    /** Waits until [node] is off, as [waitUntilOn]. */
    private fun waitUntilOff(node: SemanticsNodeInteraction) =
        compose.waitUntil(timeoutMillis = 5_000) { runCatching { node.assertIsOff() }.isSuccess }

    private fun at(date: LocalDate) {
        clock.now = date.atTime(10, 0).toInstant(ZoneOffset.UTC)
    }

    /** Makes a habit in the Habits project on the day [since] (today when it is the default); returns its id. */
    private fun makeHabit(
        name: String,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        since: LocalDate = today,
    ): Long {
        at(since)
        val draft = HabitDraft(name = name, kind = kind, target = target, schedule = schedule, group = null)
        val id = runBlocking { repository.addHabit(habitsId, draft)!! }
        at(today)
        return id
    }

    /** Taps the habit's box [times] times on [date]. */
    private fun tickOn(id: Long, date: LocalDate, times: Int = 1) {
        at(date)
        repeat(times) { runBlocking { repository.tickHabit(id) } }
        at(today)
    }

    /** The heat map of the habit's page, as it is drawn. */
    private fun heatMap(): HeatMap = compose.onNodeWithTag(HABIT_HEAT_MAP_TAG).fetchSemanticsNode().config[HeatMapDays]

    private fun HeatMap.shade(date: LocalDate): HabitShade = weeks.flatten().first { it.date == date }.shade

    private fun HeatMap.outlined(): List<LocalDate> = weeks.flatten().filter { it.isToday }.map { it.date }

    private fun openPage(name: String) {
        rowName(name).performClick()
        waitForTag(HABIT_PAGE_TAG)
    }

    private fun openMonth() {
        compose.onNodeWithTag(HABIT_HEAT_MAP_TAG).performClick()
        waitForTag(HABIT_MONTH_PAGE_TAG)
    }

    private fun swipeDown(tag: String) = compose.onNodeWithTag(tag).performTouchInput {
        swipe(Offset(width / 2f, height * 0.3f), Offset(width / 2f, height * 0.7f), durationMillis = 200)
    }

    private fun swipeUp(tag: String) = compose.onNodeWithTag(tag).performTouchInput {
        swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
    }

    private fun systemBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun openMenuItem(item: String) {
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction(item).performClick()
    }

    @Test
    fun aTapOnARowsNameOpensTheHabitPageWithItsNumbers() {
        val id = makeHabit("Read", since = LocalDate.of(2026, 12, 10))
        tickOn(id, LocalDate.of(2026, 12, 11))
        show()
        waitForText("Read")
        rowName("Read").performClick()
        waitForTag(HABIT_PAGE_TAG)
        compose.onNodeWithTag(HABIT_HEAT_MAP_TAG).assertExists()
        waitForText("Every day · since 10 Dec")
        assertTrue(existsDescription("STREAK: 1"))
        assertTrue(existsDescription("BEST: 1"))
        assertTrue(existsDescription("DECEMBER: 1/2"))
        compose.onNodeWithTag(HABIT_MORE_TAG).assertExists()
        assertTrue(exists("Done today"))
        assertTrue("the list is closed", !existsTag(HABIT_ROW_TAG))
    }

    @Test
    fun aTapOnARowsBoxTicksTodayAndDoesNotOpenThePage() {
        val id = makeHabit("Read")
        show()
        waitForText("Read")
        box("Read").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, today) == 1 }
        waitUntilOn(box("Read"))
        box("Read").assertIsOn()
        compose.waitForIdle()
        assertTrue(!existsTag(HABIT_PAGE_TAG))
        assertTrue(existsTag(HABIT_ROW_TAG))
    }

    @Test
    fun backAndTheSystemBackReturnFromTheHabitPageToTheList() {
        makeHabit("Read")
        show()
        waitForText("Read")
        openPage("Read")
        action("Back").performClick()
        waitForNoTag(HABIT_PAGE_TAG)
        waitForText("Habits ▾")
        assertTrue(existsTag(HABIT_ROW_TAG))
        openPage("Read")
        systemBack()
        waitForNoTag(HABIT_PAGE_TAG)
        waitForText("Habits ▾")
        assertTrue(existsTag(HABIT_ROW_TAG))
    }

    @Test
    fun aDaysHabitsHeatMapShadesDoneBlackMissedEmptyDaysOffLightAndLaterBlank() {
        val gym = makeHabit(
            "Gym",
            schedule = HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)),
            since = LocalDate.of(2026, 11, 30),
        )
        tickOn(gym, LocalDate.of(2026, 12, 7))
        tickOn(gym, LocalDate.of(2026, 12, 9))
        show()
        waitForText("Gym")
        openPage("Gym")
        val map = heatMap()
        val expected = listOf(
            LocalDate.of(2026, 12, 7) to HabitShade.BLACK,
            LocalDate.of(2026, 12, 8) to HabitShade.LIGHT,
            LocalDate.of(2026, 12, 9) to HabitShade.BLACK,
            LocalDate.of(2026, 12, 10) to HabitShade.LIGHT,
            LocalDate.of(2026, 12, 11) to HabitShade.LIGHT,
            today to HabitShade.EMPTY,
            tomorrow to HabitShade.BLANK,
        )
        assertEquals(expected, map.weeks.last().map { it.date to it.shade })
        // Monday 30 November was a day of the habit that nobody did.
        assertEquals(HabitShade.EMPTY, map.shade(LocalDate.of(2026, 11, 30)))
        assertEquals(HabitShade.LIGHT, map.shade(LocalDate.of(2026, 12, 1)))
        // Before the habit's first day nothing is drawn.
        assertTrue(map.weeks.first().all { it.shade == HabitShade.BLANK })
        assertEquals(26, map.weeks.size)
        assertEquals(LocalDate.of(2026, 6, 15), map.first)
        assertEquals(today, map.last)
    }

    @Test
    fun onlyTodayIsOutlinedOnTheHeatMap() {
        val id = makeHabit("Read", since = LocalDate.of(2026, 12, 1))
        tickOn(id, today)
        show()
        waitForText("Read")
        openPage("Read")
        assertEquals(listOf(today), heatMap().outlined())
        assertEquals(HabitShade.BLACK, heatMap().shade(today))
    }

    @Test
    fun anEveryDayHabitsPageReadsItsStreakBestAndMonthAndItsKeyValues() {
        val id = makeHabit("Read", since = LocalDate.of(2026, 12, 1))
        listOf(1, 2, 3, 4, 6, 7).forEach { tickOn(id, LocalDate.of(2026, 12, it)) }
        tickOn(id, today)
        show()
        waitForText("Read")
        openPage("Read")
        assertTrue(existsDescription("STREAK: 1"))
        assertTrue(existsDescription("BEST: 4"))
        assertTrue(existsDescription("DECEMBER: 7/12"))
        assertTrue(existsDescription("Done in 6 months: 7 days"))
        assertTrue(existsDescription("Most often: Mondays"))
        assertTrue(existsDescription("15 Jun 2026 to 12 Dec 2026: 7 days done"))
        assertTrue(exists("✓ Done today"))
    }

    @Test
    fun aPickedDaysHabitCountsWeeksInItsStreak() {
        val gym = makeHabit(
            "Gym",
            schedule = HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY)),
            since = LocalDate.of(2026, 11, 30),
        )
        listOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 7), today)
            .forEach { tickOn(gym, it) }
        show()
        waitForText("Gym")
        openPage("Gym")
        assertTrue(existsDescription("WEEK STREAK: 2"))
        assertTrue(existsDescription("BEST: 2"))
        assertTrue(existsDescription("DECEMBER: 3/3"))
    }

    @Test
    fun theDoneTodayButtonTicksAndUnticksToday() {
        val id = makeHabit("Read")
        show()
        waitForText("Read")
        openPage("Read")
        compose.onNodeWithTag(HABIT_MORE_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, today) == 1 }
        waitForText("✓ Done today")
        assertEquals(HabitShade.BLACK, heatMap().shade(today))
        compose.onNodeWithTag(HABIT_MORE_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, today) == 0 }
        waitForText("Done today")
        assertEquals(HabitShade.EMPTY, heatMap().shade(today))
    }

    @Test
    fun aCountHabitsHeatMapShadesAQuarterAHalfAndAllOfTheTarget() {
        val water = makeHabit("Water", HabitKind.COUNT, target = 8, since = LocalDate.of(2026, 12, 5))
        tickOn(water, LocalDate.of(2026, 12, 7), times = 1)
        tickOn(water, LocalDate.of(2026, 12, 8), times = 2)
        tickOn(water, LocalDate.of(2026, 12, 9), times = 4)
        tickOn(water, LocalDate.of(2026, 12, 10), times = 8)
        show()
        waitForText("Water")
        openPage("Water")
        val map = heatMap()
        assertEquals(HabitShade.EMPTY, map.shade(LocalDate.of(2026, 12, 7)))
        assertEquals(HabitShade.LIGHT, map.shade(LocalDate.of(2026, 12, 8)))
        assertEquals(HabitShade.DARK, map.shade(LocalDate.of(2026, 12, 9)))
        assertEquals(HabitShade.BLACK, map.shade(LocalDate.of(2026, 12, 10)))
        // Nothing done on Friday and today: a missed day is empty, and a count habit has no days off.
        assertEquals(HabitShade.EMPTY, map.shade(LocalDate.of(2026, 12, 11)))
        assertEquals(HabitShade.EMPTY, map.shade(today))
        assertEquals(HabitShade.BLANK, map.shade(tomorrow))
        assertEquals(listOf(today), map.outlined())
        assertTrue(existsDescription("15 Jun 2026 to 12 Dec 2026: 1 day done"))
    }

    @Test
    fun aCountHabitsPlusAndMinusChangeTodaysStoredCountAndMinusIsOffAtZero() {
        val water = makeHabit("Water", HabitKind.COUNT, target = 8)
        show()
        waitForText("Water")
        openPage("Water")
        waitForText("0 / 8")
        compose.onNodeWithTag(HABIT_LESS_TAG).assertIsNotEnabled()
        repeat(3) { step ->
            compose.onNodeWithTag(HABIT_MORE_TAG).performClick()
            compose.waitUntil(timeoutMillis = 5_000) { history().count(water, today) == step + 1 }
        }
        waitForText("3 / 8")
        compose.onNodeWithTag(HABIT_LESS_TAG).assertIsEnabled()
        assertEquals(HabitShade.LIGHT, heatMap().shade(today))
        compose.onNodeWithTag(HABIT_LESS_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(water, today) == 2 }
        waitForText("2 / 8")
        compose.onNodeWithTag(HABIT_LESS_TAG).performClick()
        compose.onNodeWithTag(HABIT_LESS_TAG).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(water, today) == 0 }
        waitForText("0 / 8")
        compose.onNodeWithTag(HABIT_LESS_TAG).assertIsNotEnabled()
        assertEquals(HabitShade.EMPTY, heatMap().shade(today))
    }

    @Test
    fun aCountHabitsPageReadsItsMonthTargetMetAndStreak() {
        val water = makeHabit("Water", HabitKind.COUNT, target = 8, since = LocalDate.of(2026, 12, 9))
        tickOn(water, LocalDate.of(2026, 12, 9), times = 8)
        tickOn(water, LocalDate.of(2026, 12, 10), times = 4)
        tickOn(water, LocalDate.of(2026, 12, 11), times = 8)
        show()
        waitForText("Water")
        openPage("Water")
        assertTrue(existsDescription("This month: 6.7 a day"))
        assertTrue(existsDescription("Target met: 2 of 3 days"))
        assertTrue(existsDescription("Streak · best: 1 · 1 day"))
        waitForText("8 a day · Every day · since 9 Dec")
    }

    @Test
    fun swipingDownShowsTheSixMonthsBeforeAndSwipingUpComesBack() {
        val read = makeHabit("Read")
        val march = LocalDate.of(2026, 3, 10)
        runBlocking { repository.fixHabitDay(read, march) }
        assertEquals(1, history().count(read, march))
        show()
        waitForText("Read")
        openPage("Read")
        assertTrue(compose.hasPageDots())
        compose.assertPageDotsShow(1, 2)
        assertEquals(LocalDate.of(2026, 6, 15), heatMap().first)
        swipeDown(HABIT_PAGE_TAG)
        compose.waitUntil(timeoutMillis = 5_000) { existsDescription("15 Dec 2025 to 14 Jun 2026: 1 day done") }
        compose.assertPageDotsShow(0, 2)
        val earlier = heatMap()
        assertEquals(LocalDate.of(2025, 12, 15), earlier.first)
        assertEquals(LocalDate.of(2026, 6, 14), earlier.last)
        assertEquals(26, earlier.weeks.size)
        assertEquals(HabitShade.BLACK, earlier.shade(march))
        assertEquals(HabitShade.EMPTY, earlier.shade(LocalDate.of(2026, 3, 11)))
        assertEquals(HabitShade.BLANK, earlier.shade(LocalDate.of(2026, 3, 9)))
        assertTrue("today is not on the earlier page", earlier.outlined().isEmpty())
        swipeUp(HABIT_PAGE_TAG)
        compose.waitUntil(timeoutMillis = 5_000) { existsDescription("15 Jun 2026 to 12 Dec 2026: 0 days done") }
        compose.assertPageDotsShow(1, 2)
        assertEquals(listOf(today), heatMap().outlined())
    }

    @Test
    fun aHabitMadeTodayHasOnlyOneHeatMapPage() {
        makeHabit("Read")
        show()
        waitForText("Read")
        openPage("Read")
        assertTrue(!compose.hasPageDots())
        assertEquals(1, compose.onAllNodes(hasTestTag(HABIT_HEAT_MAP_TAG)).fetchSemanticsNodes().size)
    }

    @Test
    fun aTapOnTheHeatMapOpensTheMonthPage() {
        makeHabit("Read")
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        waitForText("December 2026")
        assertTrue(exists("Read"))
        assertEquals(31, compose.onAllNodes(hasTestTag(HABIT_DAY_TAG)).fetchSemanticsNodes().size)
        assertTrue(exists("Tap a past day to tick or untick it. Future days do nothing."))
    }

    @Test
    fun aTapOnAPastDayFixesItAndASecondTapUnticksIt() {
        val id = makeHabit("Read")
        val past = LocalDate.of(2026, 12, 8)
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        day(past).assertIsOff()
        day(past).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, past) == 1 }
        waitUntilOn(day(past))
        day(past).assertIsOn()
        assertEquals(mapOf(past to 1), history().of(id))
        day(past).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !history().of(id).containsKey(past) }
        waitUntilOff(day(past))
        day(past).assertIsOff()
        assertTrue(history().of(id).isEmpty())
    }

    @Test
    fun aTapOnTodayOnTheMonthPageTicksIt() {
        val id = makeHabit("Read")
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        day(today).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, today) == 1 }
        waitUntilOn(day(today))
        day(today).assertIsOn()
    }

    @Test
    fun aTapOnAFutureDayStoresNothingAndTheDayIsNotEnabled() {
        val id = makeHabit("Read")
        val past = LocalDate.of(2026, 12, 9)
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        val before = history()
        day(tomorrow).assertIsNotEnabled()
        day(LocalDate.of(2026, 12, 20)).assertIsNotEnabled()
        day(tomorrow).performClick()
        day(LocalDate.of(2026, 12, 20)).performClick()
        compose.waitForIdle()
        assertEquals(before, history())
        // A write made after the future taps lands alone, so the taps stored nothing before it either.
        day(past).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, past) == 1 }
        assertEquals(mapOf(past to 1), history().of(id))
        assertEquals(0, history().count(id, tomorrow))
    }

    @Test
    fun aCountHabitsPastDayTakesTheTargetThenGoesBackToNothing() {
        val water = makeHabit("Water", HabitKind.COUNT, target = 8)
        val past = LocalDate.of(2026, 12, 9)
        show()
        waitForText("Water")
        openPage("Water")
        openMonth()
        day(past).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(water, past) == 8 }
        waitUntilOn(day(past))
        day(past).assertIsOn()
        assertEquals(mapOf(past to 8), history().of(water))
        day(past).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { !history().of(water).containsKey(past) }
        waitUntilOff(day(past))
        day(past).assertIsOff()
        assertTrue(history().of(water).isEmpty())
    }

    @Test
    fun aPartlyDoneCountDayTakesTheTargetOnATap() {
        val water = makeHabit("Water", HabitKind.COUNT, target = 8, since = LocalDate.of(2026, 12, 8))
        val past = LocalDate.of(2026, 12, 9)
        tickOn(water, past, times = 3)
        show()
        waitForText("Water")
        openPage("Water")
        openMonth()
        day(past).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(water, past) == 8 }
        waitUntilOn(day(past))
        day(past).assertIsOn()
    }

    @Test
    fun theMonthPageSwipesToTheMonthBeforeDownToTheHabitsFirstMonth() {
        makeHabit("Read", since = LocalDate.of(2026, 11, 20))
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        waitForText("December 2026")
        swipeDown(HABIT_MONTH_PAGE_TAG)
        waitForText("November 2026")
        assertEquals(30, compose.onAllNodes(hasTestTag(HABIT_DAY_TAG)).fetchSemanticsNodes().size)
        swipeDown(HABIT_MONTH_PAGE_TAG)
        compose.waitForIdle()
        assertTrue(exists("November 2026"))
        assertTrue("no month before the habit's first", !exists("October 2026"))
        swipeUp(HABIT_MONTH_PAGE_TAG)
        waitForText("December 2026")
    }

    @Test
    fun theMonthPageSaysTheDoneAndMissedDays() {
        val id = makeHabit("Read", since = LocalDate.of(2026, 11, 20))
        (1..9).forEach { tickOn(id, LocalDate.of(2026, 12, it)) }
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        waitForText("December 2026")
        assertTrue(existsDescription("Done: 9 of 11 days"))
        assertTrue(existsDescription("Missed: Thu 10, Fri 11"))
    }

    @Test
    fun theMonthPageSaysNoneWhenNothingWasMissed() {
        val id = makeHabit("Read", since = LocalDate.of(2026, 12, 10))
        tickOn(id, LocalDate.of(2026, 12, 10))
        tickOn(id, LocalDate.of(2026, 12, 11))
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        assertTrue(existsDescription("Done: 2 of 2 days"))
        assertTrue(existsDescription("Missed: None"))
    }

    @Test
    fun aTimesAWeekHabitsMonthPageHasNoMissedRow() {
        val swim = makeHabit("Swim", schedule = HabitSchedule.TimesAWeek(3), since = LocalDate.of(2026, 12, 7))
        tickOn(swim, LocalDate.of(2026, 12, 8))
        show()
        waitForText("Swim")
        openPage("Swim")
        openMonth()
        waitForText("December 2026")
        assertTrue(existsDescription("Done: 1 of 5 days"))
        assertTrue(compose.onAllNodes(hasContentDescription("Missed", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun backOnTheMonthPageReturnsToTheHabitPageThenTheList() {
        makeHabit("Read")
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        action("Back").performClick()
        waitForNoTag(HABIT_MONTH_PAGE_TAG)
        assertTrue(existsTag(HABIT_PAGE_TAG))
        compose.onNodeWithTag(HABIT_HEAT_MAP_TAG).assertExists()
        action("Back").performClick()
        waitForNoTag(HABIT_PAGE_TAG)
        waitForText("Habits ▾")
        assertTrue(existsTag(HABIT_ROW_TAG))
    }

    @Test
    fun theSystemBackOnTheMonthPageReturnsToTheHabitPageThenTheList() {
        makeHabit("Read")
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        systemBack()
        waitForNoTag(HABIT_MONTH_PAGE_TAG)
        assertTrue(existsTag(HABIT_PAGE_TAG))
        systemBack()
        waitForNoTag(HABIT_PAGE_TAG)
        waitForText("Habits ▾")
        assertTrue(existsTag(HABIT_ROW_TAG))
    }

    private fun yearMaps(): List<HeatMap> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(HeatMapDays))
        .fetchSemanticsNodes().map { it.config[HeatMapDays] }

    @Test
    fun theYearPageShowsEveryHabitsYearWithItsSummaryAndTodayOutlined() {
        val read = makeHabit("Read", since = LocalDate.of(2026, 12, 1))
        (1..3).forEach { tickOn(read, LocalDate.of(2026, 12, it)) }
        val water = makeHabit("Water", HabitKind.COUNT, target = 8, since = LocalDate.of(2026, 12, 10))
        tickOn(water, LocalDate.of(2026, 12, 10), times = 8)
        tickOn(water, LocalDate.of(2026, 12, 11), times = 4)
        show()
        waitForText("Read")
        openMenuItem("Year")
        waitForTag(HABIT_YEAR_PAGE_TAG)
        waitForText("2026")
        assertTrue("the list is closed", !existsTag(HABIT_ROW_TAG))
        compose.onAllNodes(hasTestTag(HABIT_YEAR_ROW_TAG)).assertCountEquals(2)
        compose.onNode(hasTestTag(HABIT_YEAR_ROW_TAG) and hasAnyDescendant(hasText("Read")) and hasAnyDescendant(hasText("3 days")))
            .assertExists()
        compose.onNode(hasTestTag(HABIT_YEAR_ROW_TAG) and hasAnyDescendant(hasText("Water")) and hasAnyDescendant(hasText("6 a day")))
            .assertExists()
        assertTrue(existsDescription("Read, 2026: 3 days"))
        assertTrue(existsDescription("Water, 2026: 6 a day"))
        val maps = yearMaps()
        assertEquals(2, maps.size)
        maps.forEach { map ->
            assertEquals(53, map.weeks.size)
            assertEquals(LocalDate.of(2025, 12, 29), map.weeks.first().first().date)
            assertEquals(LocalDate.of(2027, 1, 3), map.weeks.last().last().date)
            assertEquals(listOf(today), map.outlined())
        }
        val (readMap, waterMap) = maps
        assertEquals(HabitShade.BLACK, readMap.shade(LocalDate.of(2026, 12, 1)))
        assertEquals(HabitShade.EMPTY, readMap.shade(LocalDate.of(2026, 12, 4)))
        assertEquals(HabitShade.BLANK, readMap.shade(tomorrow))
        assertEquals(HabitShade.BLACK, waterMap.shade(LocalDate.of(2026, 12, 10)))
        assertEquals(HabitShade.DARK, waterMap.shade(LocalDate.of(2026, 12, 11)))
    }

    @Test
    fun backOnTheYearPageReturnsToTheList() {
        makeHabit("Read")
        show()
        waitForText("Read")
        openMenuItem("Year")
        waitForTag(HABIT_YEAR_PAGE_TAG)
        action("Back").performClick()
        waitForNoTag(HABIT_YEAR_PAGE_TAG)
        waitForText("Habits ▾")
        assertTrue(existsTag(HABIT_ROW_TAG))
    }

    @Test
    fun theSystemBackOnTheYearPageReturnsToTheList() {
        makeHabit("Read")
        show()
        waitForText("Read")
        openMenuItem("Year")
        waitForTag(HABIT_YEAR_PAGE_TAG)
        systemBack()
        waitForNoTag(HABIT_YEAR_PAGE_TAG)
        waitForText("Habits ▾")
        assertTrue(existsTag(HABIT_ROW_TAG))
    }

    @Test
    fun aSimpleListProjectsMenuHasNoYear() {
        runBlocking { repository.createProject("Chores", ProjectType.SIMPLE_LIST) }
        show()
        compose.onNodeWithText("Habits ▾").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Chores").performClick()
        waitForText("Chores ▾")
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() && compose.onAllNodes(inPopUp("Delete")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(inPopUp("Year")).assertCountEquals(0)
    }

    @Test
    fun aHabitTrackersMenuHasYear() {
        makeHabit("Read")
        show()
        waitForText("Read")
        action("⋯").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { popUpOpen() }
        popUpAction("Year").assertExists()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun theYearPagePagesHabitsThatDoNotFitTheScreen() {
        (1..12).forEach { makeHabit("Habit %02d".format(it)) }
        show()
        waitForText("Habit 01")
        openMenuItem("Year")
        waitForTag(HABIT_YEAR_PAGE_TAG)
        waitForText("Habit 01")
        assertTrue("a page dot strip is shown", compose.hasPageDots())
        assertTrue("the last habit is on a later page", !exists("Habit 12"))
        val onFirstPage = compose.onAllNodes(hasTestTag(HABIT_YEAR_ROW_TAG)).fetchSemanticsNodes().size
        assertTrue("some, not all, of the habits are on the first page: $onFirstPage", onFirstPage in 1..11)
        repeat(12) { if (!exists("Habit 12")) compose.tapPageDots(compose::waitForIdle) }
        assertTrue(exists("Habit 12"))
        assertTrue(!exists("Habit 01"))
        action("Back").performClick()
        waitForNoTag(HABIT_YEAR_PAGE_TAG)
        waitForText("Habits ▾")
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun backFromAHabitsPageKeepsTheListsPage() {
        (1..12).forEach { makeHabit("Habit %02d".format(it)) }
        show()
        waitForText("Habit 01")
        repeat(12) { if (!exists("Habit 12")) compose.tapPageDots(compose::waitForIdle) }
        assertTrue(!exists("Habit 01"))
        openPage("Habit 12")
        action("Back").performClick()
        waitForNoTag(HABIT_PAGE_TAG)
        waitForText("Habit 12")
        assertTrue("the list stays on its last page", !exists("Habit 01"))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun backFromTheYearPageKeepsTheListsPageAfterAHabitWasAdded() {
        (1..11).forEach { makeHabit("Habit %02d".format(it)) }
        show()
        waitForText("Habit 01")
        compose.onNodeWithTag("taskField").performTextInput("Habit 12")
        action("Add").performClick()
        waitForText("New habit")
        action("Create").performClick()
        waitForGone("New habit")
        // The list turns to the new habit's page.
        waitForText("Habit 12")
        assertTrue(!exists("Habit 01"))
        repeat(12) {
            if (!exists("Habit 01")) {
                swipeDown(HABITS_SCREEN_TAG)
                compose.waitForIdle()
            }
        }
        assertTrue(exists("Habit 01"))
        openMenuItem("Year")
        waitForTag(HABIT_YEAR_PAGE_TAG)
        action("Back").performClick()
        waitForNoTag(HABIT_YEAR_PAGE_TAG)
        waitForText("Habit 01")
        compose.waitForIdle()
        assertTrue("the list stays on its first page", exists("Habit 01") && !exists("Habit 12"))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun backFromTheNewHabitPageKeepsTheListsPage() {
        (1..12).forEach { makeHabit("Habit %02d".format(it)) }
        show()
        waitForText("Habit 01")
        repeat(12) { if (!exists("Habit 12")) compose.tapPageDots(compose::waitForIdle) }
        assertTrue(!exists("Habit 01"))
        compose.onNodeWithTag("taskField").performTextInput("Walk")
        action("Add").performClick()
        waitForText("New habit")
        action("Back").performClick()
        waitForGone("New habit")
        waitForText("Habit 12")
        compose.waitForIdle()
        assertTrue("the list stays on its last page", !exists("Habit 01"))
    }

    @Test
    fun untickingTheOnlyDayBeforeTheHabitWasMadeKeepsItsMonthShown() {
        val id = makeHabit("Read")
        val early = LocalDate.of(2026, 11, 20)
        tickOn(id, early)
        show()
        waitForText("Read")
        openPage("Read")
        openMonth()
        waitForText("December 2026")
        swipeDown(HABIT_MONTH_PAGE_TAG)
        waitForText("November 2026")
        day(early).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, early) == 0 }
        waitUntilOff(day(early))
        // The habit now starts on 12 December, but November stays on screen, so the tap can be undone.
        assertTrue(exists("November 2026"))
        day(early).assertIsOff()
        day(early).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { history().count(id, early) == 1 }
    }
}
