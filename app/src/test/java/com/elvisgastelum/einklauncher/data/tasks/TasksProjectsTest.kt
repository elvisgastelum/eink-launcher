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
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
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
 * Projects in the store: making, renaming, retyping and deleting them, and which tasks the home and LAN hub counts and
 * auto clear see. Stored names are literal strings, so a renamed key fails here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TasksProjectsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-10T10:00:00Z"))
    private val today = LocalDate.of(2026, 12, 10)

    private val storeVersionKey = intPreferencesKey("store_version")
    private val projectsKey = stringPreferencesKey("projects")
    private val projectTasksKey = stringPreferencesKey("project_tasks")
    private val nextProjectIdKey = longPreferencesKey("next_project_id")
    private val legacyVersionKey = intPreferencesKey("format_version")
    private val legacyTasksKey = stringPreferencesKey("tasks")

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private class Handle(val job: Job, val repo: TasksRepository, val store: DataStore<Preferences>)

    private fun file() = File(tmp.root, "tasks.preferences_pb")

    /** One app start on [file], with the Inbox move unless [migrate] is false (as the build before projects). */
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

    private suspend fun TasksRepository.project(id: Long): Project? = projects.first().firstOrNull { it.id == id }

    @Test
    fun createProjectStoresEachOfTheSixTypesAfterTheLastWithItsOwnId() = test {
        val repo = open().repo
        val made = ProjectType.entries.map { type -> type to repo.createProject("  ${type.name} list  ", type)!! }
        val projects = repo.projects.first()
        assertEquals(listOf(Project.INBOX_ID) + made.map { it.second }, projects.map { it.id })
        made.forEach { (type, id) ->
            val project = projects.single { it.id == id }
            assertEquals(type, project.type)
            assertEquals("${type.name} list", project.name)
            assertEquals(clock.now, project.createdAt)
        }
        assertEquals(projects.map { it.order }.sorted(), projects.map { it.order })
        assertEquals(projects.size, projects.map { it.order }.toSet().size)
        assertEquals(projects.size, projects.map { it.id }.toSet().size)
    }

    @Test
    fun aBlankNameMakesNoProject() = test {
        val repo = open().repo
        assertNull(repo.createProject("   ", ProjectType.TO_DO))
        assertEquals(listOf(Project.INBOX_ID), repo.projects.first().map { it.id })
    }

    @Test
    fun projectIdsAreNeverReusedEvenAfterDeleteAndRestart() = test {
        val first = open()
        val a = first.repo.createProject("A", ProjectType.SIMPLE_LIST)!!
        first.repo.deleteProject(a)
        first.job.cancelAndJoin()

        val second = open()
        val b = second.repo.createProject("B", ProjectType.SIMPLE_LIST)!!
        assertTrue("$b must be above $a", b > a)
        assertEquals(b + 1, second.store.data.first()[nextProjectIdKey])
    }

    @Test
    fun aNewProjectNeverTakesTheIdOfTasksWhoseProjectIsMissing() = test {
        val handle = open()
        handle.repo.projects.first()
        handle.store.edit {
            it[projectTasksKey] = """[{"id":1,"project":9,"text":"stray","priority":"medium","order":1}]"""
        }
        val id = handle.repo.createProject("New", ProjectType.TO_DO)!!
        assertTrue("$id must be above 9", id > 9)
        assertEquals(listOf(9L), handle.repo.tasks.first().map { it.projectId })
    }

    @Test
    fun addPutsTheTaskInTheGivenProject() = test {
        val repo = open().repo
        val list = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        val id = repo.add("  Plant a lemon tree ", projectId = list)!!
        val task = repo.tasks.first().single { it.id == id }
        assertEquals(list, task.projectId)
        assertEquals("Plant a lemon tree", task.text)
        val inbox = repo.add("inbox")!!
        assertEquals(Project.INBOX_ID, repo.tasks.first().single { it.id == inbox }.projectId)
    }

    @Test
    fun renameTrimsTheNameAndIgnoresABlankOne() = test {
        val repo = open().repo
        repo.renameProject(Project.INBOX_ID, "  Home  ")
        assertEquals("Home", repo.project(Project.INBOX_ID)!!.name)
        repo.renameProject(Project.INBOX_ID, "   ")
        assertEquals("Home", repo.project(Project.INBOX_ID)!!.name)
        assertEquals(ProjectType.TO_DO, repo.project(Project.INBOX_ID)!!.type)
    }

    @Test
    fun changingTheTypeToASimplerOneAndBackKeepsEveryTaskField() = test {
        val handle = open()
        val repo = handle.repo
        val dated = repo.add("Pay the rent", today)!!
        val high = repo.add("Call mum")!!
        repo.setPriority(high, TaskPriority.HIGH)
        val done = repo.add("Buy water filters", today.plusDays(2))!!
        repo.setDone(done, true)
        val before = repo.tasks.first()
        val storedBefore = handle.store.data.first()[projectTasksKey]

        repo.setProjectType(Project.INBOX_ID, ProjectType.SIMPLE_LIST)
        assertEquals(ProjectType.SIMPLE_LIST, repo.project(Project.INBOX_ID)!!.type)
        assertEquals(before, repo.tasks.first())
        assertEquals(storedBefore, handle.store.data.first()[projectTasksKey])

        repo.setProjectType(Project.INBOX_ID, ProjectType.TO_DO)
        assertEquals(ProjectType.TO_DO, repo.project(Project.INBOX_ID)!!.type)
        assertEquals(before, repo.tasks.first())
        assertEquals(storedBefore, handle.store.data.first()[projectTasksKey])
        val task = repo.tasks.first().single { it.id == dated }
        assertEquals(today, task.dueDate)
        assertEquals(TaskPriority.HIGH, repo.tasks.first().single { it.id == high }.priority)
    }

    @Test
    fun deleteRemovesTheProjectAndOnlyItsTasks() = test {
        val repo = open().repo
        val keep = repo.add("Pay the rent", today)!!
        val trip = repo.createProject("Lisbon trip", ProjectType.CHECKLIST)!!
        repo.add("Passport", projectId = trip)
        val packed = repo.add("Charger", projectId = trip)!!
        repo.setDone(packed, true)
        val ideas = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        val idea = repo.add("Read Middlemarch", projectId = ideas)!!

        repo.deleteProject(trip)

        assertEquals(listOf(Project.INBOX_ID, ideas), repo.projects.first().map { it.id })
        assertEquals(listOf(keep, idea), repo.tasks.first().map { it.id })
    }

    @Test
    fun deleteIsOneEdit() = test {
        val store = CountingStore()
        val repo = TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK })
        val list = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        repo.add("Read Middlemarch", projectId = list)
        val edits = store.edits
        repo.deleteProject(list)
        assertEquals(edits + 1, store.edits)
        assertTrue(repo.projects.first().none { it.id == list })
        assertTrue(repo.tasks.first().isEmpty())
    }

    @Test
    fun deletingTheLastProjectKeepsTheStoreVersionAndTheOldKeysSoTheMoveNeverRunsAgain() = test {
        val legacyTasks = """[{"id":1,"text":"Old task","priority":"high","order":1}]"""
        val old = open(migrate = false)
        old.store.edit {
            it[legacyVersionKey] = 1
            it[legacyTasksKey] = legacyTasks
        }
        old.job.cancelAndJoin()

        val first = open()
        assertEquals(listOf("Old task"), first.repo.tasks.first().map { it.text })
        first.repo.deleteProject(Project.INBOX_ID)
        assertTrue(first.repo.projects.first().isEmpty())
        assertTrue(first.repo.tasks.first().isEmpty())
        first.job.cancelAndJoin()

        val second = open()
        assertTrue(second.repo.projects.first().isEmpty())
        assertTrue(second.repo.tasks.first().isEmpty())
        val prefs = second.store.data.first()
        assertEquals(2, prefs[storeVersionKey])
        assertEquals("[]", prefs[projectsKey])
        assertNull(prefs[projectTasksKey])
        assertEquals(1, prefs[legacyVersionKey])
        assertEquals(legacyTasks, prefs[legacyTasksKey])
    }

    @Test
    fun deletingAnUnknownProjectChangesNothing() = test {
        val handle = open()
        handle.repo.add("Pay the rent")
        val before = handle.store.data.first()
        handle.repo.deleteProject(42)
        assertEquals(before, handle.store.data.first())
    }

    @Test
    fun countsForHomeAndTheHubLeaveOutTasksOfEveryTypeButToDoAndDevelopment() = test {
        val repo = open().repo
        repo.add("Inbox today", today)
        repo.add("Inbox undated")
        ProjectType.entries.filter { it != ProjectType.TO_DO }.forEach { type ->
            val id = repo.createProject(type.name, type)!!
            repo.add("$type today", today, projectId = id)
            repo.add("$type undated", projectId = id)
        }
        assertEquals(TaskCounts(all = 4, today = 2, thisWeek = 2, thisSprint = 2, thisMonth = 2), repo.counts.first())

        val errands = repo.createProject("Errands", ProjectType.TO_DO)!!
        repo.add("Errand today", today, projectId = errands)
        assertEquals(TaskCounts(all = 5, today = 3, thisWeek = 3, thisSprint = 3, thisMonth = 3), repo.counts.first())

        repo.setProjectType(errands, ProjectType.SIMPLE_LIST)
        assertEquals(TaskCounts(all = 4, today = 2, thisWeek = 2, thisSprint = 2, thisMonth = 2), repo.counts.first())
    }

    @Test
    fun tasksWhoseProjectIsMissingStillCountAsBeforeProjects() = test {
        val handle = open()
        handle.repo.projects.first()
        handle.store.edit {
            it[projectTasksKey] = """[{"id":1,"project":9,"text":"stray","priority":"medium","order":1,"due":"2026-12-10"}]"""
        }
        assertEquals(1, handle.repo.counts.first().today)
    }

    @Test
    fun tasksOfAStoredProjectThisBuildCannotReadNeitherCountNorAutoClear() = test {
        val handle = open()
        handle.repo.projects.first()
        handle.store.edit {
            it[projectsKey] = """[{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-10T10:00:00Z"},""" +
                """{"id":7,"name":"Board","type":"kanban","order":2,"createdAt":"2027-01-01T00:00:00Z"}]"""
            it[projectTasksKey] = "[" +
                """{"id":1,"project":7,"text":"Card","priority":"medium","order":1,"due":"2026-12-10"},""" +
                """{"id":2,"project":7,"text":"Shipped","priority":"medium","order":2,"doneAt":"2026-12-01T10:00:00Z"},""" +
                """{"id":3,"project":9,"text":"stray","priority":"medium","order":3,"due":"2026-12-10"},""" +
                """{"id":4,"project":9,"text":"old stray","priority":"medium","order":4,"doneAt":"2026-12-01T10:00:00Z"}""" +
                "]"
        }
        val repo = handle.repo
        // Only the task whose project is missing from storage altogether counts, as every task did before projects.
        assertEquals(TaskCounts(all = 1, today = 1, thisWeek = 1, thisSprint = 1, thisMonth = 1), repo.counts.first())

        repo.setAutoClearDelay(AutoClearDelay.SEVEN_DAYS)

        // Board's done card stays; the stray done task is cleared as before.
        assertEquals(listOf(1L, 2L, 3L), repo.tasks.first().map { it.id })
    }

    @Test
    fun autoClearClearsOnlyToDoProjects() = test {
        val repo = open().repo
        val ideas = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        val inboxDone = repo.add("Inbox done")!!
        val listDone = repo.add("List done", projectId = ideas)!!
        repo.setDone(inboxDone, true)
        repo.setDone(listDone, true)
        clock.now = clock.now.plus(Duration.ofDays(8))

        repo.setAutoClearDelay(AutoClearDelay.SEVEN_DAYS)

        assertEquals(listOf(listDone), repo.tasks.first().map { it.id })
        assertEquals(0, repo.runAutoClear())
    }

    @Test
    fun clearDoneOfAProjectKeepsTheDoneTasksOfOtherProjects() = test {
        val repo = open().repo
        val ideas = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        val inboxDone = repo.add("Inbox done")!!
        val inboxOpen = repo.add("Inbox open")!!
        val listDone = repo.add("List done", projectId = ideas)!!
        repo.setDone(inboxDone, true)
        repo.setDone(listDone, true)

        repo.clearDone(Project.INBOX_ID)

        assertEquals(listOf(inboxOpen, listDone), repo.tasks.first().map { it.id })
    }

    @Test
    fun moveStaysAmongTheTasksOfTheSameProject() = test {
        val repo = open().repo
        val other = repo.createProject("Errands", ProjectType.TO_DO)!!
        val a = repo.add("a")!!
        val stranger = repo.add("stranger", projectId = other)!!
        val b = repo.add("b")!!

        repo.moveUp(b, TaskFilter.ALL)

        val order = repo.tasks.first().sortedBy { it.order }.map { it.id }
        assertEquals(listOf(b, stranger, a), order)
    }

    @Test
    fun projectEditsKeepEveryStoredEntryThisBuildCannotRead() = test {
        val handle = open()
        handle.repo.projects.first()
        val future = """{"id":7,"name":"Board","type":"kanban","order":2,"createdAt":"2027-01-01T00:00:00Z"}"""
        val nameless = """{"id":8,"name":"  ","type":"to_do","order":3,"createdAt":"2027-01-01T00:00:00Z"}"""
        handle.store.edit {
            it[projectsKey] = """[{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-10T10:00:00Z"},""" +
                "$future,$nameless]"
        }
        val repo = handle.repo
        repo.renameProject(Project.INBOX_ID, "Home")
        repo.setProjectType(Project.INBOX_ID, ProjectType.SIMPLE_LIST)
        val made = repo.createProject("Ideas", ProjectType.SIMPLE_LIST)!!
        assertTrue("$made must be above the stored ids", made > 8)
        repo.deleteProject(made)

        val stored = org.json.JSONArray(handle.store.data.first()[projectsKey])
        val entries = (0 until stored.length()).map { stored.getJSONObject(it) }
        assertEquals(listOf(1L, 7L, 8L), entries.map { it.getLong("id") })
        assertEquals("Home", entries[0].getString("name"))
        assertEquals("simple_list", entries[0].getString("type"))
        assertEquals(org.json.JSONObject(future).toString(), entries[1].toString())
        assertEquals(org.json.JSONObject(nameless).toString(), entries[2].toString())
        assertEquals(listOf(Project.INBOX_ID), repo.projects.first().map { it.id })
    }

    @Test
    fun deletingAProjectAlsoDropsUnreadableEntriesWithItsId() = test {
        val handle = open()
        handle.repo.projects.first()
        handle.store.edit {
            it[projectsKey] = """[{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-10T10:00:00Z"},""" +
                """{"id":1,"name":"Inbox again","type":"kanban","order":1,"createdAt":"2026-12-10T10:00:00Z"}]"""
        }
        handle.repo.deleteProject(Project.INBOX_ID)
        assertEquals("[]", handle.store.data.first()[projectsKey])
        assertTrue(handle.repo.projects.first().isEmpty())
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
