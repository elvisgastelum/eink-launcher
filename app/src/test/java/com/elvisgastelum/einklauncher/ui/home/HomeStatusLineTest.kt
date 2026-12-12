package com.elvisgastelum.einklauncher.ui.home

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.TasksOnHome
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.notifications.NotificationApp
import com.elvisgastelum.einklauncher.notifications.NotificationStatus
import com.elvisgastelum.einklauncher.notifications.NotificationStatusSource
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import com.elvisgastelum.einklauncher.ui.permissions.OptInServices
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LINE_TAG = "status_line"
private const val AREA_TAG = "status_area"

/** The day of the device check, a Friday: "Fri, Dec 11". */
private val FRIDAY: ZonedDateTime = ZonedDateTime.of(2026, 12, 11, 10, 25, 0, 0, ZoneId.of("UTC"))

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp")
class HomeStatusLineTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class FakeSource(initial: NotificationStatus) : NotificationStatusSource {
        override val status = MutableStateFlow(initial)
        val flow: MutableStateFlow<NotificationStatus> get() = status
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val now = ZonedDateTime.of(2026, 4, 12, 9, 30, 0, 0, ZoneId.of("UTC"))
    private val source = FakeSource(NotificationStatus.Unavailable)

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        context.sendStickyBroadcast(battery(100))
    }

    private fun battery(level: Int) = Intent(Intent.ACTION_BATTERY_CHANGED)
        .putExtra(BatteryManager.EXTRA_LEVEL, level)
        .putExtra(BatteryManager.EXTRA_SCALE, 100)

    private fun available(vararg counts: Pair<String, Int>) =
        NotificationStatus.Available(counts.sumOf { it.second }, counts.map { NotificationApp(it.first, 0L) }.toSet())

    private fun show(
        settings: LauncherSettings = LauncherSettings(),
        taskCounts: TaskCounts? = null,
        at: ZonedDateTime = now,
        margin: Dp = 0.dp,
        onOpenTasks: (TaskFilter) -> Unit = {},
    ) {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, textSize = settings.textSize) {
                CompositionLocalProvider(
                    LocalOptInServices provides OptInServices(source),
                ) {
                    // Home pads its content by the screen margin on both sides; [margin] stands for that padding.
                    Box(Modifier.fillMaxWidth().padding(horizontal = margin).testTag(AREA_TAG)) {
                        HomeStatusLine(
                            settings,
                            modifier = Modifier.testTag(LINE_TAG),
                            now = { at },
                            taskCounts = taskCounts,
                            onOpenTasks = onOpenTasks,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** The text of [tag] is drawn whole: no line ends in "…", no line is dropped and none runs past its box. */
    private fun assertNotCut(tag: String) {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val result = results.single()
        val ellipsized = (0 until result.lineCount).any { result.isLineEllipsized(it) }
        assertFalse("$tag is cut with an ellipsis", ellipsized)
        assertFalse("$tag has more lines than it may show", result.multiParagraph.didExceedMaxLines)
        (0 until result.lineCount).forEach {
            assertTrue("$tag line $it runs past its width", result.getLineRight(it) <= result.size.width + 0.5f)
        }
    }

    /**
     * [tags] read in order: each segment follows the one before on its line, or starts the next line at the line's left
     * edge (so no separator leads a line); every segment stays inside the area home gives the line.
     */
    private fun assertReadingOrder(tags: List<String>) {
        val area = bounds(AREA_TAG)
        val line = bounds(LINE_TAG)
        tags.forEach {
            val b = bounds(it)
            assertTrue("$it ends at ${b.right}, past the area's ${area.right}", b.right <= area.right + 0.5f)
        }
        tags.zipWithNext().forEach { (a, b) ->
            val first = bounds(a)
            val next = bounds(b)
            if (next.top < first.bottom - 0.5f) {
                assertTrue("$b follows $a on its line", next.left >= first.right - 0.5f)
            } else {
                assertEquals("$b starts its line at the left edge", line.left, next.left, 0.5f)
            }
        }
    }

    @Test
    @Config(qualifiers = "en-rUS-w417dp-h835dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `at XL on the HiBreak the whole date shows and the rest wraps to a second line in order`() {
        // The phone: 720 x 1440 px at 276 dpi, home pads 16 dp on each side. At XL the line read "Fri, De…".
        context.sendStickyBroadcast(battery(39))
        val opened = mutableListOf<TaskFilter>()
        show(
            LauncherSettings(showDate = true, textSize = TextSize.XL),
            counts,
            at = FRIDAY,
            margin = 16.dp,
        ) { opened += it }

        compose.onNodeWithTag(HOME_STATUS_DATE_TAG).assertTextEquals("Fri, Dec 11")
        assertNotCut(HOME_STATUS_DATE_TAG)
        compose.onNodeWithTag(HOME_STATUS_BATTERY_TAG).assertTextEquals("39%")
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertTextEquals("3 this week")
        assertNotCut(HOME_STATUS_TASKS_TAG)
        assertReadingOrder(listOf(HOME_STATUS_DATE_TAG, HOME_STATUS_BATTERY_TAG, HOME_STATUS_TASKS_TAG))
        val date = bounds(HOME_STATUS_DATE_TAG)
        assertTrue("the line wraps to a second line", bounds(LINE_TAG).height > date.height * 1.5f)

        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).performClick()
        compose.waitForIdle()
        assertEquals(listOf(TaskFilter.THIS_WEEK), opened)
    }

    @Test
    @Config(qualifiers = "en-rUS-w417dp-h835dp-276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `at M on the HiBreak the status line stays on one line`() {
        context.sendStickyBroadcast(battery(39))
        source.flow.value = available("a" to 3)
        show(LauncherSettings(showDate = true, textSize = TextSize.M), counts, at = FRIDAY, margin = 16.dp)

        val tags = listOf(HOME_STATUS_DATE_TAG, HOME_STATUS_BATTERY_TAG, HOME_STATUS_NOTIFICATIONS_TAG, HOME_STATUS_TASKS_TAG)
        assertNotCut(HOME_STATUS_DATE_TAG)
        assertReadingOrder(tags)
        val date = bounds(HOME_STATUS_DATE_TAG)
        tags.forEach { assertTrue("$it is on the date's line", bounds(it).top < date.bottom) }
        assertEquals(date.height, bounds(LINE_TAG).height, 1f)
    }

    private fun send(intent: Intent) {
        context.sendBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun text(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode()
        .config[SemanticsProperties.Text].joinToString("")

    @Test
    fun dateIsShownWhenOn() {
        show(LauncherSettings(showDate = true))
        assertTrue(text(HOME_STATUS_DATE_TAG), text(HOME_STATUS_DATE_TAG).contains("Sun, Apr 12"))
    }

    @Test
    fun dateIsHiddenWhenOff() {
        show(LauncherSettings(showDate = false))
        compose.onNodeWithTag(HOME_STATUS_DATE_TAG).assertDoesNotExist()
        compose.onNodeWithTag(HOME_STATUS_BATTERY_TAG).assertTextEquals("100%")
    }

    @Test
    fun batteryShowsAndUpdates() {
        show(LauncherSettings(showDate = true))
        assertTrue(text(HOME_STATUS_BATTERY_TAG).contains("100%"))
        send(battery(64))
        assertTrue(text(HOME_STATUS_BATTERY_TAG).contains("64%"))
    }

    @Test
    fun bellSpeaksTheTotal() {
        source.flow.value = available("a" to 2, "b" to 1)
        show()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertContentDescriptionEquals("3 notifications")
        source.flow.value = available("a" to 1)
        compose.waitForIdle()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertContentDescriptionEquals("1 notification")
    }

    @Test
    fun noBellAtZero() {
        source.flow.value = NotificationStatus.Available(0, emptySet())
        show()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
    }

    @Test
    fun noBellWhenUnavailable() {
        show()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
    }

    @Test
    fun noBellWhenTheCountIsOff() {
        source.flow.value = available("a" to 3)
        show(LauncherSettings(showNotificationCount = false))
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
    }

    @Test
    fun bellDisappearsWhenTheListenerUnbinds() {
        source.flow.value = available("a" to 3)
        show()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertExists()
        source.flow.value = NotificationStatus.Unavailable
        compose.waitForIdle()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
    }

    @Test
    fun changingOnlyTheAppSetKeepsTheLine() {
        source.flow.value = available("a" to 2, "b" to 1)
        var reads = 0
        var seen = -1
        compose.setContent {
            CompositionLocalProvider(
                LocalOptInServices provides OptInServices(source),
            ) {
                val total = rememberNotificationTotal().value
                SideEffect {
                    reads++
                    seen = total
                }
            }
        }
        compose.waitForIdle()
        assertEquals(3, seen)
        val before = reads

        source.flow.value = available("c" to 3)
        compose.waitForIdle()
        assertEquals(before, reads)

        source.flow.value = available("c" to 4)
        compose.waitForIdle()
        assertEquals(4, seen)
        assertTrue(reads > before)
    }

    @Test
    fun theBellDoesNotChangeTheLineHeight() {
        val settings = LauncherSettings(showDate = true, textSize = TextSize.XL)
        show(settings)
        val without = compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().size.height
        assertTrue(without > 0)
        source.flow.value = available("a" to 12)
        compose.waitForIdle()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertExists()
        assertEquals(without, compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().size.height)
    }

    @Test
    fun separatorsStayOutOfTheSpokenText() {
        source.flow.value = available("a" to 2)
        show(LauncherSettings(showDate = true))
        compose.onNodeWithTag(HOME_STATUS_BATTERY_TAG).assertTextEquals("100%")
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertContentDescriptionEquals("2 notifications")
    }

    @Test
    fun homeRedrawsDoNotCountTowardsRefresh() {
        var minutes = 0
        var flips = 0
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalOptInServices provides OptInServices(source),
                ) {
                    ProvideLauncherGestures(LauncherGestureActions()) {
                        HomeScreen(
                            favorites = emptyList(),
                            settings = LauncherSettings(firstRunDone = true),
                            onLaunch = {},
                            onLongPress = {},
                            onOpenSettings = {},
                            onClockMinute = { minutes++ },
                            onPageFlip = { flips++ },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        send(battery(80))
        send(battery(79))
        source.flow.value = available("a" to 2)
        compose.waitForIdle()
        source.flow.value = available("b" to 5)
        compose.waitForIdle()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertContentDescriptionEquals("5 notifications")
        assertEquals(0, minutes)
        assertEquals(0, flips)
    }

    private val counts = TaskCounts(all = 4, today = 2, thisWeek = 3, thisSprint = 4, thisMonth = 9)

    private fun settingsFor(period: TasksOnHome) = LauncherSettings(tasksOnHome = period)

    private fun assertCountText(period: TasksOnHome, text: String) {
        show(settingsFor(period), counts)
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertTextEquals(text)
    }

    @Test
    fun allShowsTheTaskCount() = assertCountText(TasksOnHome.ALL, "4 tasks")

    @Test
    fun todayShowsItsCount() = assertCountText(TasksOnHome.TODAY, "2 today")

    @Test
    fun thisWeekShowsItsCount() = assertCountText(TasksOnHome.THIS_WEEK, "3 this week")

    @Test
    fun thisSprintShowsItsCount() = assertCountText(TasksOnHome.THIS_SPRINT, "4 this sprint")

    @Test
    fun thisMonthShowsItsCount() = assertCountText(TasksOnHome.THIS_MONTH, "9 this month")

    @Test
    fun theDefaultPeriodIsThisWeek() {
        show(LauncherSettings(), counts)
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertTextEquals("3 this week")
    }

    @Test
    fun oneTaskIsSingular() {
        show(settingsFor(TasksOnHome.ALL), TaskCounts(1, 0, 0, 0, 0))
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertTextEquals("1 task")
    }

    @Test
    fun theCountComesLast() {
        source.flow.value = available("a" to 2)
        show(LauncherSettings(showDate = true), counts)
        val left = { tag: String -> compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.left }
        val tasks = left(HOME_STATUS_TASKS_TAG)
        assertTrue(tasks > left(HOME_STATUS_DATE_TAG))
        assertTrue(tasks > left(HOME_STATUS_BATTERY_TAG))
        assertTrue(tasks > left(HOME_STATUS_NOTIFICATIONS_TAG))
    }

    @Test
    fun nothingToDoShowsNoCountAndNoTrailingSeparator() {
        show(settingsFor(TasksOnHome.TODAY), TaskCounts(all = 4, today = 0, thisWeek = 3, thisSprint = 4, thisMonth = 9))
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertDoesNotExist()
        // Separators are silent for TalkBack, so check by bounds: the line ends where the battery ends.
        val lineRight = compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().boundsInRoot.right
        val batteryRight = compose.onNodeWithTag(HOME_STATUS_BATTERY_TAG).fetchSemanticsNode().boundsInRoot.right
        assertEquals(batteryRight, lineRight, 0.5f)
    }

    @Test
    fun offShowsNoCount() {
        show(settingsFor(TasksOnHome.OFF), counts)
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertDoesNotExist()
    }

    @Test
    fun noCountsShowNoCount() {
        show(settingsFor(TasksOnHome.ALL), null)
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertDoesNotExist()
    }

    private fun assertTapOpens(period: TasksOnHome, tab: TaskFilter) {
        val opened = mutableListOf<TaskFilter>()
        show(settingsFor(period), counts) { opened += it }
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).performClick()
        compose.waitForIdle()
        assertEquals(listOf(tab), opened)
    }

    @Test
    fun tappingTodayOpensTheTodayTab() = assertTapOpens(TasksOnHome.TODAY, TaskFilter.TODAY)

    @Test
    fun tappingThisWeekOpensTheThisWeekTab() = assertTapOpens(TasksOnHome.THIS_WEEK, TaskFilter.THIS_WEEK)

    @Test
    fun tappingAllOpensTheAllTab() = assertTapOpens(TasksOnHome.ALL, TaskFilter.ALL)

    @Test
    fun tappingThisSprintOpensTheAllTab() = assertTapOpens(TasksOnHome.THIS_SPRINT, TaskFilter.ALL)

    @Test
    fun tappingThisMonthOpensTheAllTab() = assertTapOpens(TasksOnHome.THIS_MONTH, TaskFilter.ALL)

    @Test
    fun theCountShowsAloneWhenEverythingElseIsOff() {
        // A battery intent with no level reads as unknown, so the battery segment is gone too.
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED))
        show(
            LauncherSettings(showDate = false, showNotificationCount = false, tasksOnHome = TasksOnHome.THIS_WEEK),
            counts,
        )
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertTextEquals("3 this week")
        compose.onNodeWithTag(HOME_STATUS_DATE_TAG).assertDoesNotExist()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
        compose.onNodeWithTag(HOME_STATUS_BATTERY_TAG).assertDoesNotExist()
        // Nothing comes before the count, so no separator does either: the line starts where the count starts.
        val lineLeft = compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().boundsInRoot.left
        val countLeft = compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).fetchSemanticsNode().boundsInRoot.left
        assertEquals(lineLeft, countLeft, 0.5f)
    }

    @Test
    fun theCountIsSpokenAndClickableForTalkBack() {
        show(settingsFor(TasksOnHome.THIS_WEEK), counts)
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertContentDescriptionEquals("3 open tasks this week")
        val click = compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals("Open Tasks", click.label)
    }

    @Test
    fun oneOpenTaskIsSpokenInTheSingular() {
        show(settingsFor(TasksOnHome.ALL), TaskCounts(1, 0, 0, 0, 0))
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertContentDescriptionEquals("1 open task")
    }

    @Test
    fun countTextForEveryPeriod() {
        assertEquals("4 tasks", homeTaskCountText(TasksOnHome.ALL, 4))
        assertEquals("1 task", homeTaskCountText(TasksOnHome.ALL, 1))
        assertEquals("2 today", homeTaskCountText(TasksOnHome.TODAY, 2))
        assertEquals("3 this week", homeTaskCountText(TasksOnHome.THIS_WEEK, 3))
        assertEquals("4 this sprint", homeTaskCountText(TasksOnHome.THIS_SPRINT, 4))
        assertEquals("9 this month", homeTaskCountText(TasksOnHome.THIS_MONTH, 9))
        assertNull(homeTaskCountText(TasksOnHome.OFF, 5))
        TasksOnHome.entries.forEach { assertNull(it.name, homeTaskCountText(it, 0)) }
    }

    private fun left(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.left

    private fun right(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.right

    @Test
    fun habitsLeftFollowTheTaskCountWithOneSeparator() {
        show(settingsFor(TasksOnHome.THIS_WEEK), counts.copy(habitsLeft = 2))
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertTextEquals("3 this week")
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertTextEquals("2 habits left")
        assertTrue(left(HOME_STATUS_HABITS_TAG) > right(HOME_STATUS_TASKS_TAG))
        // The gap between the task count and the habits is the same one separator as between battery and tasks.
        assertEquals(
            left(HOME_STATUS_TASKS_TAG) - right(HOME_STATUS_BATTERY_TAG),
            left(HOME_STATUS_HABITS_TAG) - right(HOME_STATUS_TASKS_TAG),
            0.5f,
        )
        assertEquals(right(HOME_STATUS_HABITS_TAG), compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().boundsInRoot.right, 0.5f)
    }

    @Test
    fun oneHabitLeftIsSingular() {
        show(settingsFor(TasksOnHome.ALL), counts.copy(habitsLeft = 1))
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertTextEquals("1 habit left")
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertContentDescriptionEquals("1 habit left today")
    }

    @Test
    fun noHabitsLeftShowNoHabitsAndNoTrailingSeparator() {
        show(settingsFor(TasksOnHome.THIS_WEEK), counts.copy(habitsLeft = 0))
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertDoesNotExist()
        val lineRight = compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().boundsInRoot.right
        assertEquals(right(HOME_STATUS_TASKS_TAG), lineRight, 0.5f)
    }

    @Test
    fun habitsLeftShowAloneAfterTheBatteryWhenNothingIsDue() {
        show(
            settingsFor(TasksOnHome.TODAY),
            TaskCounts(all = 4, today = 0, thisWeek = 3, thisSprint = 4, thisMonth = 9, habitsLeft = 2),
        )
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertDoesNotExist()
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertTextEquals("2 habits left")
        val lineRight = compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().boundsInRoot.right
        assertEquals(right(HOME_STATUS_HABITS_TAG), lineRight, 0.5f)
        assertTrue(left(HOME_STATUS_HABITS_TAG) > right(HOME_STATUS_BATTERY_TAG))
    }

    @Test
    fun offShowsNoHabitsEither() {
        show(settingsFor(TasksOnHome.OFF), counts.copy(habitsLeft = 2))
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertDoesNotExist()
    }

    @Test
    fun noCountsShowNoHabits() {
        show(settingsFor(TasksOnHome.ALL), null)
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertDoesNotExist()
    }

    @Test
    fun tappingTheHabitsOpensThePeriodsTab() {
        val opened = mutableListOf<TaskFilter>()
        show(settingsFor(TasksOnHome.TODAY), counts.copy(habitsLeft = 2)) { opened += it }
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).performClick()
        compose.waitForIdle()
        assertEquals(listOf(TaskFilter.TODAY), opened)
        val click = compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals("Open Tasks", click.label)
    }

    @Test
    fun theHabitsAreSpokenWithTodayAndTheSeparatorStaysSilent() {
        show(settingsFor(TasksOnHome.THIS_WEEK), counts.copy(habitsLeft = 2))
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertContentDescriptionEquals("2 habits left today")
        compose.onAllNodesWithText(" · ").assertCountEquals(0)
    }

    @Test
    fun withoutHabitsTheLineIsExactlyTheOldOne() {
        show(settingsFor(TasksOnHome.THIS_WEEK), TaskCounts(all = 4, today = 2, thisWeek = 3, thisSprint = 4, thisMonth = 9))
        compose.onNodeWithTag(HOME_STATUS_TASKS_TAG).assertTextEquals("3 this week")
        compose.onNodeWithTag(HOME_STATUS_HABITS_TAG).assertDoesNotExist()
    }

    @Test
    fun habitsLeftText() {
        assertEquals("2 habits left", homeHabitsLeftText(2))
        assertEquals("1 habit left", homeHabitsLeftText(1))
        assertNull(homeHabitsLeftText(0))
    }
}
