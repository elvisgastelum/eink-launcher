package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A habit's month page fixes past days (MVP-135): a tap ticks or unticks one day of `habit_history` in one edit, through
 * the same history writes as a tick, and a day after today changes nothing. "Today" is the calendar's, in the phone's zone.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HabitDayFixTest {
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
    private val historyKey = stringPreferencesKey("habit_history")
    private val habitsKey = stringPreferencesKey("habits")
    private val laterKey = stringPreferencesKey("a_later_key")

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private fun draft(name: String, kind: HabitKind = HabitKind.YES_NO, target: Int = 1) =
        HabitDraft(name = name, kind = kind, target = target, schedule = HabitSchedule.EveryDay, group = null)

    private fun repo(store: DataStore<Preferences>, zone: ZoneId = ZoneOffset.UTC) =
        TasksRepository(store, clock, { zone }, { Locale.UK })

    /** The real tasks file, as the app opens it. */
    private fun fileStore(): DataStore<Preferences> {
        val job = Job()
        jobs += job
        return TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb"))
    }

    @Test
    fun fixingAPastDayTicksItAndFixingItAgainUnticksItEachInOneEdit() = test {
        val store = CountingStore()
        val repo = repo(store)
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val read = repo.addHabit(habits, draft("Read"))!!
        val day = today.minusDays(2)
        var edits = store.edits

        repo.fixHabitDay(read, day)

        assertEquals(edits + 1, store.edits)
        assertEquals(mapOf(day to 1), repo.habitHistory.first().of(read))
        edits = store.edits

        repo.fixHabitDay(read, day)

        assertEquals(edits + 1, store.edits)
        // Only counts above 0 are stored: the day's entry goes, and the key with it.
        assertEquals(emptyMap<LocalDate, Int>(), repo.habitHistory.first().of(read))
        assertEquals(null, store.data.first()[historyKey])
    }

    @Test
    fun aCountHabitsPastDayTakesTheWholeTargetAndThenGoesBackToNothing() = test {
        val store = CountingStore()
        val repo = repo(store)
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val water = repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!
        // Today's taps go on today only.
        repeat(5) { repo.tickHabit(water) }
        val day = today.minusDays(1)

        repo.fixHabitDay(water, day)
        assertEquals(mapOf(day to 8, today to 5), repo.habitHistory.first().of(water))
        repo.fixHabitDay(water, day)
        assertEquals(mapOf(today to 5), repo.habitHistory.first().of(water))
        // Today fixes as any past day: a part-done day takes the target.
        repo.fixHabitDay(water, today)
        assertEquals(mapOf(today to 8), repo.habitHistory.first().of(water))
    }

    @Test
    fun aPastDayFixAndItsUndoLeaveEveryOtherStoredKeyByteForByte() = test {
        val store = fileStore()
        val repo = repo(store)
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val ideas = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        repo.add(text = "Lemon tree", projectId = ideas)
        val read = repo.addHabit(habits, draft("Read"))!!
        val water = repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!
        repo.tickHabit(read)
        repeat(3) { repo.tickHabit(water) }
        // Data this version cannot read stays as it is: a habit entry, a key from a later version and another
        // habit's days that are not dates and counts.
        val unreadableHabit = """{"id":"later","name":7}"""
        val otherDays = """"99":{"someday":1,"2026-12-01":"lots"}"""
        store.edit { prefs ->
            prefs[habitsKey] = prefs[habitsKey]!!.removeSuffix("]") + ",$unreadableHabit]"
            prefs[historyKey] = prefs[historyKey]!!.removeSuffix("}") + ",$otherDays}"
            prefs[laterKey] = "from a later version"
        }
        val before = store.data.first().asMap()

        repo.fixHabitDay(read, today.minusDays(3))

        val fixed = store.data.first().asMap()
        assertEquals(before - historyKey, fixed - historyKey)
        assertNotEquals(before[historyKey], fixed[historyKey])
        assertTrue(fixed[habitsKey].toString().endsWith(",$unreadableHabit]"))
        assertTrue(fixed[historyKey].toString().contains(otherDays))
        assertEquals("from a later version", fixed[laterKey])

        repo.fixHabitDay(read, today.minusDays(3))

        val undone = store.data.first().asMap()
        assertEquals(before, undone)
        assertTrue(undone[habitsKey].toString().endsWith(",$unreadableHabit]"))
        assertTrue(undone[historyKey].toString().contains(otherDays))
        assertEquals("from a later version", undone[laterKey])
    }

    @Test
    fun aFutureDayChangesNothing() = test {
        val store = CountingStore()
        val repo = repo(store)
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val read = repo.addHabit(habits, draft("Read"))!!
        repo.tickHabit(read)
        val before = store.data.first()
        val edits = store.edits

        repo.fixHabitDay(read, today.plusDays(1))
        repo.fixHabitDay(read, today.plusDays(40))

        assertEquals(edits, store.edits)
        assertEquals(before, store.data.first())
    }

    @Test
    fun aDayBeforeTheHabitWasMadeCanBeFixedAndMovesItsStartBack() = test {
        val repo = repo(CountingStore())
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val read = repo.addHabit(habits, draft("Read"))!!
        val earlier = today.minusDays(20)

        repo.fixHabitDay(read, earlier)

        val habit = repo.habits.first().single { it.id == read }
        assertEquals(today, habit.since)
        assertEquals(earlier, HabitStats.start(habit, repo.habitHistory.first().of(read)))
    }

    @Test
    fun todayComesFromThePhonesZone() = test {
        // 10:00 UTC on the 12th is already the 13th in Kiritimati (UTC+14): the 13th can be fixed, the 14th not.
        val ahead = CountingStore()
        val kiritimati = repo(ahead, ZoneId.of("Pacific/Kiritimati"))
        val habits = kiritimati.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val read = kiritimati.addHabit(habits, draft("Read"))!!
        kiritimati.fixHabitDay(read, today.plusDays(1))
        val edits = ahead.edits
        kiritimati.fixHabitDay(read, today.plusDays(2))
        assertEquals(edits, ahead.edits)
        assertEquals(mapOf(today.plusDays(1) to 1), kiritimati.habitHistory.first().of(read))

        // 05:00 UTC on the 12th is still the 11th in Los Angeles: the 12th is tomorrow there.
        clock.now = Instant.parse("2026-12-12T05:00:00Z")
        val behind = CountingStore()
        val losAngeles = repo(behind, ZoneId.of("America/Los_Angeles"))
        val laHabits = losAngeles.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val laRead = losAngeles.addHabit(laHabits, draft("Read"))!!
        val laEdits = behind.edits
        losAngeles.fixHabitDay(laRead, today)
        assertEquals(laEdits, behind.edits)
        losAngeles.fixHabitDay(laRead, today.minusDays(1))
        assertEquals(mapOf(today.minusDays(1) to 1), losAngeles.habitHistory.first().of(laRead))
    }

    @Test
    fun lessOneTakesOneFromTodaysCountInOneEditAndWritesNothingAtZero() = test {
        val store = CountingStore()
        val repo = repo(store)
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val water = repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!
        repeat(2) { repo.tickHabit(water) }
        val edits = store.edits

        repo.lowerHabit(water)

        assertEquals(edits + 1, store.edits)
        assertEquals(1, repo.habitHistory.first().count(water, today))
        repo.lowerHabit(water)
        assertEquals(mapOf<LocalDate, Int>(), repo.habitHistory.first().of(water))
        val before = store.data.first()

        repo.lowerHabit(water)

        // At 0 the file stays as it was.
        assertEquals(before, store.data.first())
        assertFalse(store.data.first().asMap().containsKey(historyKey))
    }

    @Test
    fun theComputersFixLandsOnlyOnAHabitOfItsHabitTrackerAsThePhonesWould() = test {
        val store = CountingStore()
        val repo = repo(store)
        val habits = repo.createProject("Habits", ProjectType.HABIT_TRACKER)!!
        val others = repo.createProject("Others", ProjectType.HABIT_TRACKER)!!
        val read = repo.addHabit(habits, draft("Read"))!!
        val water = repo.addHabit(habits, draft("Water", HabitKind.COUNT, target = 8))!!
        val day = today.minusDays(3)

        assertTrue(repo.fixHabitDayIn(projectId = habits, id = read, date = day))
        assertTrue(repo.fixHabitDayIn(projectId = habits, id = water, date = day))
        assertEquals(1, repo.habitHistory.first().count(read, day))
        assertEquals(8, repo.habitHistory.first().count(water, day))
        assertTrue(repo.fixHabitDayIn(projectId = habits, id = water, date = day))
        assertEquals(0, repo.habitHistory.first().count(water, day))
        val before = store.data.first()
        val edits = store.edits

        // Another project's id, a future day, an unknown habit, and a project that is no longer a Habit tracker.
        assertFalse(repo.fixHabitDayIn(projectId = others, id = read, date = day))
        assertFalse(repo.fixHabitDayIn(projectId = habits, id = read, date = today.plusDays(1)))
        assertFalse(repo.fixHabitDayIn(projectId = habits, id = 999L, date = day))
        repo.setProjectType(habits, ProjectType.SIMPLE_LIST)
        val listed = store.data.first()
        assertFalse(repo.fixHabitDayIn(projectId = habits, id = read, date = day))

        assertEquals(listed, store.data.first())
        assertEquals(before.asMap() - stringPreferencesKey("projects"), listed.asMap() - stringPreferencesKey("projects"))
        // The future day is refused before any edit; the others read the file in an edit that writes nothing.
        assertEquals(edits + 4, store.edits)
    }

    /** An in-memory store, with no Inbox move, that counts its edits. */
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
