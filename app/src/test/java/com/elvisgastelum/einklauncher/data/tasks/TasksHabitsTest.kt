package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitGroup
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import java.io.File
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Habits of Habit tracker projects and their daily history in the tasks file: the stored names, what a file written
 * before habits reads as, and that project deletes and type changes keep them right. Stored names are literal strings,
 * so a renamed key fails here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TasksHabitsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    // Saturday 12 December 2026.
    private val clock = TestClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val today = LocalDate.of(2026, 12, 12)

    private val habitsKey = stringPreferencesKey("habits")
    private val historyKey = stringPreferencesKey("habit_history")
    private val nextHabitIdKey = longPreferencesKey("next_habit_id")

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private class Handle(val job: Job, val repo: TasksRepository, val store: DataStore<Preferences>)

    private fun file() = File(tmp.root, "tasks.preferences_pb")

    /** One app start on [file], with the Inbox move unless [migrate] is false. */
    private fun open(migrate: Boolean = true): Handle {
        val job = Job()
        jobs += job
        val scope = CoroutineScope(Dispatchers.IO + job)
        val store = if (migrate) {
            TasksDataStore.create(scope, file())
        } else {
            TasksDataStore.create(scope, file(), migrations = emptyList())
        }
        return Handle(job, TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK }), store)
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private fun draft(
        name: String,
        kind: HabitKind = HabitKind.YES_NO,
        target: Int = 1,
        schedule: HabitSchedule = HabitSchedule.EveryDay,
        group: HabitGroup? = null,
    ) = HabitDraft(name, kind, target, schedule, group)

    private val runDays = HabitSchedule.Days(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY))

    /** Every key a build before habits writes, with a project and a task of every type, done, dated and High ones. */
    private val mainFile: Map<Preferences.Key<*>, Any> = preferencesOf(
        intPreferencesKey("store_version") to 2,
        stringPreferencesKey("projects") to
            """[{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-10T10:00:00Z"},""" +
            """{"id":2,"name":"Ideas","type":"simple_list","order":2,"createdAt":"2026-12-10T10:00:00Z"},""" +
            """{"id":3,"name":"Groceries","type":"shopping","order":3,"createdAt":"2026-12-10T10:00:00Z"},""" +
            """{"id":4,"name":"Trip","type":"checklist","order":4,"createdAt":"2026-12-10T10:00:00Z"},""" +
            """{"id":5,"name":"Habits","type":"habit_tracker","order":5,"createdAt":"2026-12-10T10:00:00Z"},""" +
            """{"id":6,"name":"App","type":"development","order":6,"createdAt":"2026-12-10T10:00:00Z"}]""",
        stringPreferencesKey("project_tasks") to
            """[{"id":1,"project":1,"text":"Pay rent","priority":"high","order":1,"due":"2026-12-12"},""" +
            """{"id":2,"project":2,"text":"Lemon tree","priority":"medium","order":2},""" +
            """{"id":3,"project":3,"text":"Milk","priority":"medium","order":3,"doneAt":"2026-12-11T09:00:00Z"},""" +
            """{"id":4,"project":4,"text":"Passport","priority":"low","order":4},""" +
            """{"id":5,"project":5,"text":"Old item","priority":"medium","order":5},""" +
            """{"id":6,"project":6,"text":"Ship","priority":"medium","order":6,"due":"2026-12-20"}]""",
        longPreferencesKey("next_id") to 7L,
        longPreferencesKey("next_project_id") to 7L,
        booleanPreferencesKey("auto_clear") to true,
        intPreferencesKey("auto_clear_days") to 30,
        stringPreferencesKey("last_tab") to "today",
        intPreferencesKey("format_version") to 1,
        stringPreferencesKey("tasks") to """[{"id":1,"text":"Pay rent","priority":"high","order":1}]""",
    ).asMap()

    private suspend fun writeMainFile() {
        val old = open(migrate = false)
        old.store.edit { prefs ->
            @Suppress("UNCHECKED_CAST")
            mainFile.forEach { (key, value) -> prefs[key as Preferences.Key<Any>] = value }
        }
        old.job.cancelAndJoin()
    }

    private suspend fun TasksRepository.habit(id: Long): Habit = habits.first().single { it.id == id }

    @Test
    fun aFileWrittenBeforeHabitsReadsUnchangedAndHabitWritesLeaveEveryOtherKeyAsItWas() = test {
        writeMainFile()
        val handle = open()
        val repo = handle.repo
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), repo.projects.first().map { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), repo.tasks.first().map { it.id })
        assertEquals(emptyList<Habit>(), repo.habits.first())
        assertEquals(HabitHistory(), repo.habitHistory.first())
        assertEquals(mainFile, handle.store.data.first().asMap())

        val read = repo.addHabit(5, draft("Read 20 pages"))!!
        repo.tickHabit(read)

        val prefs = handle.store.data.first().asMap()
        assertEquals(mainFile, prefs - setOf(habitsKey, historyKey, nextHabitIdKey))
        // The Simple list screen's item of the Habit tracker project is still there, untouched.
        assertEquals("Old item", repo.tasks.first().single { it.projectId == 5L }.text)
    }

    @Test
    fun habitsAreStoredUnderTheirOwnKeysInEachKindAndHowOften() = test {
        val first = open()
        val habits = first.repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val read = first.repo.addHabit(habits, draft("  Read 20 pages ", group = HabitGroup.MORNING))!!
        val water = first.repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!
        val run = first.repo.addHabit(habits, draft("Run", target = 5, schedule = runDays, group = HabitGroup.EVENING))!!
        val meditate = first.repo.addHabit(habits, draft("Meditate", schedule = HabitSchedule.TimesAWeek(3)))!!
        assertEquals(listOf(1L, 2L, 3L, 4L), listOf(read, water, run, meditate))
        val stored = first.store.data.first()
        assertEquals(
            """[{"id":1,"project":$habits,"name":"Read 20 pages","kind":"yes_no","often":"every_day","group":"morning","order":1,"since":"2026-12-12"},""" +
                """{"id":2,"project":$habits,"name":"Water","kind":"count","target":8,"often":"every_day","order":2,"since":"2026-12-12"},""" +
                """{"id":3,"project":$habits,"name":"Run","kind":"yes_no","often":"days","days":[1,3,6],"group":"evening","order":3,"since":"2026-12-12"},""" +
                """{"id":4,"project":$habits,"name":"Meditate","kind":"yes_no","often":"times_a_week","times":3,"order":4,"since":"2026-12-12"}]""",
            stored[habitsKey],
        )
        assertEquals(5L, stored[nextHabitIdKey])
        first.job.cancelAndJoin()

        val second = open().repo
        assertEquals(
            listOf(
                Habit(1, habits, "Read 20 pages", HabitKind.YES_NO, 1, HabitSchedule.EveryDay, HabitGroup.MORNING, 1, today),
                Habit(2, habits, "Water", HabitKind.COUNT, 8, HabitSchedule.EveryDay, null, 2, today),
                Habit(3, habits, "Run", HabitKind.YES_NO, 1, runDays, HabitGroup.EVENING, 3, today),
                Habit(4, habits, "Meditate", HabitKind.YES_NO, 1, HabitSchedule.TimesAWeek(3), null, 4, today),
            ),
            second.habits.first(),
        )
    }

    @Test
    fun anInvalidHabitOrAMissingProjectStoresNothing() = test {
        val handle = open()
        val habits = handle.repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val before = handle.store.data.first()
        assertNull(handle.repo.addHabit(habits, draft("   ")))
        assertNull(handle.repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 0)))
        assertNull(handle.repo.addHabit(habits, draft("Run", schedule = HabitSchedule.Days(emptySet()))))
        assertNull(handle.repo.addHabit(42, draft("Read")))
        assertEquals(before, handle.store.data.first())
    }

    @Test
    fun aTickTurnsAYesOrNoDayAndAddsOneToACountAndEveryDayIsKept() = test {
        val handle = open()
        val repo = handle.repo
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val read = repo.addHabit(habits, draft("Read"))!!
        val water = repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!

        repo.tickHabit(read)
        repo.tickHabit(water)
        repo.tickHabit(water)
        assertEquals(1, repo.habitHistory.first().count(read, today))
        assertEquals(2, repo.habitHistory.first().count(water, today))
        assertEquals("""{"1":{"2026-12-12":1},"2":{"2026-12-12":2}}""", handle.store.data.first()[historyKey])

        // A second tap on a yes or no habit unticks it; an emptied day is not stored.
        repo.tickHabit(read)
        assertEquals(0, repo.habitHistory.first().count(read, today))
        assertEquals("""{"2":{"2026-12-12":2}}""", handle.store.data.first()[historyKey])

        // Ticks on later days add days; nothing is ever pruned.
        val days = 400L
        for (day in 1..days) {
            clock.now = clock.now.plus(Duration.ofDays(1))
            repo.tickHabit(read)
        }
        val kept = repo.habitHistory.first()
        assertEquals(days.toInt(), kept.of(read).size)
        assertEquals(1, kept.count(read, today.plusDays(1)))
        assertEquals(1, kept.count(read, today.plusDays(days)))
        assertEquals(2, kept.count(water, today))
    }

    @Test
    fun aTickUsesTheRepositorysDayInItsZone() = test {
        val job = Job().also { jobs += it }
        val store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), file())
        // 10:00 UTC on the 12th is already the 13th in Kiritimati (UTC+14).
        val repo = TasksRepository(store, clock, { ZoneId.of("Pacific/Kiritimati") }, { Locale.UK })
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val read = repo.addHabit(habits, draft("Read"))!!
        repo.tickHabit(read)
        assertEquals(today.plusDays(1), repo.habit(read).since)
        assertEquals(1, repo.habitHistory.first().count(read, today.plusDays(1)))
    }

    @Test
    fun deletingAHabitTrackerRemovesItsHabitsAndTheirHistoryInOneEdit() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val morning = repo.createProject("Morning", ProjectType.HABIT_TRACKER)!!
        val evening = repo.createProject("Evening", ProjectType.HABIT_TRACKER)!!
        // The deleted project holds the highest ids, so only the stored next id keeps them from coming back.
        val stretch = repo.addHabit(evening, draft("Stretch"))!!
        val read = repo.addHabit(morning, draft("Read"))!!
        val water = repo.addHabit(morning, draft("Water", HabitKind.COUNT, target = 8))!!
        listOf(read, water, stretch).forEach { repo.tickHabit(it) }
        repo.add("Old item", projectId = morning)
        val edits = store.edits

        repo.deleteProject(morning)

        assertEquals(edits + 1, store.edits)
        assertEquals(listOf(evening), repo.projects.first().map { it.id })
        assertEquals(listOf(stretch), repo.habits.first().map { it.id })
        assertEquals(setOf(stretch), repo.habitHistory.first().counts.keys)
        assertTrue(repo.tasks.first().isEmpty())
        // Ids are never given again, even after the delete.
        assertEquals(4L, repo.addHabit(evening, draft("Walk")))
    }

    @Test
    fun deletingAnotherProjectLeavesTheHabitKeysAsTheyWere() = test {
        val handle = open()
        val repo = handle.repo
        val ideas = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        repo.add("Lemon tree", projectId = ideas)
        repo.deleteProject(ideas)
        val prefs = handle.store.data.first()
        assertNull(prefs[habitsKey])
        assertNull(prefs[historyKey])
        assertNull(prefs[nextHabitIdKey])
    }

    @Test
    fun changingTheTypeAwayAndBackKeepsTheHabitsAndTheirHistory() = test {
        val handle = open()
        val repo = handle.repo
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val water = repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!
        repo.tickHabit(water)
        val before = handle.store.data.first()

        repo.setProjectType(habits, ProjectType.TO_DO)
        assertEquals(before[habitsKey], handle.store.data.first()[habitsKey])
        assertEquals(before[historyKey], handle.store.data.first()[historyKey])
        repo.setProjectType(habits, ProjectType.HABIT_TRACKER)

        val after = handle.store.data.first()
        assertEquals(before[habitsKey], after[habitsKey])
        assertEquals(before[historyKey], after[historyKey])
        assertEquals(listOf(water), repo.habits.first().map { it.id })
        assertEquals(1, repo.habitHistory.first().count(water, today))
    }

    @Test
    fun habitWritesKeepEveryStoredEntryThisBuildCannotRead() = test {
        val handle = open()
        val repo = handle.repo
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val newer = """{"id":7,"project":$habits,"name":"Sleep","kind":"timer","often":"every_day","order":1,"since":"2026-12-01"}"""
        val oddGroup = """{"id":8,"project":$habits,"name":"Walk","kind":"yes_no","often":"every_day","group":"noon","order":2,"since":"2026-12-01"}"""
        handle.store.edit {
            it[habitsKey] = "[$newer,$oddGroup]"
            it[historyKey] = """{"7":{"2026-12-11":30,"later":true},"x":[1]}"""
        }
        assertTrue(repo.habits.first().isEmpty())
        assertEquals(setOf(7L), repo.habitHistory.first().counts.keys)

        val read = repo.addHabit(habits, draft("Read"))!!
        assertTrue("$read must be above 8", read > 8)
        repo.tickHabit(read)

        val prefs = handle.store.data.first()
        val stored = prefs[habitsKey]!!
        assertTrue(stored, stored.startsWith("[$newer,$oddGroup,{\"id\":$read,"))
        assertEquals(
            """{"7":{"2026-12-11":30,"later":true},"x":[1],"$read":{"2026-12-12":1}}""",
            prefs[historyKey],
        )
    }

    @Test
    fun deletingAProjectAlsoDropsUnreadableHabitsOfItAndTheirHistory() = test {
        val handle = open()
        val repo = handle.repo
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val other = repo.createProject("Other", ProjectType.HABIT_TRACKER)!!
        val keep = """{"id":9,"project":$other,"name":"Sleep","kind":"timer","often":"every_day","order":1,"since":"2026-12-01"}"""
        handle.store.edit {
            it[habitsKey] =
                """[{"id":7,"project":$habits,"name":"Sleep","kind":"timer","often":"every_day","order":1,"since":"2026-12-01"},$keep]"""
            it[historyKey] = """{"7":{"2026-12-11":30},"9":{"2026-12-11":8}}"""
        }
        repo.deleteProject(habits)
        val prefs = handle.store.data.first()
        assertEquals("[$keep]", prefs[habitsKey])
        assertEquals("""{"9":{"2026-12-11":8}}""", prefs[historyKey])
    }

    @Test
    fun habitsLeaveTheTaskCountsAsTheyWereAndOnlyRaiseHabitsLeft() = test {
        val repo = open().repo
        repo.add("Pay rent", today)
        val counts = repo.counts.first()
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val read = repo.addHabit(habits, draft("Read"))!!
        repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))
        repo.tickHabit(read)
        // Read is done and Water is left; the task numbers are untouched.
        assertEquals(counts.copy(habitsLeft = 1), repo.counts.first())
    }

    @Test
    fun everyOtherWriteLeavesTheHabitKeysByteIdenticalWithUnreadableEntries() = test {
        val handle = open()
        val repo = handle.repo
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val todo = repo.createProject("Errands", ProjectType.TO_DO)!!
        val list = repo.createProject("Shopping", ProjectType.SIMPLE_LIST)!!
        val water = repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!
        repo.tickHabit(water)
        // Entries this build cannot read, in both keys, must come through every other write as they are.
        handle.store.edit {
            it[habitsKey] = it[habitsKey]!!.dropLast(1) + """,{"id":99,"project":$habits,"kind":"timer"},"junk"]"""
            it[historyKey] = """{"$water":{"2026-12-12":1,"x":"y"},"zz":3}"""
        }
        val before = handle.store.data.first()

        // Task edits.
        val pay = repo.add("Pay rent", projectId = todo)!!
        val milk = repo.add("Milk", projectId = list)!!
        repo.add("Old item", projectId = habits)
        repo.setText(pay, "Pay the rent")
        repo.setDone(pay, true)
        repo.setDone(milk, true)
        repo.setPriority(milk, TaskPriority.HIGH)
        repo.setDueDate(pay, today)
        repo.moveUp(milk)
        repo.moveDown(milk)
        // Clear list, here and everywhere.
        repo.clearDone(todo)
        repo.clearDone()
        // Auto clear.
        repo.setAutoClearEnabled(true)
        repo.setAutoClearDelay(AutoClearDelay.DEFAULT)
        clock.now = clock.now.plus(Duration.ofDays(400))
        repo.runAutoClear()
        // Project edits: rename, change type away and back, delete another project, create one.
        repo.renameProject(todo, "Errands 2")
        repo.setProjectType(habits, ProjectType.TO_DO)
        repo.setProjectType(habits, ProjectType.HABIT_TRACKER)
        repo.deleteProject(list)
        repo.createProject("Packing", ProjectType.CHECKLIST)
        // The last tab.
        repo.setLastTab(TaskFilter.TODAY)

        val after = handle.store.data.first()
        assertEquals(before[habitsKey], after[habitsKey])
        assertEquals(before[historyKey], after[historyKey])
        assertEquals(before[nextHabitIdKey], after[nextHabitIdKey])
    }

    @Test
    fun concurrentTicksOnACountHabitLoseNone() = test {
        val repo = open().repo
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val water = repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!
        coroutineScope { repeat(40) { launch(Dispatchers.Default) { repo.tickHabit(water) } } }
        assertEquals(40, repo.habitHistory.first().count(water, today))
    }

    private class CountingStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        var edits = 0
            private set
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                edits++
                transform(state.value).also { state.value = it }
            }
    }
}
