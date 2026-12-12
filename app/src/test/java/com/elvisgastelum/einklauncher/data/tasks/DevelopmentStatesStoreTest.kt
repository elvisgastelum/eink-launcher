package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.StateChange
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
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/**
 * A Development task's state in the store (MVP-127): an optional `state` on each task entry, written only for tasks that
 * have one, with Done kept as the task's `doneAt`. A file main wrote reads and rewrites unchanged. Stored names are
 * literal strings, so a renamed key or id fails here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DevelopmentStatesStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-12T10:00:00Z"))

    private val storeVersionKey = intPreferencesKey("store_version")
    private val projectsKey = stringPreferencesKey("projects")
    private val projectTasksKey = stringPreferencesKey("project_tasks")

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

    /** One project of each of the six types, as main stores them. */
    private val mainProjects = "[" + listOf(
        """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-10T10:00:00Z"}""",
        """{"id":2,"name":"Ideas","type":"simple_list","order":2,"createdAt":"2026-12-10T10:00:00Z"}""",
        """{"id":3,"name":"Food","type":"shopping","order":3,"createdAt":"2026-12-10T10:00:00Z"}""",
        """{"id":4,"name":"Trip","type":"checklist","order":4,"createdAt":"2026-12-10T10:00:00Z"}""",
        """{"id":5,"name":"Habits","type":"habit_tracker","order":5,"createdAt":"2026-12-10T10:00:00Z"}""",
        """{"id":6,"name":"Work","type":"development","order":6,"createdAt":"2026-12-10T10:00:00Z"}""",
    ).joinToString(",") + "]"

    /** An open and a done task in each project, as main's TaskCodec writes them (no state anywhere). */
    private val mainTaskEntries = listOf(
        """{"id":1,"project":1,"text":"Call the bank","priority":"high","order":1,"due":"2026-12-12"}""",
        """{"id":2,"project":1,"text":"Pay rent","priority":"medium","order":2,"doneAt":"2026-12-11T08:00:00Z"}""",
        """{"id":3,"project":2,"text":"A serif font","priority":"medium","order":3}""",
        """{"id":4,"project":2,"text":"New logo","priority":"low","order":4,"doneAt":"2026-12-11T09:00:00Z"}""",
        """{"id":5,"project":3,"text":"Milk","priority":"medium","order":5}""",
        """{"id":6,"project":3,"text":"Bread","priority":"medium","order":6,"doneAt":"2026-12-11T10:00:00Z"}""",
        """{"id":7,"project":4,"text":"Passport","priority":"medium","order":7}""",
        """{"id":8,"project":4,"text":"Tickets","priority":"medium","order":8,"doneAt":"2026-12-11T11:00:00Z"}""",
        """{"id":9,"project":5,"text":"Walk","priority":"medium","order":9}""",
        """{"id":10,"project":5,"text":"Read","priority":"medium","order":10,"doneAt":"2026-12-11T12:00:00Z"}""",
        """{"id":11,"project":6,"text":"Write the hub copy","priority":"high","order":11,"due":"2026-12-14"}""",
        """{"id":12,"project":6,"text":"Fix the page dots","priority":"medium","order":12,"doneAt":"2026-12-11T13:00:00Z"}""",
    )

    private suspend fun seedMainFile(handle: Handle) {
        handle.repo.projects.first()
        handle.store.edit {
            it[projectsKey] = mainProjects
            it[projectTasksKey] = mainTaskEntries.joinToString(",", "[", "]")
        }
    }

    private suspend fun raw(handle: Handle): Preferences = handle.store.data.first()

    private fun entries(json: String?) = JSONArray(json).let { array -> (0 until array.length()).map { array.getJSONObject(it) } }

    @Test
    fun aFileStoredByMainWithEveryTypeReadsUnchanged() = test {
        val handle = open()
        seedMainFile(handle)
        val tasks = handle.repo.tasks.first()
        assertEquals((1L..12L).toList(), tasks.map { it.id })
        assertTrue("main stored no state", tasks.all { it.state == null })
        assertEquals(
            Task(11, "Write the hub copy", TaskPriority.HIGH, LocalDate.of(2026, 12, 14), 11, null, 6L),
            tasks.single { it.id == 11L },
        )
        assertEquals(Instant.parse("2026-12-11T13:00:00Z"), tasks.single { it.id == 12L }.doneAt)
        assertEquals(6, handle.repo.projects.first().size)

        // A write rewrites every entry exactly as main stored it: no state key appears, nothing is dropped.
        handle.repo.setText(3, "A slab serif")
        val stored = raw(handle)
        val expected = mainTaskEntries.toMutableList()
        expected[2] = expected[2].replace("A serif font", "A slab serif")
        assertEquals(expected.joinToString(",", "[", "]"), stored[projectTasksKey])
        assertEquals(mainProjects, stored[projectsKey])
        assertEquals(2, stored[storeVersionKey])
    }

    @Test
    fun aStateIsStoredAsItsIdOnlyOnTasksThatHaveOne() = test {
        val handle = open()
        seedMainFile(handle)
        val added = handle.repo.add("Plan Q1", projectId = 6L, state = DevelopmentState.BACKLOG)!!
        val plain = handle.repo.add("Eggs", projectId = 3L)!!
        handle.repo.setState(11, DevelopmentState.IN_PROGRESS)

        val stored = entries(raw(handle)[projectTasksKey]).associateBy { it.getLong("id") }
        assertEquals("backlog", stored.getValue(added).getString("state"))
        assertEquals("in_progress", stored.getValue(11).getString("state"))
        assertFalse(stored.getValue(plain).has("state"))
        (1L..10L).forEach { assertFalse("task $it", stored.getValue(it).has("state")) }

        // Read back by a new start of the app.
        val reopened = TasksRepository(handle.store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val tasks = reopened.tasks.first().associateBy { it.id }
        assertEquals(DevelopmentState.BACKLOG, tasks.getValue(added).state)
        assertEquals(DevelopmentState.IN_PROGRESS, tasks.getValue(11).state)
        assertNull(tasks.getValue(plain).state)
    }

    @Test
    fun anUnknownOrMalformedStateReadsAsNoState() = test {
        val handle = open()
        handle.repo.projects.first()
        handle.store.edit {
            it[projectsKey] = mainProjects
            it[projectTasksKey] = "[" +
                """{"id":1,"project":6,"text":"Later","priority":"medium","order":1,"state":"blocked"},""" +
                """{"id":2,"project":6,"text":"Odd","priority":"medium","order":2,"state":3},""" +
                """{"id":3,"project":6,"text":"Fine","priority":"medium","order":3,"state":"in_review"}""" + "]"
        }
        val tasks = handle.repo.tasks.first()
        assertEquals(listOf(null, null, DevelopmentState.IN_REVIEW), tasks.map { it.state })
    }

    @Test
    fun aStateThisBuildCannotReadIsKeptUntilTheTaskGetsANewState() = test {
        val handle = open()
        handle.repo.projects.first()
        val stored = "[" +
            """{"id":1,"project":6,"text":"Later","priority":"medium","order":1,"state":"blocked"},""" +
            """{"id":2,"project":6,"text":"Odd","priority":"medium","order":2,"state":3},""" +
            """{"id":3,"project":6,"text":"Fine","priority":"medium","order":3,"state":"in_review"}""" + "]"
        handle.store.edit {
            it[projectsKey] = mainProjects
            it[projectTasksKey] = stored
        }

        // An edit to another task rewrites the list and keeps both values as they were stored.
        handle.repo.setText(3, "Fine print")
        assertEquals(stored.replace("\"Fine\"", "\"Fine print\""), raw(handle)[projectTasksKey])
        // The task still reads as no state, so it shows To do.
        assertNull(handle.repo.tasks.first().single { it.id == 1L }.state)

        // A state set on the task replaces the value it kept.
        handle.repo.setState(1, DevelopmentState.IN_PROGRESS)
        val entries = entries(raw(handle)[projectTasksKey]).associateBy { it.getLong("id") }
        assertEquals("in_progress", entries.getValue(1).getString("state"))
        assertEquals(3, entries.getValue(2).get("state"))
    }

    @Test
    fun movingToDoneSetsTheDoneTimeSoCompletedAndClearListSeeIt() = test {
        val handle = open()
        seedMainFile(handle)
        val change = handle.repo.setState(11, DevelopmentState.DONE)
        assertEquals(StateChange(11, null, null, DevelopmentState.DONE), change)
        val done = handle.repo.tasks.first().single { it.id == 11L }
        assertEquals(DevelopmentState.DONE, done.state)
        assertEquals(clock.now, done.doneAt)
        assertTrue(handle.repo.doneTasks.first().any { it.id == 11L })

        handle.repo.clearDone(6L)
        assertEquals(listOf<Long>(), handle.repo.tasks.first().filter { it.projectId == 6L }.map { it.id })
    }

    @Test
    fun undoPutsBackTheStoredStateAndDoneTime() = test {
        val handle = open()
        seedMainFile(handle)
        val before = raw(handle)[projectTasksKey]
        val change = handle.repo.setState(12, DevelopmentState.IN_REVIEW)!!
        assertEquals(StateChange(12, null, Instant.parse("2026-12-11T13:00:00Z"), DevelopmentState.IN_REVIEW), change)
        assertNull(handle.repo.tasks.first().single { it.id == 12L }.doneAt)
        handle.repo.undoState(change)
        assertEquals(before, raw(handle)[projectTasksKey])
    }

    @Test
    fun aStateItAlreadyShowsChangesNothing() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        store.edit {
            it[projectsKey] = mainProjects
            it[projectTasksKey] = mainTaskEntries.joinToString(",", "[", "]")
        }
        val before = store.data.first()
        assertNull(repo.setState(11, DevelopmentState.TO_DO))
        assertNull(repo.setState(12, DevelopmentState.DONE))
        assertNull(repo.setState(99, DevelopmentState.DONE))
        assertEquals(before, store.data.first())
    }

    @Test
    fun eachStateChangeAndItsUndoIsOneEdit() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        store.edit {
            it[projectsKey] = mainProjects
            it[projectTasksKey] = mainTaskEntries.joinToString(",", "[", "]")
        }
        val start = store.edits
        val change = repo.setState(11, DevelopmentState.IN_PROGRESS)!!
        assertEquals(start + 1, store.edits)
        repo.undoState(change)
        assertEquals(start + 2, store.edits)
    }

    @Test
    fun deletingADevelopmentProjectRemovesItAndEveryTaskInOneEdit() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        store.edit {
            it[projectsKey] = mainProjects
            it[projectTasksKey] = mainTaskEntries.joinToString(",", "[", "]")
        }
        repo.add("Idea", projectId = 6L, state = DevelopmentState.BACKLOG)
        repo.setState(11, DevelopmentState.IN_REVIEW)
        val start = store.edits

        repo.deleteProject(6L)

        assertEquals(start + 1, store.edits)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), repo.projects.first().map { it.id })
        val left = entries(store.data.first()[projectTasksKey])
        assertEquals((1L..10L).toList(), left.map { it.getLong("id") })
        assertEquals(mainTaskEntries.take(10).joinToString(",", "[", "]"), store.data.first()[projectTasksKey])
    }

    @Test
    fun changingTheTypeAwayAndBackKeepsEveryState() = test {
        val handle = open()
        seedMainFile(handle)
        val repo = handle.repo
        repo.add("Idea", projectId = 6L, state = DevelopmentState.BACKLOG)
        repo.setState(11, DevelopmentState.IN_REVIEW)
        repo.setState(12, DevelopmentState.IN_PROGRESS)
        val before = raw(handle)[projectTasksKey]
        val states = repo.tasks.first().filter { it.projectId == 6L }.map { it.id to it.state }

        ProjectType.entries.filter { it != ProjectType.DEVELOPMENT }.forEach { type ->
            repo.setProjectType(6L, type)
            assertEquals(type, repo.projects.first().single { it.id == 6L }.type)
            assertEquals(before, raw(handle)[projectTasksKey])
        }
        repo.setProjectType(6L, ProjectType.DEVELOPMENT)

        assertEquals(before, raw(handle)[projectTasksKey])
        assertEquals(states, repo.tasks.first().filter { it.projectId == 6L }.map { it.id to it.state })
    }

    @Test
    fun aDevelopmentTaskTickedAsASimpleListKeepsItsStateForWhenTheTypeComesBack() = test {
        val handle = open()
        seedMainFile(handle)
        val repo = handle.repo
        repo.setState(11, DevelopmentState.IN_PROGRESS)
        repo.setProjectType(6L, ProjectType.SIMPLE_LIST)
        repo.setDone(11, true)
        repo.setDone(11, false)
        repo.setProjectType(6L, ProjectType.DEVELOPMENT)
        val task = repo.tasks.first().single { it.id == 11L }
        assertEquals(DevelopmentState.IN_PROGRESS, task.state)
        assertNull(task.doneAt)
        assertEquals(Project.INBOX_ID, repo.projects.first().first().id)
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
