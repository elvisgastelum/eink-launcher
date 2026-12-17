package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.TimerRules
import com.elvisgastelum.einklauncher.ui.tasks.development.GatedStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
import java.util.Locale

/**
 * A Development task's time spent in the store (MVP-129): an optional `minutes` (the whole minutes counted before the
 * start) and `startedAt` (while the timer runs) on each task entry, written after `effort` and only when set. A file
 * main wrote reads and rewrites unchanged; a start, a pause and a change touch only their own entries. Stored names
 * are literal strings, so a renamed key fails here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private val zone: ZoneId = ZoneId.of("Europe/Lisbon")

    /** A clock a test moves on. */
    private class MovingClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = MovingClock(Instant.parse("2026-12-12T10:00:00Z"))

    private val storeVersionKey = intPreferencesKey("store_version")
    private val projectsKey = stringPreferencesKey("projects")
    private val projectTasksKey = stringPreferencesKey("project_tasks")
    private val nextIdKey = longPreferencesKey("next_id")
    private val nextProjectIdKey = longPreferencesKey("next_project_id")
    private val legacyVersionKey = intPreferencesKey("format_version")
    private val legacyTasksKey = stringPreferencesKey("tasks")

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private class Handle(val repo: TasksRepository, val store: GatedStore, val job: Job)

    private fun open(): Handle {
        val job = Job()
        jobs += job
        val store = GatedStore(
            TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb")),
        )
        return Handle(TasksRepository(store, clock, { zone }, { Locale.UK }), store, job)
    }

    /** Closes [handle]'s store and opens the same file again, as the phone does after a restart. */
    private suspend fun restart(handle: Handle): Handle {
        handle.job.cancelAndJoin()
        return open()
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    // A file main wrote before MVP-129: projects of every type, tasks with every optional field main knows (a planned
    // effort included), an unreadable state, the store version and the old keys.
    private val mainProjects = "[" +
        """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z"},""" +
        """{"id":2,"name":"Ideas","type":"simple_list","order":2,"createdAt":"2026-12-02T08:00:00Z"},""" +
        """{"id":3,"name":"Groceries","type":"shopping","order":3,"createdAt":"2026-12-03T08:00:00Z"},""" +
        """{"id":4,"name":"Lisbon trip","type":"checklist","order":4,"createdAt":"2026-12-04T08:00:00Z",""" +
        """"date":"2026-12-20","groups":["Pack"],"lastGroup":"Pack"},""" +
        """{"id":5,"name":"Habits","type":"habit_tracker","order":5,"createdAt":"2026-12-05T08:00:00Z"},""" +
        """{"id":6,"name":"Launcher","type":"development","order":6,"createdAt":"2026-12-06T08:00:00Z"}""" +
        "]"
    private val mainTaskEntries = listOf(
        """{"id":1,"project":1,"text":"Pay the rent","priority":"high","order":1,"due":"2026-12-10"}""",
        """{"id":2,"project":2,"text":"Read Middlemarch","priority":"medium","order":2,"doneAt":"2026-12-09T07:00:00Z"}""",
        """{"id":3,"project":3,"text":"Milk","priority":"medium","order":3,"amount":2,"aisle":"Dairy"}""",
        """{"id":4,"project":4,"text":"Passport","priority":"low","order":4,"group":"Pack"}""",
        """{"id":5,"project":6,"text":"Ship MVP-128","priority":"high","order":5,"due":"2026-12-12",""" +
            """"doneAt":"2026-12-11T09:00:00Z","state":"done","group":"Pack","amount":3,"aisle":"Bakery","effort":13}""",
        """{"id":6,"project":6,"text":"Fix the dots","priority":"medium","order":6,"state":"someday"}""",
        """{"id":7,"project":6,"text":"Write the hub copy","priority":"medium","order":7,"state":"in_review"}""",
        """{"id":8,"project":6,"text":"Plan the hub","priority":"medium","order":8,"state":"to_do","effort":3}""",
        """{"id":9,"project":6,"text":"Draw the board","priority":"low","order":9,"due":"2026-12-14"}""",
    )
    private val mainLegacyTasks = """[{"id":1,"text":"Pay the rent","priority":"high","order":1,"due":"2026-12-10"}]"""

    private suspend fun storeMainFile(store: DataStore<Preferences>) {
        store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = mainProjects
            it[projectTasksKey] = mainTaskEntries.joinToString(",", "[", "]")
            it[nextIdKey] = 10L
            it[nextProjectIdKey] = 7L
            it[legacyVersionKey] = 1
            it[legacyTasksKey] = mainLegacyTasks
        }
    }

    /** Main's entries with [changed] in place of theirs, by id. */
    private fun mainEntriesWith(vararg changed: Pair<Int, String>): String {
        val byId = changed.toMap()
        return mainTaskEntries.mapIndexed { index, entry -> byId[index + 1] ?: entry }.joinToString(",", "[", "]")
    }

    /** Every key but the task list is as main wrote it. */
    private suspend fun assertOtherKeysAsMainWroteThem(store: DataStore<Preferences>) {
        val stored = store.data.first()
        assertEquals(mainProjects, stored[projectsKey])
        assertEquals(2, stored[storeVersionKey])
        assertEquals(10L, stored[nextIdKey])
        assertEquals(7L, stored[nextProjectIdKey])
        assertEquals(1, stored[legacyVersionKey])
        assertEquals(mainLegacyTasks, stored[legacyTasksKey])
        assertEquals(7, stored.asMap().size)
    }

    private suspend fun storedTasks(store: DataStore<Preferences>): String? = store.data.first()[projectTasksKey]

    private suspend fun Handle.task(id: Long): Task = repo.tasks.first().single { it.id == id }

    @Test
    fun aFileStoredByMainReadsWithNoTimeAndWritesBackTheSameBytes() = test {
        val handle = open()
        storeMainFile(handle.store)
        val tasks = handle.repo.tasks.first()
        assertEquals(List(9) { 0 }, tasks.map { it.spentMinutes })
        assertEquals(List(9) { null }, tasks.map { it.startedAt })
        assertNull(handle.repo.running.first())

        handle.repo.setText(1L, "Pay the gas bill")
        handle.repo.setText(1L, "Pay the rent")

        assertEquals(mainEntriesWith(), storedTasks(handle.store))
        assertOtherKeysAsMainWroteThem(handle.store)
    }

    @Test
    fun aTaskWithEveryOptionalFieldAndTimeRoundTripsByteForByte() = test {
        val full = """{"id":5,"project":6,"text":"Ship MVP-129","priority":"high","order":5,"due":"2026-12-12",""" +
            """"state":"in_progress","group":"Pack","amount":3,"aisle":"Bakery","effort":13,"minutes":72,""" +
            """"startedAt":"2026-12-12T09:00:00Z"}"""
        val task = Task(
            id = 5,
            text = "Ship MVP-129",
            priority = TaskPriority.HIGH,
            dueDate = LocalDate.of(2026, 12, 12),
            order = 5,
            projectId = 6,
            state = DevelopmentState.IN_PROGRESS,
            group = "Pack",
            amount = 3,
            aisle = "Bakery",
            effort = 13,
            spentMinutes = 72,
            startedAt = Instant.parse("2026-12-12T09:00:00Z"),
        )

        assertEquals("[$full]", TaskCodec.encode(listOf(task)))
        assertEquals("[$full]", TaskCodec.encodeOver("[$full]", listOf(task)))
        assertEquals(listOf(task), TaskCodec.decode("[$full]", TaskCodec.FORMAT_VERSION))

        val handle = open()
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = mainProjects
            it[projectTasksKey] = "[$full,${mainTaskEntries[0]}]"
        }
        handle.repo.setText(1L, "Pay the gas bill")

        assertEquals(
            "[$full,${mainTaskEntries[0].replace("Pay the rent", "Pay the gas bill")}]",
            storedTasks(handle.store),
        )
    }

    @Test
    fun malformedMinutesOrStartReadAsNoneAndTheEntryIsKept() {
        val entry = { id: Int, extra: String ->
            """{"id":$id,"project":6,"text":"T$id","priority":"medium","order":$id$extra}"""
        }
        val minutes = listOf("-1", "2.5", "\"3\"", "true", "null", "[5]", "{}", "1000000", "9007199254740997")
        val starts = listOf("\"yesterday\"", "5", "null", "{}", "\"2026-12-12\"")
        val json = (
            minutes.mapIndexed { index, value -> entry(index + 1, ""","minutes":$value""") } +
                starts.mapIndexed { index, value -> entry(index + 20, ""","startedAt":$value""") } +
                entry(30, ""","minutes":12.0,"startedAt":"2026-12-12T09:00:00Z"""")
            ).joinToString(",", "[", "]")

        val tasks = TaskCodec.decode(json, TaskCodec.FORMAT_VERSION)

        assertEquals((1L..9L).toList() + (20L..24L).toList() + 30L, tasks.map { it.id })
        assertEquals(List(14) { 0 } + 12, tasks.map { it.spentMinutes })
        assertEquals(List(14) { null } + Instant.parse("2026-12-12T09:00:00Z"), tasks.map { it.startedAt })
        // Written back as what it reads as: none, or the whole number.
        assertEquals(
            entry(30, ""","minutes":12,"startedAt":"2026-12-12T09:00:00Z""""),
            TaskCodec.encode(listOf(tasks.last())).removeSurrounding("[", "]"),
        )
    }

    @Test
    fun startAndPausingTheRunningTaskAreOneEditEachAndTouchOnlyTheirEntries() = test {
        val handle = open()
        storeMainFile(handle.store)
        val start = clock.now

        var writes = handle.store.writes
        handle.repo.startTimer(8L)
        assertEquals(writes + 1, handle.store.writes)
        val running8 = """{"id":8,"project":6,"text":"Plan the hub","priority":"medium","order":8,""" +
            """"state":"in_progress","effort":3,"startedAt":"2026-12-12T10:00:00Z"}"""
        assertEquals(mainEntriesWith(8 to running8), storedTasks(handle.store))
        assertEquals(8L, handle.repo.running.first()?.id)

        // Starting another pauses this one in the same edit, with its whole minutes.
        clock.now = start.plus(Duration.ofMinutes(25).plusSeconds(40))
        writes = handle.store.writes
        handle.repo.startTimer(9L)
        assertEquals(writes + 1, handle.store.writes)
        val paused8 = """{"id":8,"project":6,"text":"Plan the hub","priority":"medium","order":8,""" +
            """"state":"in_progress","effort":3,"minutes":25}"""
        val running9 = """{"id":9,"project":6,"text":"Draw the board","priority":"low","order":9,"due":"2026-12-14",""" +
            """"state":"in_progress","startedAt":"2026-12-12T10:25:40Z"}"""
        assertEquals(mainEntriesWith(8 to paused8, 9 to running9), storedTasks(handle.store))
        assertEquals(listOf(9L), handle.repo.tasks.first().filter(TimerRules::isRunning).map { it.id })

        clock.now = start.plus(Duration.ofMinutes(30))
        writes = handle.store.writes
        handle.repo.pauseTimer(9L)
        assertEquals(writes + 1, handle.store.writes)
        val paused9 = """{"id":9,"project":6,"text":"Draw the board","priority":"low","order":9,"due":"2026-12-14",""" +
            """"state":"in_progress","minutes":4}"""
        assertEquals(mainEntriesWith(8 to paused8, 9 to paused9), storedTasks(handle.store))
        assertNull(handle.repo.running.first())
        assertOtherKeysAsMainWroteThem(handle.store)
    }

    @Test
    fun minusFivePlusFiveAndSetChangeTheTotalInOneEditAndNeverGoBelowZero() = test {
        val handle = open()
        storeMainFile(handle.store)

        var writes = handle.store.writes
        handle.repo.addMinutes(8L, TimerRules.STEP_MINUTES)
        assertEquals(writes + 1, handle.store.writes)
        assertEquals(5, handle.task(8L).spentMinutes)
        handle.repo.addMinutes(8L, -TimerRules.STEP_MINUTES)
        handle.repo.addMinutes(8L, -TimerRules.STEP_MINUTES)
        assertEquals(0, handle.task(8L).spentMinutes)

        writes = handle.store.writes
        handle.repo.setMinutes(8L, 90)
        assertEquals(writes + 1, handle.store.writes)
        assertEquals(90, handle.task(8L).spentMinutes)
        val set8 = """{"id":8,"project":6,"text":"Plan the hub","priority":"medium","order":8,""" +
            """"state":"to_do","effort":3,"minutes":90}"""
        assertEquals(mainEntriesWith(8 to set8), storedTasks(handle.store))

        // Back to 0 takes the field out, so the entry is as main wrote it.
        handle.repo.setMinutes(8L, -3)
        assertEquals(mainEntriesWith(), storedTasks(handle.store))
        assertOtherKeysAsMainWroteThem(handle.store)
    }

    @Test
    fun movingToInReviewOrDoneStopsTheMinutesInTheSameEditAndUndoRunsThemAgain() = test {
        val handle = open()
        storeMainFile(handle.store)
        val start = clock.now
        handle.repo.startTimer(8L)
        clock.now = start.plus(Duration.ofMinutes(10).plusSeconds(15))

        var writes = handle.store.writes
        val review = handle.repo.setState(8L, DevelopmentState.IN_REVIEW)!!
        assertEquals(writes + 1, handle.store.writes)
        val inReview = """{"id":8,"project":6,"text":"Plan the hub","priority":"medium","order":8,""" +
            """"state":"in_review","effort":3,"minutes":10}"""
        assertEquals(mainEntriesWith(8 to inReview), storedTasks(handle.store))
        assertNull(handle.repo.running.first())

        // Undo puts it back In progress with the minutes it had, running again from the Undo (10:10:15).
        handle.repo.undoState(review)
        clock.now = start.plus(Duration.ofMinutes(20))
        assertEquals(DevelopmentState.IN_PROGRESS, handle.task(8L).state)
        assertEquals(19, TimerRules.minutes(handle.task(8L), clock.now))
        assertEquals(8L, handle.repo.running.first()?.id)

        writes = handle.store.writes
        handle.repo.setState(8L, DevelopmentState.DONE)
        assertEquals(writes + 1, handle.store.writes)
        val done = """{"id":8,"project":6,"text":"Plan the hub","priority":"medium","order":8,""" +
            """"doneAt":"2026-12-12T10:20:00Z","state":"done","effort":3,"minutes":19}"""
        assertEquals(mainEntriesWith(8 to done), storedTasks(handle.store))
        assertNull(handle.repo.running.first())
        assertOtherKeysAsMainWroteThem(handle.store)
    }

    @Test
    fun undoRunsTheMinutesAgainFromTheUndoInOneEditAndTheTimeBetweenIsNotCounted() = test {
        val handle = open()
        storeMainFile(handle.store)
        handle.repo.startTimer(8L)
        clock.now = clock.now.plus(Duration.ofMinutes(30))
        val done = handle.repo.setState(8L, DevelopmentState.DONE)!!

        // 30 minutes, Done, and Undo 14 hours later: 30 minutes, running from the Undo.
        clock.now = clock.now.plus(Duration.ofHours(14))
        val writes = handle.store.writes
        handle.repo.undoState(done)
        assertEquals(writes + 1, handle.store.writes)
        val back = """{"id":8,"project":6,"text":"Plan the hub","priority":"medium","order":8,""" +
            """"state":"in_progress","effort":3,"minutes":30,"startedAt":"2026-12-13T00:30:00Z"}"""
        assertEquals(mainEntriesWith(8 to back), storedTasks(handle.store))
        assertEquals(30, TimerRules.minutes(handle.task(8L), clock.now))
        clock.now = clock.now.plus(Duration.ofMinutes(5))
        assertEquals(35, TimerRules.minutes(handle.task(8L), clock.now))

        // An immediate Undo loses no whole minute.
        val review = handle.repo.setState(8L, DevelopmentState.IN_REVIEW)!!
        handle.repo.undoState(review)
        assertEquals(35, handle.task(8L).spentMinutes)
        assertEquals(clock.now, handle.task(8L).startedAt)
        assertOtherKeysAsMainWroteThem(handle.store)
    }

    @Test
    fun aDoneTaskHoldingAStartInTheFileReopensWithoutItAndNeverLeavesTwoTasksRunning() = test {
        val leftover = """{"id":8,"project":6,"text":"Plan the hub","priority":"medium","order":8,""" +
            """"doneAt":"2026-12-11T09:00:00Z","state":"done","effort":3,"minutes":4,"startedAt":"2026-12-11T08:00:00Z"}"""
        val handle = open()
        storeMainFile(handle.store)
        handle.store.edit { it[projectTasksKey] = mainEntriesWith(8 to leftover) }
        handle.repo.startTimer(7L)

        // Restore: open again, stopped, with its minutes; the running task is still the only one.
        handle.repo.setDone(8L, false)
        assertNull(handle.task(8L).startedAt)
        assertEquals(4, handle.task(8L).spentMinutes)
        assertEquals(listOf(7L), handle.repo.tasks.first().filter(TimerRules::isRunning).map { it.id })

        // Start task on it while Done: from now, not from the old start.
        handle.store.edit { it[projectTasksKey] = mainEntriesWith(8 to leftover) }
        handle.repo.startTimer(8L)
        assertEquals(clock.now, handle.task(8L).startedAt)
        assertEquals(4, TimerRules.minutes(handle.task(8L), clock.now))
    }

    @Test
    fun theMinutesKeepCountingAcrossARestartAndMidnight() = test {
        clock.now = Instant.parse("2026-12-12T23:50:30Z")
        val first = open()
        storeMainFile(first.store)
        first.repo.startTimer(8L)
        assertEquals(LocalDate.of(2026, 12, 12), first.repo.calendar().today)

        // The phone restarts the next day; nothing ran in between, and the stored start is all it needs.
        clock.now = Instant.parse("2026-12-13T01:15:00Z")
        val second = restart(first)

        assertEquals(LocalDate.of(2026, 12, 13), second.repo.calendar().today)
        assertEquals(8L, second.repo.running.first()?.id)
        assertEquals(84, TimerRules.minutes(second.task(8L), second.repo.now()))
        second.repo.pauseTimer(8L)
        assertEquals(84, second.task(8L).spentMinutes)
        assertNull(second.task(8L).startedAt)
    }

    @Test
    fun theHomeLineSeesOnlyARunningTaskOfADevelopmentProject() = test {
        val handle = open()
        storeMainFile(handle.store)
        handle.repo.startTimer(8L)
        assertEquals(8L, handle.repo.running.first()?.id)

        handle.repo.setProjectType(6L, ProjectType.SIMPLE_LIST)
        assertNull(handle.repo.running.first())
        handle.repo.setProjectType(6L, ProjectType.DEVELOPMENT)
        assertEquals(8L, handle.repo.running.first()?.id)

        // A start of an unknown task changes nothing stored.
        val before = storedTasks(handle.store)
        handle.repo.startTimer(99L)
        handle.repo.pauseTimer(99L)
        handle.repo.addMinutes(99L, 5)
        handle.repo.setMinutes(99L, 5)
        assertEquals(before, storedTasks(handle.store))
    }
}
