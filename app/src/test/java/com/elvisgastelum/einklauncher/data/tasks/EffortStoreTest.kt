package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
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
import java.time.ZoneOffset
import java.util.Locale

/**
 * A Development task's planned effort in the store (MVP-128): an optional `effort` on each task entry, one of 1 2 3 5 8
 * 13, written after `aisle` and only when set. A file main wrote reads and rewrites unchanged. Stored names are literal
 * strings, so a renamed key fails here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class EffortStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private val clock = Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC)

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

    private class Handle(val repo: TasksRepository, val store: DataStore<Preferences>)

    private fun open(): Handle {
        val job = Job()
        jobs += job
        val store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb"))
        return Handle(TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK }), store)
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    // A file main wrote before MVP-128: projects of every type, tasks with every optional field main knows, an
    // unreadable state, the store version and the old keys.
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
            """"doneAt":"2026-12-11T09:00:00Z","state":"done","group":"Pack","amount":3,"aisle":"Bakery"}""",
        """{"id":6,"project":6,"text":"Fix the dots","priority":"medium","order":6,"state":"someday"}""",
        """{"id":7,"project":6,"text":"Write the hub copy","priority":"medium","order":7,"state":"in_review"}""",
    )
    private val mainLegacyTasks = """[{"id":1,"text":"Pay the rent","priority":"high","order":1,"due":"2026-12-10"}]"""

    private suspend fun storeMainFile(store: DataStore<Preferences>) {
        store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = mainProjects
            it[projectTasksKey] = mainTaskEntries.joinToString(",", "[", "]")
            it[nextIdKey] = 8L
            it[nextProjectIdKey] = 7L
            it[legacyVersionKey] = 1
            it[legacyTasksKey] = mainLegacyTasks
        }
    }

    @Test
    fun aFileStoredByMainReadsWithNoEffortAndWritesBackTheSameBytes() = test {
        val handle = open()
        storeMainFile(handle.store)
        assertEquals(List(7) { null }, handle.repo.tasks.first().map { it.effort })

        handle.repo.setText(1L, "Pay the gas bill")
        handle.repo.setText(1L, "Pay the rent")

        val stored = handle.store.data.first()
        assertEquals(mainTaskEntries.joinToString(",", "[", "]"), stored[projectTasksKey])
        assertEquals(mainProjects, stored[projectsKey])
        assertEquals(2, stored[storeVersionKey])
        assertEquals(1, stored[legacyVersionKey])
        assertEquals(mainLegacyTasks, stored[legacyTasksKey])
    }

    @Test
    fun setEffortStoresItAfterAisleOnThatEntryAndNoneTakesItOut() = test {
        val handle = open()
        storeMainFile(handle.store)

        handle.repo.setEffort(7L, 5)

        val withEffort = mainTaskEntries.toMutableList()
        withEffort[6] = withEffort[6].removeSuffix("}") + ""","effort":5}"""
        assertEquals(withEffort.joinToString(",", "[", "]"), handle.store.data.first()[projectTasksKey])
        assertEquals(5, handle.repo.tasks.first().single { it.id == 7L }.effort)

        handle.repo.setEffort(7L, null)

        assertEquals(mainTaskEntries.joinToString(",", "[", "]"), handle.store.data.first()[projectTasksKey])
        assertNull(handle.repo.tasks.first().single { it.id == 7L }.effort)
    }

    @Test
    fun aTaskWithEveryOptionalFieldAndEffortRoundTripsByteForByte() = test {
        val full = """{"id":5,"project":6,"text":"Ship MVP-128","priority":"high","order":5,"due":"2026-12-12",""" +
            """"doneAt":"2026-12-11T09:00:00Z","state":"done","group":"Pack","amount":3,"aisle":"Bakery","effort":13}"""
        val task = Task(
            id = 5,
            text = "Ship MVP-128",
            priority = TaskPriority.HIGH,
            dueDate = LocalDate.of(2026, 12, 12),
            order = 5,
            doneAt = Instant.parse("2026-12-11T09:00:00Z"),
            projectId = 6,
            state = DevelopmentState.DONE,
            group = "Pack",
            amount = 3,
            aisle = "Bakery",
            effort = 13,
        )

        assertEquals("[$full]", TaskCodec.encode(listOf(task)))
        assertEquals("[$full]", TaskCodec.encodeOver("[$full]", listOf(task)))
        assertEquals(listOf(task), TaskCodec.decode("[$full]", TaskCodec.FORMAT_VERSION))

        val handle = open()
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = mainProjects
            it[projectTasksKey] = "[$full,${mainTaskEntries[0]}]"
            it[nextIdKey] = 8L
            it[nextProjectIdKey] = 7L
        }
        handle.repo.setText(1L, "Pay the gas bill")

        assertEquals(
            "[$full,${mainTaskEntries[0].replace("Pay the rent", "Pay the gas bill")}]",
            handle.store.data.first()[projectTasksKey],
        )
    }

    @Test
    fun eachPointOfTheScaleRoundTrips() {
        listOf(1, 2, 3, 5, 8, 13).forEach { points ->
            val json = """[{"id":1,"project":6,"text":"A","priority":"medium","order":1,"effort":$points}]"""
            val task = TaskCodec.decode(json, TaskCodec.FORMAT_VERSION).single()
            assertEquals(points, task.effort)
            assertEquals(json, TaskCodec.encode(listOf(task)))
        }
    }

    @Test
    fun anEffortOutOfTheScaleOrNotANumberReadsAsNoneAndTheEntryIsKept() {
        val values = listOf("0", "4", "21", "-1", "2.5", "\"3\"", "true", "null", "[5]", "{}")
        val json = values.mapIndexed { index, value ->
            """{"id":${index + 1},"project":6,"text":"T$index","priority":"medium","order":${index + 1},"effort":$value}"""
        }.joinToString(",", "[", "]")

        val tasks = TaskCodec.decode(json, TaskCodec.FORMAT_VERSION)

        assertEquals((1L..values.size).toList(), tasks.map { it.id })
        assertEquals(List(values.size) { null }, tasks.map { it.effort })
    }

    @Test
    fun aWholeNumberWrittenAsADecimalReadsAsThatPointAndAHugeNumberAsNone() {
        val entry = { id: Int, effort: String ->
            """{"id":$id,"project":6,"text":"T$id","priority":"medium","order":$id$effort}"""
        }
        val json = listOf(
            entry(1, ""","effort":3.0"""),
            entry(2, ""","effort":9007199254740997"""),
            entry(3, ""","effort":18446744073709551629"""),
        ).joinToString(",", "[", "]")

        val tasks = TaskCodec.decode(json, TaskCodec.FORMAT_VERSION)

        assertEquals(listOf(3, null, null), tasks.map { it.effort })
        // Written back as the point it reads as, or not at all.
        assertEquals(
            listOf(entry(1, ""","effort":3"""), entry(2, ""), entry(3, "")).joinToString(",", "[", "]"),
            TaskCodec.encode(tasks),
        )
    }

    @Test
    fun anUnreadableEffortIsDroppedOnTheNextWriteAndTheRestOfTheEntryIsKept() = test {
        val handle = open()
        val unreadable = """{"id":7,"project":6,"text":"Write the hub copy","priority":"medium","order":7,""" +
            """"state":"in_review","effort":4}"""
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = mainProjects
            it[projectTasksKey] = "[${mainTaskEntries[0]},$unreadable]"
            it[nextIdKey] = 8L
            it[nextProjectIdKey] = 7L
        }

        handle.repo.setText(1L, "Pay the gas bill")

        assertEquals(
            "[${mainTaskEntries[0].replace("Pay the rent", "Pay the gas bill")},${mainTaskEntries[6]}]",
            handle.store.data.first()[projectTasksKey],
        )
    }

    @Test
    fun setEffortChangesOnlyThatTaskInOneEditAndAValueOffTheScaleClearsIt() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val work = repo.createProject("Work", ProjectType.DEVELOPMENT)!!
        val copy = repo.add(text = "Write the hub copy", projectId = work)!!
        val dots = repo.add(text = "Fix the dots", projectId = work)!!
        repo.setEffort(dots, 2)
        val before = repo.tasks.first()
        val edits = store.edits

        repo.setEffort(copy, 8)

        assertEquals(edits + 1, store.edits)
        assertEquals(before.map { if (it.id == copy) it.copy(effort = 8) else it }, repo.tasks.first())

        repo.setEffort(copy, 4)

        assertNull(repo.tasks.first().single { it.id == copy }.effort)
        assertEquals(2, repo.tasks.first().single { it.id == dots }.effort)
    }

    @Test
    fun changingTheTypeAwayAndBackKeepsEffort() = test {
        val handle = open()
        storeMainFile(handle.store)
        val repo = handle.repo
        repo.setEffort(7L, 3)
        repo.setEffort(6L, 1)
        val before = handle.store.data.first()[projectTasksKey]
        val efforts = repo.tasks.first().map { it.id to it.effort }

        ProjectType.entries.filter { it != ProjectType.DEVELOPMENT }.forEach { type ->
            repo.setProjectType(6L, type)
            assertEquals(type, repo.projects.first().single { it.id == 6L }.type)
            assertEquals(before, handle.store.data.first()[projectTasksKey])
        }
        // What another type does to a task keeps its effort.
        repo.setProjectType(6L, ProjectType.SIMPLE_LIST)
        repo.setDone(7L, true)
        repo.setDone(7L, false)
        repo.setProjectType(6L, ProjectType.DEVELOPMENT)

        assertEquals(efforts, repo.tasks.first().map { it.id to it.effort })
        assertEquals(3, repo.tasks.first().single { it.id == 7L }.effort)
    }

    /** A clock a test moves on. */
    private class MovingClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    @Test
    fun effortSurvivesAStateChangeItsUndoClearDoneAndAutoClear() = test {
        val moving = MovingClock(Instant.parse("2026-12-12T10:00:00Z"))
        val repo = TasksRepository(CountingStore(), moving, { ZoneOffset.UTC }, { Locale.UK })
        val work = repo.createProject("Work", ProjectType.DEVELOPMENT)!!
        val plan = repo.add(text = "Plan", projectId = work, state = DevelopmentState.TO_DO)!!
        val ship = repo.add(text = "Ship", projectId = work, state = DevelopmentState.TO_DO)!!
        val milk = repo.add(text = "Buy milk")!!
        repo.setEffort(plan, 5)
        repo.setEffort(ship, 8)
        repo.setEffort(milk, 1)
        suspend fun task(id: Long) = repo.tasks.first().single { it.id == id }

        val started = repo.setState(plan, DevelopmentState.IN_PROGRESS)!!
        assertEquals(DevelopmentState.IN_PROGRESS, task(plan).state)
        assertEquals(5, task(plan).effort)
        val done = repo.setState(plan, DevelopmentState.DONE)!!
        assertEquals(moving.now, task(plan).doneAt)
        assertEquals(5, task(plan).effort)
        repo.undoState(done)
        assertEquals(DevelopmentState.IN_PROGRESS, task(plan).state)
        assertNull(task(plan).doneAt)
        assertEquals(5, task(plan).effort)
        repo.undoState(started)
        assertEquals(DevelopmentState.TO_DO, task(plan).state)
        assertEquals(5, task(plan).effort)

        // Clear done takes the done Inbox task; every other task keeps its effort.
        repo.setDone(milk, true)
        repo.clearDone()
        assertEquals(setOf(plan to 5, ship to 8), repo.tasks.first().map { it.id to it.effort }.toSet())

        // Auto clear, on its 7-day preset, takes an Inbox task done 8 days ago; the others keep their effort.
        val old = repo.add(text = "Post the letter")!!
        repo.setEffort(old, 2)
        repo.setDone(old, true)
        repo.setState(ship, DevelopmentState.IN_REVIEW)
        moving.now = moving.now.plus(Duration.ofDays(8))
        repo.setAutoClearEnabled(true)
        repo.runAutoClear()
        assertEquals(setOf(plan to 5, ship to 8), repo.tasks.first().map { it.id to it.effort }.toSet())
        assertEquals(DevelopmentState.IN_REVIEW, task(ship).state)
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
