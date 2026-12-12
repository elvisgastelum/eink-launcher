package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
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
import org.json.JSONObject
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
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/**
 * A Checklist project in the store (MVP-133): its one date, its groups and the group used last on the project, each
 * step's group on the step, and Reset. Every field is optional, so a file stored before reads unchanged. Stored names
 * are literal strings, so a renamed key fails here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ChecklistStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val today = LocalDate.of(2026, 12, 12)
    private val tripDate = LocalDate.of(2026, 12, 19)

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

    private fun file() = File(tmp.root, "tasks.preferences_pb")

    /** One app start on [file]. */
    private fun open(): Handle {
        val job = Job()
        jobs += job
        val store = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), file())
        return Handle(TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK }), store)
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private suspend fun TasksRepository.project(id: Long): Project = projects.first().single { it.id == id }

    private fun entries(json: String?): List<JSONObject> {
        val array = JSONArray(json)
        return (0 until array.length()).map { array.getJSONObject(it) }
    }

    @Test
    fun aFileStoredBeforeChecklistsReadsUnchangedAndEditsWriteItsOtherEntriesBackAsTheyWere() = test {
        // Exactly what main stored before this change: projects of every type, tasks in each (a Development task with its
        // state), and the old keys.
        val storedProjects = listOf(
            """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-10T10:00:00Z"}""",
            """{"id":2,"name":"Ideas","type":"simple_list","order":2,"createdAt":"2026-12-10T10:01:00Z"}""",
            """{"id":3,"name":"Groceries","type":"shopping","order":3,"createdAt":"2026-12-10T10:02:00Z"}""",
            """{"id":4,"name":"Lisbon trip","type":"checklist","order":4,"createdAt":"2026-12-10T10:03:00Z"}""",
            """{"id":5,"name":"Habits","type":"habit_tracker","order":5,"createdAt":"2026-12-10T10:04:00Z"}""",
            """{"id":6,"name":"App","type":"development","order":6,"createdAt":"2026-12-10T10:05:00Z"}""",
        )
        val storedTasks = listOf(
            """{"id":1,"project":1,"text":"Pay the rent","priority":"high","order":1,"due":"2026-12-12"}""",
            """{"id":2,"project":2,"text":"Read Middlemarch","priority":"medium","order":2,"doneAt":"2026-12-11T08:00:00Z"}""",
            """{"id":3,"project":3,"text":"Milk","priority":"medium","order":3}""",
            """{"id":4,"project":4,"text":"Passport","priority":"medium","order":4,"doneAt":"2026-12-11T09:00:00Z"}""",
            """{"id":5,"project":5,"text":"Stretch","priority":"low","order":5}""",
            """{"id":6,"project":6,"text":"Ship it","priority":"medium","order":6,"due":"2026-12-14","state":"in_progress"}""",
        )
        val legacyTasks = """[{"id":1,"text":"Pay the rent","priority":"high","order":1}]"""
        val handle = open()
        handle.repo.projects.first()
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = storedProjects.joinToString(",", "[", "]")
            it[projectTasksKey] = storedTasks.joinToString(",", "[", "]")
            it[nextIdKey] = 7L
            it[nextProjectIdKey] = 7L
            it[legacyVersionKey] = 1
            it[legacyTasksKey] = legacyTasks
        }
        val repo = handle.repo

        val projects = repo.projects.first()
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), projects.map { it.id })
        assertEquals(ProjectType.entries.toSet(), projects.map { it.type }.toSet())
        projects.forEach { project ->
            assertNull(project.date)
            assertTrue(project.groups.isEmpty())
            assertNull(project.lastGroup)
        }
        val tasks = repo.tasks.first()
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), tasks.map { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), tasks.map { it.projectId })
        assertEquals(TaskPriority.HIGH, tasks[0].priority)
        assertEquals(today, tasks[0].dueDate)
        assertEquals(Instant.parse("2026-12-11T09:00:00Z"), tasks[3].doneAt)
        assertEquals(DevelopmentState.IN_PROGRESS, tasks[5].state)
        tasks.forEach { assertNull(it.group) }

        repo.renameProject(2, "Reading")
        repo.setDone(3, true)

        val stored = handle.store.data.first()
        val projectEntries = entries(stored[projectsKey])
        storedProjects.forEachIndexed { index, json ->
            val expected = JSONObject(json)
            if (index == 1) expected.put("name", "Reading")
            assertEquals(expected.toString(), projectEntries[index].toString())
        }
        val taskEntries = entries(stored[projectTasksKey])
        storedTasks.forEachIndexed { index, json ->
            val expected = JSONObject(json)
            if (index == 2) expected.put("doneAt", "2026-12-12T10:00:00Z")
            assertEquals(expected.toString(), taskEntries[index].toString())
        }
        assertEquals(2, stored[storeVersionKey])
        assertEquals(1, stored[legacyVersionKey])
        assertEquals(legacyTasks, stored[legacyTasksKey])
    }

    @Test
    fun aStepWithBothAStateAndAGroupIsWrittenBackByteForByte() = test {
        // A Development project changed to a Checklist keeps each task's state, and its steps then get groups: both are
        // stored, state first. One state is from a newer build ("blocked"), which this build cannot read but keeps.
        val storedTasks = listOf(
            """{"id":1,"project":1,"text":"Pay the rent","priority":"medium","order":1}""",
            """{"id":2,"project":2,"text":"Ship it","priority":"medium","order":2,"state":"in_review","group":"Release"}""",
            """{"id":3,"project":2,"text":"Write notes","priority":"low","order":3,"doneAt":"2026-12-11T08:00:00Z","state":"done","group":"Release"}""",
            """{"id":4,"project":2,"text":"Fix the build","priority":"high","order":4,"state":"blocked","group":"Before"}""",
        )
        val handle = open()
        handle.repo.projects.first()
        handle.store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = """[{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-10T10:00:00Z"},""" +
                """{"id":2,"name":"Release","type":"checklist","order":2,"createdAt":"2026-12-10T10:01:00Z",""" +
                """"groups":["Before","Release"]}]"""
            it[projectTasksKey] = storedTasks.joinToString(",", "[", "]")
            it[nextIdKey] = 5L
            it[nextProjectIdKey] = 3L
        }
        val tasks = handle.repo.tasks.first()
        assertEquals(listOf(DevelopmentState.IN_REVIEW, DevelopmentState.DONE, null), tasks.drop(1).map { it.state })
        assertEquals(listOf("Release", "Release", "Before"), tasks.drop(1).map { it.group })

        // An edit of another task rewrites every entry through encodeOver.
        handle.repo.setDone(1, true)

        val written = handle.store.data.first()[projectTasksKey]
        val expected = listOf(storedTasks[0].dropLast(1) + ""","doneAt":"2026-12-12T10:00:00Z"}""") + storedTasks.drop(1)
        assertEquals(expected.joinToString(",", "[", "]"), written)

        // And both read back the same after a restart.
        jobs.forEach { it.cancelAndJoin() }
        val again = open().repo.tasks.first()
        assertEquals(tasks.drop(1), again.drop(1))
    }

    @Test
    fun theDateTheGroupsAndTheGroupUsedLastAreStoredOnTheProjectAndSurviveARestart() = test {
        val first = open()
        val trip = first.repo.createProject("Lisbon trip", ProjectType.CHECKLIST)!!
        first.repo.setProjectDate(trip, tripDate)
        first.repo.addGroup(trip, "Before you go")
        first.repo.addGroup(trip, "Pack")
        first.repo.useGroup(trip, "Before you go")

        val entry = entries(first.store.data.first()[projectsKey]).single { it.getLong("id") == trip }
        assertEquals("2026-12-19", entry.getString("date"))
        assertEquals("""["Before you go","Pack"]""", entry.getJSONArray("groups").toString())
        assertEquals("Before you go", entry.getString("lastGroup"))
        jobs.forEach { it.cancelAndJoin() }

        val project = open().repo.project(trip)
        assertEquals(tripDate, project.date)
        assertEquals(listOf("Before you go", "Pack"), project.groups)
        assertEquals("Before you go", project.lastGroup)
    }

    @Test
    fun clearingTheDateRemovesItFromTheStoredProject() = test {
        val handle = open()
        val trip = handle.repo.createProject("Lisbon trip", ProjectType.CHECKLIST)!!
        handle.repo.setProjectDate(trip, tripDate)

        handle.repo.setProjectDate(trip, null)

        assertNull(handle.repo.project(trip).date)
        assertFalse(entries(handle.store.data.first()[projectsKey]).single { it.getLong("id") == trip }.has("date"))
    }

    @Test
    fun addPutsTheStepInTheGivenGroupAndAStepWithoutOneStoresNoGroup() = test {
        val handle = open()
        val trip = handle.repo.createProject("Lisbon trip", ProjectType.CHECKLIST)!!
        handle.repo.addGroup(trip, "Pack")

        val passport = handle.repo.add("Passport", projectId = trip, group = "Pack")!!
        val tickets = handle.repo.add("Tickets", projectId = trip)!!

        val tasks = handle.repo.tasks.first()
        assertEquals("Pack", tasks.single { it.id == passport }.group)
        assertNull(tasks.single { it.id == tickets }.group)
        val stored = entries(handle.store.data.first()[projectTasksKey])
        assertEquals("Pack", stored.single { it.getLong("id") == passport }.getString("group"))
        assertFalse(stored.single { it.getLong("id") == tickets }.has("group"))
    }

    @Test
    fun resetUnticksEveryStepOfTheChecklistOnlyInOneEditAndDeletesNothing() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val inbox = repo.createProject("Inbox", ProjectType.TO_DO)!!
        val paid = repo.add("Pay the rent", projectId = inbox)!!
        repo.setDone(paid, true)
        val trip = repo.createProject("Lisbon trip", ProjectType.CHECKLIST)!!
        repo.addGroup(trip, "Pack")
        val passport = repo.add("Passport", projectId = trip, group = "Pack")!!
        val charger = repo.add("Charger", projectId = trip, group = "Pack")!!
        repo.add("Water the plants", projectId = trip)
        repo.setDone(passport, true)
        repo.setDone(charger, true)
        val before = repo.tasks.first()
        val edits = store.edits

        repo.resetChecklist(trip)

        assertEquals(edits + 1, store.edits)
        val after = repo.tasks.first()
        assertEquals(before.map { it.id }, after.map { it.id })
        assertTrue(after.filter { it.projectId == trip }.none { it.isDone })
        assertEquals(before.map { it.copy(doneAt = if (it.projectId == trip) null else it.doneAt) }, after)
        assertTrue(after.single { it.id == paid }.isDone)
    }

    @Test
    fun deletingAChecklistRemovesItsDateGroupsAndStepsInOneEdit() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val inbox = repo.createProject("Inbox", ProjectType.TO_DO)!!
        val rent = repo.add("Pay the rent", projectId = inbox)!!
        val trip = repo.createProject("Lisbon trip", ProjectType.CHECKLIST)!!
        repo.setProjectDate(trip, tripDate)
        repo.addGroup(trip, "Pack")
        repo.add("Passport", projectId = trip, group = "Pack")
        val edits = store.edits

        repo.deleteProject(trip)

        assertEquals(edits + 1, store.edits)
        assertEquals(listOf(inbox), repo.projects.first().map { it.id })
        assertEquals(listOf(rent), repo.tasks.first().map { it.id })
        val stored = store.data.first()
        listOf(stored[projectsKey], stored[projectTasksKey]).forEach { json ->
            assertFalse(json!!.contains("Pack"))
            assertFalse(json.contains("2026-12-19"))
            assertFalse(json.contains("Passport"))
        }
    }

    @Test
    fun changingTheTypeAwayAndBackKeepsTheGroupsTheDateAndEveryStepsGroup() = test {
        val handle = open()
        val repo = handle.repo
        val trip = repo.createProject("Lisbon trip", ProjectType.CHECKLIST)!!
        repo.setProjectDate(trip, tripDate)
        repo.addGroup(trip, "Before you go")
        repo.addGroup(trip, "Pack")
        val hotel = repo.add("Book the hotel", projectId = trip, group = "Before you go")!!
        repo.add("Passport", projectId = trip, group = "Pack")
        repo.setDone(hotel, true)
        val project = repo.project(trip)
        val steps = repo.tasks.first()
        val storedSteps = handle.store.data.first()[projectTasksKey]

        ProjectType.entries.filter { it != ProjectType.CHECKLIST }.forEach { type ->
            repo.setProjectType(trip, type)
            assertEquals(project.copy(type = type), repo.project(trip))
            assertEquals(steps, repo.tasks.first())
            assertEquals(storedSteps, handle.store.data.first()[projectTasksKey])

            repo.setProjectType(trip, ProjectType.CHECKLIST)
            assertEquals(project, repo.project(trip))
            assertEquals(steps, repo.tasks.first())
            assertEquals(storedSteps, handle.store.data.first()[projectTasksKey])
        }
    }

    @Test
    fun checklistStepsStayOutOfTheHomeCountAndAutoClear() = test {
        val handle = open()
        val repo = handle.repo
        val trip = repo.createProject("Lisbon trip", ProjectType.CHECKLIST)!!
        repo.addGroup(trip, "Pack")
        repo.add("Passport", today, trip, group = "Pack")
        val packed = repo.add("Charger", projectId = trip, group = "Pack")!!
        repo.setDone(packed, true)
        val before = repo.counts.first()
        clock.now = clock.now.plus(Duration.ofDays(30))

        repo.setAutoClearDelay(AutoClearDelay.ONE_DAY)

        assertTrue(repo.tasks.first().single { it.id == packed }.isDone)
        assertEquals(before, repo.counts.first())
        assertEquals(TaskCounts(all = 0, today = 0, thisWeek = 0, thisSprint = 0, thisMonth = 0), repo.counts.first())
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
