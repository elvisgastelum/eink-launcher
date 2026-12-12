package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.AutoClear
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TasksRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-10T10:00:00Z"))
    private var zone: ZoneId = ZoneOffset.UTC

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private class Handle(val job: Job, val repo: TasksRepository, val store: DataStore<Preferences>)

    private fun open(file: File): Handle {
        val job = Job()
        jobs += job
        val scope = CoroutineScope(Dispatchers.IO + job)
        val store = TasksDataStore.create(scope, file)
        return Handle(job, TasksRepository(store, clock, { zone }, { Locale.UK }), store)
    }

    private fun newFile() = File(tmp.root, "tasks.preferences_pb")

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private val date = LocalDate.of(2026, 12, 10)
    private val formatKey = intPreferencesKey("store_version")
    private val tasksKey = stringPreferencesKey("project_tasks")

    @Test
    fun newStoreIsEmptyWithDefaults() = test {
        val repo = open(newFile()).repo
        assertTrue(repo.tasks.first().isEmpty())
        assertTrue(repo.doneTasks.first().isEmpty())
        assertEquals(AutoClear(), repo.autoClear.first())
        assertEquals(TaskCounts(0, 0, 0, 0, 0), repo.counts.first())
    }

    @Test
    fun addStoresMediumOpenTrimmedTask() = test {
        val repo = open(newFile()).repo
        val id = repo.add("  Buy milk  ")!!
        val task = repo.tasks.first().single()
        assertEquals(id, task.id)
        assertEquals("Buy milk", task.text)
        assertEquals(TaskPriority.MEDIUM, task.priority)
        assertNull(task.doneAt)
        assertNull(task.dueDate)
        assertNull(repo.add("  "))
        assertEquals(1, repo.tasks.first().size)
        val dated = repo.add("x", date)!!
        assertEquals(date, repo.tasks.first().first { it.id == dated }.dueDate)
    }

    @Test
    fun tasksSurviveRestart() = test {
        val file = newFile()
        val first = open(file)
        val a = first.repo.add("a")!!
        val b = first.repo.add("b", date)!!
        first.repo.add("c")
        first.repo.setPriority(a, TaskPriority.HIGH)
        first.repo.setDone(b, true)
        val before = first.repo.tasks.first()
        first.job.cancelAndJoin()

        val second = open(file)
        assertEquals(before, second.repo.tasks.first())
        assertEquals(clock.now, second.repo.tasks.first().first { it.id == b }.doneAt)
    }

    @Test
    fun writesStoreFormatVersionAndJsonArray() = test {
        val h = open(newFile())
        h.repo.add("a")
        val prefs = h.store.data.first()
        assertEquals(2, prefs[formatKey])
        assertEquals(1, JSONArray(prefs[tasksKey]).length())
    }

    @Test
    fun idsAreUniqueAndNeverReused() = test {
        val file = newFile()
        val first = open(file)
        val a = first.repo.add("a")!!
        val b = first.repo.add("b")!!
        first.repo.delete(b)
        val c = first.repo.add("c")!!
        assertEquals(setOf(a, b, c).size, 3)
        first.repo.delete(c)
        first.job.cancelAndJoin()
        val second = open(file)
        val d = second.repo.add("d")!!
        assertTrue(d !in setOf(a, b, c))
    }

    @Test
    fun setDoneStampsClockAndRestoresPlace() = test {
        val repo = open(newFile()).repo
        val a = repo.add("a")!!
        val b = repo.add("b")!!
        val c = repo.add("c")!!
        repo.setDone(b, true)
        assertEquals(clock.now, repo.tasks.first().first { it.id == b }.doneAt)
        assertEquals(listOf(a, c), repo.openTasks(TaskFilter.ALL).first().map { it.id })
        repo.setDone(b, false)
        assertEquals(listOf(a, b, c), repo.openTasks(TaskFilter.ALL).first().map { it.id })
        assertNull(repo.tasks.first().first { it.id == b }.doneAt)
    }

    @Test
    fun doneTasksListNewestFirst() = test {
        val repo = open(newFile()).repo
        val a = repo.add("a")!!
        val b = repo.add("b")!!
        repo.setDone(a, true)
        clock.now = clock.now.plusSeconds(60)
        repo.setDone(b, true)
        assertEquals(listOf(b, a), repo.doneTasks.first().map { it.id })
    }

    @Test
    fun setPriorityMovesToEndOfNewGroup() = test {
        val repo = open(newFile()).repo
        val a = repo.add("a")!!
        val b = repo.add("b")!!
        val c = repo.add("c")!!
        repo.setPriority(a, TaskPriority.HIGH)
        repo.setPriority(b, TaskPriority.HIGH)
        assertEquals(listOf(a, b, c), repo.openTasks(TaskFilter.ALL).first().map { it.id })
        repo.setPriority(a, TaskPriority.LOW)
        assertEquals(listOf(b, c, a), repo.openTasks(TaskFilter.ALL).first().map { it.id })
    }

    @Test
    fun moveSwapsWithinGroupOnly() = test {
        val repo = open(newFile()).repo
        val a = repo.add("a")!!
        val b = repo.add("b")!!
        val c = repo.add("c")!!
        repo.setPriority(c, TaskPriority.HIGH)
        // order: c (high), a, b (medium)
        repo.moveUp(a)
        assertEquals(listOf(c, a, b), repo.openTasks(TaskFilter.ALL).first().map { it.id })
        repo.moveDown(a)
        assertEquals(listOf(c, b, a), repo.openTasks(TaskFilter.ALL).first().map { it.id })
        repo.moveDown(a)
        assertEquals(listOf(c, b, a), repo.openTasks(TaskFilter.ALL).first().map { it.id })
        repo.moveUp(b)
        assertEquals(listOf(c, b, a), repo.openTasks(TaskFilter.ALL).first().map { it.id })
    }

    @Test
    fun editTextDateAndDelete() = test {
        val repo = open(newFile()).repo
        val a = repo.add("a")!!
        val b = repo.add("b")!!
        repo.setText(a, "  new  ")
        assertEquals("new", repo.tasks.first().first { it.id == a }.text)
        repo.setText(a, "   ")
        assertEquals("new", repo.tasks.first().first { it.id == a }.text)
        repo.setDueDate(a, date)
        assertEquals(date, repo.tasks.first().first { it.id == a }.dueDate)
        repo.setDueDate(a, null)
        assertNull(repo.tasks.first().first { it.id == a }.dueDate)
        repo.delete(a)
        assertEquals(listOf(b), repo.tasks.first().map { it.id })
    }

    @Test
    fun clearDoneDeletesOnlyDone() = test {
        val repo = open(newFile()).repo
        val a = repo.add("a")!!
        val b = repo.add("b")!!
        val c = repo.add("c")!!
        repo.setDone(a, true)
        repo.setDone(c, true)
        repo.clearDone()
        assertEquals(listOf(b), repo.tasks.first().map { it.id })
    }

    @Test
    fun autoClearSetting() = test {
        val file = newFile()
        val first = open(file)
        assertEquals(AutoClear(false, AutoClearDelay.SEVEN_DAYS), first.repo.autoClear.first())
        first.repo.setAutoClearEnabled(true)
        assertEquals(AutoClear(true, AutoClearDelay.SEVEN_DAYS), first.repo.autoClear.first())
        first.repo.setAutoClearEnabled(false)
        first.repo.setAutoClearDelay(AutoClearDelay.TWO_DAYS)
        assertEquals(AutoClear(true, AutoClearDelay.TWO_DAYS), first.repo.autoClear.first())
        first.repo.setAutoClearEnabled(false)
        assertEquals(AutoClear(false, AutoClearDelay.TWO_DAYS), first.repo.autoClear.first())
        first.repo.setAutoClearDelay(AutoClearDelay.TWO_DAYS)
        first.job.cancelAndJoin()
        val second = open(file)
        assertEquals(AutoClear(true, AutoClearDelay.TWO_DAYS), second.repo.autoClear.first())
    }

    /** Adds [text] and, when [doneDaysAgo] is set, marks it done that many days (24 h each) before the clock's now. */
    private suspend fun TasksRepository.addAt(text: String, doneDaysAgo: Long? = null, due: LocalDate? = null): Long {
        val now = clock.now
        if (doneDaysAgo != null) clock.now = now.minus(Duration.ofDays(doneDaysAgo))
        val id = add(text, due)!!
        if (doneDaysAgo != null) setDone(id, true)
        clock.now = now
        return id
    }

    @Test
    fun tickingAutoClearDeletesOnlyDoneTasksOlderThanTheDelayAtOnce() = test {
        val file = newFile()
        val first = open(file)
        val repo = first.repo
        repo.addAt("old done", doneDaysAgo = 8)
        repo.addAt("just expired", doneDaysAgo = 7)
        val young = repo.addAt("young done", doneDaysAgo = 6)
        val openOverdue = repo.addAt("open overdue", due = date.minusDays(30))
        val openUndated = repo.addAt("open undated")

        repo.setAutoClearEnabled(true)

        assertEquals(AutoClear(true, AutoClearDelay.SEVEN_DAYS), repo.autoClear.first())
        assertEquals(setOf(young, openOverdue, openUndated), repo.tasks.first().map { it.id }.toSet())
        first.job.cancelAndJoin()
        assertEquals(setOf(young, openOverdue, openUndated), open(file).repo.tasks.first().map { it.id }.toSet())
    }

    @Test
    fun pickingADelayDeletesDoneTasksOlderThanItAtOnce() = test {
        val repo = open(newFile()).repo
        repo.addAt("three days", doneDaysAgo = 3)
        val oneDay = repo.addAt("one day", doneDaysAgo = 1)
        val today = repo.addAt("done now", doneDaysAgo = 0)
        val openId = repo.addAt("open")

        repo.setAutoClearDelay(AutoClearDelay.TWO_DAYS)
        assertEquals(setOf(oneDay, today, openId), repo.tasks.first().map { it.id }.toSet())

        repo.setAutoClearDelay(AutoClearDelay.ONE_DAY)
        assertEquals(setOf(today, openId), repo.tasks.first().map { it.id }.toSet())
        assertEquals(AutoClear(true, AutoClearDelay.ONE_DAY), repo.autoClear.first())
    }

    @Test
    fun untickingAutoClearDeletesNothing() = test {
        val repo = open(newFile()).repo
        repo.addAt("young done", doneDaysAgo = 1)
        repo.addAt("open")
        repo.setAutoClearDelay(AutoClearDelay.TWO_DAYS)
        val before = repo.tasks.first()
        assertEquals(2, before.size)
        clock.now = clock.now.plus(Duration.ofDays(5))

        repo.setAutoClearEnabled(false)

        assertEquals(before, repo.tasks.first())
        assertEquals(AutoClear(false, AutoClearDelay.TWO_DAYS), repo.autoClear.first())
    }

    @Test
    fun lastTabIsAllOnAnEmptyStore() = test {
        assertEquals(TaskFilter.ALL, open(newFile()).repo.lastTab.first())
    }

    @Test
    fun lastTabSurvivesRestart() = test {
        val file = newFile()
        val first = open(file)
        first.repo.setLastTab(TaskFilter.TODAY)
        assertEquals(TaskFilter.TODAY, first.repo.lastTab.first())
        first.job.cancelAndJoin()
        assertEquals(TaskFilter.TODAY, open(file).repo.lastTab.first())
    }

    @Test
    fun unknownStoredLastTabReadsAll() = test {
        val handle = open(newFile())
        handle.store.edit { it[stringPreferencesKey("last_tab")] = "weekly" }
        assertEquals(TaskFilter.ALL, handle.repo.lastTab.first())
    }

    @Test
    fun setLastTabLeavesTasksAndAutoClearUnchanged() = test {
        val repo = open(newFile()).repo
        repo.add("a")
        repo.setAutoClearDelay(AutoClearDelay.TWO_DAYS)
        val tasks = repo.tasks.first()
        val autoClear = repo.autoClear.first()
        repo.setLastTab(TaskFilter.TODAY)
        assertEquals(tasks, repo.tasks.first())
        assertEquals(autoClear, repo.autoClear.first())
    }

    @Test
    fun runAutoClearDeletesExpiredDoneTasks() = test {
        val file = newFile()
        val first = open(file)
        val repo = first.repo
        val old = repo.add("old")!!
        val young = repo.add("young")!!
        val openId = repo.add("open")!!
        repo.setDone(old, true)
        clock.now = clock.now.plus(Duration.ofDays(1))
        repo.setDone(young, true)
        clock.now = clock.now.plus(Duration.ofDays(1))

        assertEquals(0, repo.runAutoClear())
        assertEquals(3, repo.tasks.first().size)

        // Turned on while nothing has expired yet; the old task expires a day later.
        clock.now = clock.now.minus(Duration.ofDays(1))
        repo.setAutoClearDelay(AutoClearDelay.TWO_DAYS)
        assertEquals(3, repo.tasks.first().size)
        clock.now = clock.now.plus(Duration.ofDays(1))
        assertEquals(1, repo.runAutoClear())
        assertEquals(listOf(young, openId), repo.tasks.first().map { it.id }.sortedBy { if (it == young) 0 else 1 })
        assertTrue(repo.tasks.first().none { it.id == old })
        assertEquals(0, repo.runAutoClear())
        first.job.cancelAndJoin()

        val second = open(file)
        assertEquals(setOf(young, openId), second.repo.tasks.first().map { it.id }.toSet())
    }

    @Test
    fun filtersAndCountsUseInjectedClockZoneAndLocale() = test {
        val repo = open(newFile()).repo
        val overdue = repo.add("overdue", date.minusDays(1))!!
        val today = repo.add("today", date)!!
        repo.add("sunday", LocalDate.of(2026, 12, 13))
        repo.add("twenty", LocalDate.of(2026, 12, 20))
        repo.add("thirty-one", LocalDate.of(2026, 12, 31))
        repo.add("undated")
        val done = repo.add("done", date)!!
        repo.setDone(done, true)

        assertEquals(TaskCounts(6, 2, 3, 4, 5), repo.counts.first())
        assertEquals(listOf(overdue, today), repo.openTasks(TaskFilter.TODAY).first().map { it.id })
        assertEquals(date, repo.calendar().today)

        zone = ZoneId.of("Pacific/Kiritimati")
        assertEquals(LocalDate.of(2026, 12, 11), repo.calendar().today)
    }

    @Test
    fun awkwardTextRoundTrips() = test {
        val file = newFile()
        val first = open(file)
        val text = "He said \"hi\" \\ path\nsecond line 😀"
        first.repo.add("  $text  ")
        first.job.cancelAndJoin()
        assertEquals(text, open(file).repo.tasks.first().single().text)
    }

    @Test
    fun malformedStoredEntriesAreRepaired() = test {
        val h = open(newFile())
        h.store.edit {
            it[tasksKey] = """
                [
                  {"id":1,"text":"valid","priority":"high","order":1,"due":"2026-12-12","future":"x"},
                  {"id":2,"order":2},
                  {"id":3,"text":"odd priority","priority":"urgent","order":3},
                  {"id":4,"text":"bad date","order":4,"due":"not-a-date"}
                ]
            """.trimIndent()
        }
        val tasks = h.repo.tasks.first()
        assertEquals(listOf(1L, 3L, 4L), tasks.map { it.id })
        assertEquals(TaskPriority.HIGH, tasks[0].priority)
        assertEquals(LocalDate.of(2026, 12, 12), tasks[0].dueDate)
        assertEquals(TaskPriority.MEDIUM, tasks[1].priority)
        assertNull(tasks[2].dueDate)
    }

    @Test
    fun notJsonReadsEmptyAndAddStillWorks() = test {
        val h = open(newFile())
        h.store.edit { it[tasksKey] = "this is not json" }
        assertTrue(h.repo.tasks.first().isEmpty())
        val id = h.repo.add("fresh")
        assertEquals(listOf(id), h.repo.tasks.first().map { it.id })
    }

    @Test
    fun runAutoClearReturnsZeroWhenTheWriteFails() = runTest {
        val seed = FakeDataStore()
        val seeded = TasksRepository(seed, clock, { zone }, { Locale.UK })
        val id = seeded.add("old")!!
        seeded.setDone(id, true)
        seeded.setAutoClearDelay(AutoClearDelay.ONE_DAY)
        clock.now = clock.now.plus(Duration.ofDays(3))

        val failing = FakeDataStore(seed.state.value, failWrites = true)
        val repo = TasksRepository(failing, clock, { zone }, { Locale.UK })
        assertEquals(0, repo.runAutoClear())
        assertEquals(1, repo.tasks.first().size)
    }

    @Test
    fun moveUpWithFilterSkipsTasksTheTabHides() = test {
        val repo = open(newFile()).repo
        val x = repo.add("x", date)!!
        val z = repo.add("z")!!
        val y = repo.add("y", date)!!
        repo.moveUp(y, TaskFilter.TODAY)
        assertEquals(listOf(y, x), repo.openTasks(TaskFilter.TODAY).first().map { it.id })
        assertEquals(listOf(y, z, x), repo.openTasks(TaskFilter.ALL).first().map { it.id })
    }

    @Test
    fun moveUpWithoutFilterSwapsWithHiddenNeighbour() = test {
        val repo = open(newFile()).repo
        val x = repo.add("x", date)!!
        val z = repo.add("z")!!
        val y = repo.add("y", date)!!
        repo.moveUp(y)
        assertEquals(listOf(x, y, z), repo.openTasks(TaskFilter.ALL).first().map { it.id })
    }

    private class SchedulerClock(
        private val scheduler: TestCoroutineScheduler,
        private val start: Instant,
        private val zone: ZoneId = ZoneOffset.UTC,
    ) : Clock() {
        override fun instant(): Instant = start.plusMillis(scheduler.currentTime)
        override fun getZone(): ZoneId = zone
        override fun withZone(zone: ZoneId): Clock = SchedulerClock(scheduler, start, zone)
    }

    private fun kotlinx.coroutines.test.TestScope.midnightRepo(store: FakeDataStore = FakeDataStore()) =
        TasksRepository(
            store,
            SchedulerClock(testScheduler, Instant.parse("2026-12-10T23:59:00Z")),
            { ZoneOffset.UTC },
            { Locale.UK },
        )

    @Test
    fun calendarsEmitAgainAtEachLocalMidnight() = runTest {
        val repo = midnightRepo()
        val days = repo.calendars.take(3).toList().map { it.today }
        assertEquals(
            listOf(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 12)),
            days,
        )
        assertEquals(60_000L + 86_400_000L, testScheduler.currentTime)
    }

    @Test
    fun countsRecomputeAfterMidnight() = runTest {
        val repo = midnightRepo()
        repo.add("tomorrow", LocalDate.of(2026, 12, 11))
        assertEquals(listOf(0, 1), repo.counts.map { it.today }.take(2).toList())
    }

    @Test
    fun habitsLeftRecomputeAfterMidnight() = runTest {
        val repo = midnightRepo()
        val habits = repo.createProject(name = "Habits", type = ProjectType.HABIT_TRACKER)!!
        val read = repo.addHabit(
            habits,
            HabitDraft(name = "Read", kind = HabitKind.YES_NO, target = 1, schedule = HabitSchedule.EveryDay, group = null),
        )!!
        repo.tickHabit(read)
        assertEquals(listOf(0, 1), repo.counts.map { it.habitsLeft }.take(2).toList())
    }

    @Test
    fun openTasksRecomputeAfterMidnight() = runTest {
        val repo = midnightRepo()
        val id = repo.add("tomorrow", LocalDate.of(2026, 12, 11))!!
        val lists = repo.openTasks(TaskFilter.TODAY).take(2).toList().map { list -> list.map { it.id } }
        assertEquals(listOf(emptyList(), listOf(id)), lists)
    }

    @Test
    fun openTasksAndCountsUseTheCurrentZoneWhenTasksChange() = runTest {
        var zone: ZoneId = ZoneOffset.UTC
        val repo = TasksRepository(
            FakeDataStore(),
            SchedulerClock(testScheduler, Instant.parse("2026-12-10T10:00:00Z")),
            { zone },
            { Locale.UK },
        )
        val lists = mutableListOf<List<Long>>()
        val counts = mutableListOf<TaskCounts>()
        backgroundScope.launch { repo.openTasks(TaskFilter.TODAY).collect { list -> lists += list.map { it.id } } }
        backgroundScope.launch { repo.counts.collect { counts += it } }
        runCurrent()

        zone = ZoneId.of("Pacific/Kiritimati")
        val id = repo.add("x", repo.calendar().today)!!
        runCurrent()

        assertEquals(listOf(id), lists.last())
        assertEquals(1, counts.last().today)
        assertTrue(testScheduler.currentTime < 60_000)
    }

    private class FakeDataStore(
        initial: Preferences = emptyPreferences(),
        private val failWrites: Boolean = false,
    ) : DataStore<Preferences> {
        val state = MutableStateFlow(initial)
        override val data: Flow<Preferences> = state
        private val mutex = Mutex()
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                if (failWrites) throw IOException("disk full")
                transform(state.value).also { state.value = it }
            }
    }
}
