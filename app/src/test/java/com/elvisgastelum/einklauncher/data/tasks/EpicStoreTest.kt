package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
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
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

/**
 * Epics in the store (MVP-131): a project's `epics` and `nextEpic`, a task's `epic`, each written last and only when set.
 * A file main wrote reads and rewrites unchanged. Stored names are literal strings, so a renamed key fails here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class EpicStoreTest {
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

    // A file main wrote before MVP-131: Development projects, tasks with effort, minutes and a start.
    private val mainProjects = "[" +
        """{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z"},""" +
        """{"id":6,"name":"Launcher","type":"development","order":6,"createdAt":"2026-12-06T08:00:00Z"},""" +
        """{"id":7,"name":"Site","type":"development","order":7,"createdAt":"2026-12-07T08:00:00Z"}""" +
        "]"
    private val mainTaskEntries = listOf(
        """{"id":1,"project":1,"text":"Pay the rent","priority":"high","order":1,"due":"2026-12-10"}""",
        """{"id":2,"project":6,"text":"Ship it","priority":"high","order":2,"doneAt":"2026-12-11T09:00:00Z",""" +
            """"state":"done","effort":5,"minutes":90}""",
        """{"id":3,"project":6,"text":"Fix the dots","priority":"medium","order":3,"state":"in_progress",""" +
            """"effort":3,"minutes":4,"startedAt":"2026-12-12T09:00:00Z"}""",
        """{"id":4,"project":7,"text":"Write copy","priority":"medium","order":4,"effort":2}""",
    )
    private val mainLegacyTasks = """[{"id":1,"text":"Pay the rent","priority":"high","order":1}]"""

    private fun tasksJson(entries: List<String> = mainTaskEntries) = entries.joinToString(",", "[", "]")

    private suspend fun storeMainFile(
        store: DataStore<Preferences>,
        projects: String = mainProjects,
        tasks: String = tasksJson(),
    ) {
        store.edit {
            it[storeVersionKey] = 2
            it[projectsKey] = projects
            it[projectTasksKey] = tasks
            it[nextIdKey] = 5L
            it[nextProjectIdKey] = 8L
            it[legacyVersionKey] = 1
            it[legacyTasksKey] = mainLegacyTasks
        }
    }

    private suspend fun Handle.stored() = store.data.first()

    private suspend fun Handle.epics(projectId: Long) = repo.projects.first().single { it.id == projectId }.epics

    private suspend fun Handle.epicOf(taskId: Long) = repo.tasks.first().single { it.id == taskId }.epicId

    private suspend fun assertOtherKeysUnchanged(handle: Handle) {
        val stored = handle.stored()
        assertEquals(2, stored[storeVersionKey])
        assertEquals(1, stored[legacyVersionKey])
        assertEquals(mainLegacyTasks, stored[legacyTasksKey])
        assertEquals(8L, stored[nextProjectIdKey])
        assertEquals(5L, stored[nextIdKey])
    }

    @Test
    fun aFileStoredByMainReadsWithNoEpicsAndWritesBackTheSameBytes() = test {
        val handle = open()
        storeMainFile(handle.store)
        assertEquals(List(4) { null }, handle.repo.tasks.first().map { it.epicId })
        assertEquals(List(3) { emptyList<Epic>() }, handle.repo.projects.first().map { it.epics })

        handle.repo.setText(3L, "Fix the dot grid")
        handle.repo.setText(3L, "Fix the dots")
        handle.repo.renameProject(6L, "Launcher 2")
        handle.repo.renameProject(6L, "Launcher")

        assertEquals(tasksJson(), handle.stored()[projectTasksKey])
        assertEquals(mainProjects, handle.stored()[projectsKey])
        assertOtherKeysUnchanged(handle)
    }

    @Test
    fun createEpicStoresItLastWithTheNextIdAndLeavesEveryOtherKeyAlone() = test {
        val handle = open()
        storeMainFile(handle.store)

        assertEquals(1L, handle.repo.createEpic(6L, name = " Hub launch ", goal = " Edit files "))
        assertEquals(2L, handle.repo.createEpic(6L, name = "Dots", goal = null))

        assertEquals(
            """{"id":6,"name":"Launcher","type":"development","order":6,"createdAt":"2026-12-06T08:00:00Z",""" +
                """"epics":[{"id":1,"name":"Hub launch","goal":"Edit files"},{"id":2,"name":"Dots"}],"nextEpic":3}""",
            JSONArray(handle.stored()[projectsKey]!!).getJSONObject(1).toString(),
        )
        assertEquals(listOf(Epic(1, name = "Hub launch", goal = "Edit files"), Epic(2, "Dots")), handle.epics(6L))
        assertEquals(emptyList<Epic>(), handle.epics(7L))
        assertEquals(tasksJson(), handle.stored()[projectTasksKey])
        assertOtherKeysUnchanged(handle)
    }

    @Test
    fun aBlankNameOrAProjectThatIsGoneCreatesNothing() = test {
        val handle = open()
        storeMainFile(handle.store)

        assertNull(handle.repo.createEpic(6L, name = "   ", goal = "goal"))
        assertNull(handle.repo.createEpic(99L, name = "Hub", goal = null))

        assertEquals(mainProjects, handle.stored()[projectsKey])
        assertEquals(tasksJson(), handle.stored()[projectTasksKey])
    }

    @Test
    fun createEpicWithATaskPutsTheTaskInTheNewEpicInTheSameEdit() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val work = repo.createProject("Work", ProjectType.DEVELOPMENT)!!
        val task = repo.add(text = "Fix the dots", projectId = work)!!
        val edits = store.edits

        val id = repo.createEpic(work, name = "Dots", goal = null, taskId = task)

        assertEquals(1L, id)
        assertEquals(edits + 1, store.edits)
        assertEquals(1L, repo.tasks.first().single().epicId)
    }

    @Test
    fun editEpicChangesThatEpicsNameAndGoalOnly() = test {
        val handle = open()
        storeMainFile(handle.store)
        handle.repo.createEpic(6L, name = "Hub", goal = "Edit files")
        handle.repo.createEpic(6L, name = "Dots", goal = null)

        handle.repo.editEpic(projectId = 6L, id = 1L, name = " Hub launch ", goal = "  ")
        handle.repo.editEpic(projectId = 6L, id = 2L, name = "  ", goal = "ignored")

        assertEquals(listOf(Epic(1, name = "Hub launch", goal = null), Epic(2, name = "Dots", goal = null)), handle.epics(6L))
        assertOtherKeysUnchanged(handle)
    }

    @Test
    fun deleteEpicTakesItAndItsTasksEpicOutInOneEditAndChangesNothingElse() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val work = repo.createProject("Work", ProjectType.DEVELOPMENT)!!
        val other = repo.createProject("Other", ProjectType.DEVELOPMENT)!!
        val hub = repo.createEpic(work, name = "Hub", goal = null)!!
        val dots = repo.createEpic(work, name = "Dots", goal = null)!!
        repo.createEpic(other, name = "Hub", goal = null)
        val a = repo.add(text = "A", projectId = work, epicId = hub)!!
        val b = repo.add(text = "B", projectId = work, epicId = dots)!!
        val c = repo.add(text = "C", projectId = other, epicId = hub)!!
        repo.setEffort(a, 5)
        repo.addMinutes(a, 10)
        val before = repo.tasks.first()
        val edits = store.edits

        repo.deleteEpic(projectId = work, id = hub)

        assertEquals(edits + 1, store.edits)
        assertEquals(before.map { if (it.id == a) it.copy(epicId = null) else it }, repo.tasks.first())
        assertEquals(dots, repo.tasks.first().single { it.id == b }.epicId)
        assertEquals(hub, repo.tasks.first().single { it.id == c }.epicId)
        assertEquals(listOf(Epic(dots, "Dots")), repo.projects.first().single { it.id == work }.epics)
    }

    @Test
    fun setEpicSetsOrClearsTheEpicAndIgnoresAnEpicOfAnotherProjectOrAMissingOne() = test {
        val handle = open()
        storeMainFile(handle.store)
        handle.repo.createEpic(6L, name = "Hub", goal = null)
        handle.repo.createEpic(6L, name = "Dots", goal = null)
        handle.repo.createEpic(7L, name = "Copy", goal = null)

        handle.repo.setEpic(taskId = 3L, epicId = 1L)
        assertEquals(
            """{"id":3,"project":6,"text":"Fix the dots","priority":"medium","order":3,"state":"in_progress",""" +
                """"effort":3,"minutes":4,"startedAt":"2026-12-12T09:00:00Z","epic":1}""",
            JSONArray(handle.stored()[projectTasksKey]!!).getJSONObject(2).toString(),
        )

        handle.repo.setEpic(taskId = 3L, epicId = null)
        handle.repo.setEpic(taskId = 3L, epicId = 1L)
        handle.repo.deleteEpic(projectId = 6L, id = 1L)
        handle.repo.setEpic(taskId = 3L, epicId = 1L)
        handle.repo.setEpic(taskId = 4L, epicId = 2L)
        handle.repo.setEpic(taskId = 4L, epicId = 9L)

        assertEquals(listOf(null, null, null, null), listOf(1L, 2L, 3L, 4L).map { handle.epicOf(it) })
        assertEquals(tasksJson(), handle.stored()[projectTasksKey])
        assertOtherKeysUnchanged(handle)
    }

    @Test
    fun addStoresTheEpicOnlyWhenTheProjectListsItWhenTheEditRuns() = test {
        val handle = open()
        storeMainFile(handle.store)
        handle.repo.createEpic(6L, name = "Hub", goal = null)

        val listed = handle.repo.add(text = "In the epic", projectId = 6L, epicId = 1L)!!
        val missing = handle.repo.add(text = "Gone epic", projectId = 6L, epicId = 5L)!!
        val elsewhere = handle.repo.add(text = "Other project", projectId = 7L, epicId = 1L)!!

        assertEquals(listOf(1L, null, null), listOf(listed, missing, elsewhere).map { handle.epicOf(it) })
    }

    @Test
    fun idsAreNeverReusedNotEvenAfterReopeningTheStore() = test {
        val handle = open()
        storeMainFile(handle.store)
        assertEquals(1L, handle.repo.createEpic(6L, name = "One", goal = null))
        assertEquals(2L, handle.repo.createEpic(6L, name = "Two", goal = null))
        handle.repo.deleteEpic(projectId = 6L, id = 2L)

        assertEquals(3L, handle.repo.createEpic(6L, name = "Three", goal = null))
        handle.repo.deleteEpic(projectId = 6L, id = 3L)
        val reopened = TasksRepository(handle.store, clock, { ZoneOffset.UTC }, { Locale.UK })
        assertEquals(4L, reopened.createEpic(6L, name = "Four", goal = null))
        assertOtherKeysUnchanged(handle)
    }

    @Test
    fun aDeletedIdIsNotReusedWhenTheStoredNextEpicIsMissingMalformedOrTooLow() = test {
        val handle = open()
        listOf("", ""","nextEpic":"x"""", ""","nextEpic":2""").forEach { next ->
            storeMainFile(
                handle.store,
                projects = """[{"id":6,"name":"Work","type":"development","order":1,"createdAt":"2026-12-10T10:00:00Z",""" +
                    """"epics":[{"id":1,"name":"One"},{"id":3,"name":"Three"}]$next}]""",
            )
            assertEquals(2, handle.epics(6L).size)

            handle.repo.deleteEpic(projectId = 6L, id = 3L)

            assertEquals(next, 4L, handle.repo.createEpic(6L, name = "Four", goal = null))
        }
    }

    @Test
    fun aTaskNamingAnEpicThatDoesNotExistKeepsItAndTheNextEpicGetsAnIdAboveIt() = test {
        val handle = open()
        val entries = mainTaskEntries.toMutableList().also { it[2] = it[2].dropLast(1) + ""","epic":9}""" }
        storeMainFile(handle.store, tasks = tasksJson(entries))

        val task = handle.repo.tasks.first().single { it.id == 3L }
        assertEquals(9L, task.epicId)
        assertNull(EpicRules.epicOf(task, handle.epics(6L)))
        handle.repo.setText(3L, "Renamed")
        handle.repo.setText(3L, "Fix the dots")
        assertEquals(tasksJson(entries), handle.stored()[projectTasksKey])

        assertEquals(10L, handle.repo.createEpic(6L, name = "Hub", goal = null))
    }

    @Test
    fun anUnreadableEpicEntryKeepsItsIdOutOfReachOfTheNextEpic() = test {
        val handle = open()
        val projects = mainProjects.replace(
            """"createdAt":"2026-12-06T08:00:00Z"}""",
            """"createdAt":"2026-12-06T08:00:00Z","epics":[{"id":4,"name":" "}]}""",
        )
        storeMainFile(handle.store, projects = projects)

        assertEquals(5L, handle.repo.createEpic(6L, name = "Hub", goal = null))
    }

    @Test
    fun anEpicsTasksKeepTheirEpicWhenTheProjectTypeChangesAwayAndBack() = test {
        val handle = open()
        storeMainFile(handle.store)
        handle.repo.createEpic(6L, name = "Hub", goal = "Edit files")
        handle.repo.setEpic(taskId = 3L, epicId = 1L)
        val projects = handle.repo.projects.first()
        val tasks = handle.repo.tasks.first()

        handle.repo.setProjectType(6L, ProjectType.SIMPLE_LIST)
        assertEquals(listOf(Epic(1, name = "Hub", goal = "Edit files")), handle.epics(6L))
        assertEquals(1L, handle.epicOf(3L))
        handle.repo.setProjectType(6L, ProjectType.DEVELOPMENT)

        assertEquals(projects, handle.repo.projects.first())
        assertEquals(tasks, handle.repo.tasks.first())
    }

    @Test
    fun deletingAProjectRemovesItsEpicsWithTheEntryInOneEdit() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val work = repo.createProject("Work", ProjectType.DEVELOPMENT)!!
        val other = repo.createProject("Other", ProjectType.DEVELOPMENT)!!
        val hub = repo.createEpic(work, name = "Hub", goal = null)!!
        repo.createEpic(other, name = "Copy", goal = null)
        repo.add(text = "A", projectId = work, epicId = hub)
        val edits = store.edits

        repo.deleteProject(work)

        assertEquals(edits + 1, store.edits)
        assertEquals(null, repo.projects.first().singleOrNull { it.id == work })
        assertEquals(listOf(Epic(1, "Copy")), repo.projects.first().single { it.id == other }.epics)
        assertEquals(emptyList<Long>(), repo.tasks.first().map { it.id })
    }

    // The computer's epic writes (MVP-138): as the phone's, made only while the project is a Development one.

    @Test
    fun theComputersEpicWritesStoreWhatThePhonesDoEachInOneEdit() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val work = repo.createProject("Work", ProjectType.DEVELOPMENT)!!
        var edits = store.edits
        fun assertOneEdit() = assertEquals(++edits, store.edits)

        assertEquals(1L, repo.createDevelopmentEpic(work, name = " Hub ", goal = " Edit files "))
        assertOneEdit()
        // The phone has no rule against a repeated name, so neither has the computer.
        assertEquals(2L, repo.createDevelopmentEpic(work, name = "Hub", goal = " "))
        assertOneEdit()
        assertEquals(listOf(Epic(1, name = "Hub", goal = "Edit files"), Epic(2, "Hub")), repo.projects.first().single { it.id == work }.epics)

        val task = repo.add(text = "A", projectId = work, epicId = 2L)!!
        repo.setEffort(task, 5)
        val before = repo.tasks.first()
        edits = store.edits
        assertEquals(true, repo.editDevelopmentEpic(work, id = 2L, name = " Dots ", goal = "Round"))
        assertOneEdit()
        assertEquals(Epic(2, name = "Dots", goal = "Round"), repo.projects.first().single { it.id == work }.epics.last())
        assertEquals(before, repo.tasks.first())

        assertEquals(true, repo.deleteDevelopmentEpic(work, id = 2L))
        assertOneEdit()
        assertEquals(before.map { it.copy(epicId = null) }, repo.tasks.first())
        assertEquals("A deleted id is never given again", 3L, repo.createDevelopmentEpic(work, name = "Next", goal = null))
    }

    @Test
    fun theComputersEpicWritesStoreNothingOutsideADevelopmentProjectOrForAnEpicThatIsGone() = test {
        val handle = open()
        storeMainFile(handle.store)
        handle.repo.createEpic(6L, name = "Hub", goal = "Edit files")
        handle.repo.createEpic(7L, name = "One", goal = null)
        handle.repo.createEpic(7L, name = "Only here", goal = null)
        handle.repo.setEpic(taskId = 3L, epicId = 1L)

        suspend fun assertNothingStored(project: Long, id: Long, name: String = "New", create: Boolean = true) {
            val before = handle.stored().asMap()
            if (create) assertNull(handle.repo.createDevelopmentEpic(project, name = name, goal = null))
            assertEquals(false, handle.repo.editDevelopmentEpic(project, id = id, name = name, goal = null))
            if (name.isNotBlank()) assertEquals(false, handle.repo.deleteDevelopmentEpic(project, id = id))
            assertEquals(before, handle.stored().asMap())
        }
        assertNothingStored(project = 99L, id = 1L)
        assertNothingStored(project = 6L, id = 1L, name = "  ")
        // Another project's epic, by an id this one does not have.
        assertNothingStored(project = 6L, id = 2L, create = false)
        ProjectType.entries.filter { it != ProjectType.DEVELOPMENT }.forEach { type ->
            handle.repo.setProjectType(6L, type)
            assertNothingStored(project = 6L, id = 1L)
        }
    }

    @Test
    fun theComputersEpicWritesKeepStoredEpicsThisBuildCannotRead() = test {
        val handle = open()
        val unreadable = """{"id":4,"name":7,"later":true}"""
        val projects = mainProjects.replace(
            """"createdAt":"2026-12-06T08:00:00Z"}""",
            """"createdAt":"2026-12-06T08:00:00Z","epics":[{"id":1,"name":"Hub"},$unreadable]}""",
        )
        storeMainFile(handle.store, projects = projects)

        assertEquals(5L, handle.repo.createDevelopmentEpic(6L, name = "Dots", goal = null))
        assertEquals(true, handle.repo.editDevelopmentEpic(6L, id = 1L, name = "Hub launch", goal = null))
        assertEquals("One it cannot read is not there to edit", false, handle.repo.editDevelopmentEpic(6L, id = 4L, name = "X", goal = null))
        assertEquals(true, handle.repo.deleteDevelopmentEpic(6L, id = 5L))

        assertEquals(
            """[{"id":1,"name":"Hub launch"},$unreadable]""",
            JSONArray(handle.stored()[projectsKey]!!).getJSONObject(1).getJSONArray("epics").toString(),
        )
        assertOtherKeysUnchanged(handle)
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
