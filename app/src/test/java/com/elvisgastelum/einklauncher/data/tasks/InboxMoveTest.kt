package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.AutoClear
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * The one-time move of today's tasks into Inbox. Today's file is written by a store with no move, with literal names
 * and values (never derived from production keys or codecs), exactly as the build before projects writes it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class InboxMoveTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()
    private val movedAt = Instant.parse("2026-12-10T10:00:00Z")
    private val clock = Clock.fixed(movedAt, ZoneOffset.UTC)

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private fun file() = File(tmp.root, "tasks.preferences_pb")

    private fun scope(): Pair<Job, CoroutineScope> {
        val job = Job()
        jobs += job
        return job to CoroutineScope(Dispatchers.IO + job)
    }

    private class Handle(val job: Job, val store: DataStore<Preferences>, val repo: TasksRepository)

    /** One app start: the production store (with the move unless [migration] replaces it) and its repository. */
    private fun start(migration: DataMigration<Preferences> = InboxMove(clock), now: Clock = clock): Handle {
        val (job, scope) = scope()
        val store = TasksDataStore.create(scope, file(), listOf(migration))
        return Handle(job, store, TasksRepository(store, now, { ZoneOffset.UTC }, { Locale.UK }))
    }

    /** A store with no move, as the build before projects opens the file. */
    private suspend fun <T> withPlainStore(block: suspend (DataStore<Preferences>) -> T): T {
        val (job, scope) = scope()
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file() })
        return block(store).also { job.cancelAndJoin() }
    }

    private suspend fun writeTodaysFile(tasks: String = TODAYS_TASKS) = withPlainStore { store ->
        store.edit {
            it[intPreferencesKey("format_version")] = 1
            it[stringPreferencesKey("tasks")] = tasks
            it[longPreferencesKey("next_id")] = 42L
            it[booleanPreferencesKey("auto_clear")] = true
            it[intPreferencesKey("auto_clear_days")] = 2
            it[stringPreferencesKey("last_tab")] = "this_week"
            it[stringPreferencesKey("from_a_newer_build")] = "kept as is"
        }
    }

    private suspend fun readRaw(): Map<Preferences.Key<*>, Any> = withPlainStore { it.data.first().asMap() }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    @Test
    fun todaysTasksMoveIntoInboxWithEveryFieldKept() = test {
        writeTodaysFile()

        val first = start()

        assertEquals(TODAYS_TASKS_IN_INBOX, first.repo.tasks.first())
        assertEquals(listOf(Project(1, "Inbox", ProjectType.TO_DO, 1, movedAt)), first.repo.projects.first())
        assertEquals(AutoClear(enabled = true, delay = AutoClearDelay.TWO_DAYS), first.repo.autoClear.first())
        assertEquals(TaskFilter.THIS_WEEK, first.repo.lastTab.first())
        first.job.cancelAndJoin()

        // Stored: every entry keeps every field and value it had, and gains only its project.
        val raw = readRaw()
        assertEquals(2, raw[intPreferencesKey("store_version")])
        val before = JSONArray(TODAYS_TASKS)
        val after = JSONArray(raw[stringPreferencesKey("project_tasks")] as String)
        assertEquals(before.length(), after.length())
        for (index in 0 until before.length()) {
            val old = before.getJSONObject(index)
            val new = after.getJSONObject(index)
            assertEquals(old.keys().asSequence().toSet() + "project", new.keys().asSequence().toSet())
            old.keys().forEach { name -> assertEquals("$name of entry $index", old.get(name), new.get(name)) }
            assertEquals(1L, new.getLong("project"))
        }
        val projects = JSONArray(raw[stringPreferencesKey("projects")] as String)
        assertEquals(1, projects.length())
        val inbox = projects.getJSONObject(0)
        assertEquals(setOf("id", "name", "type", "order", "createdAt"), inbox.keys().asSequence().toSet())
        assertEquals(1L, inbox.getLong("id"))
        assertEquals("Inbox", inbox.getString("name"))
        assertEquals("to_do", inbox.getString("type"))
        assertEquals(1L, inbox.getLong("order"))
        assertEquals("2026-12-10T10:00:00Z", inbox.getString("createdAt"))

        // Ids continue from the stored counter.
        assertEquals(42L, start().repo.add("Water the lawn"))
    }

    @Test
    fun theMoveLeavesEveryOldKeyUntouchedAndLaterWritesLeaveTheOldTasksAlone() = test {
        writeTodaysFile()
        val before = readRaw()

        start().also { it.repo.tasks.first() }.job.cancelAndJoin()

        val moved = readRaw()
        before.forEach { (key, value) -> assertEquals(key.name, value, moved[key]) }
        assertEquals(setOf("store_version", "projects", "project_tasks"), (moved.keys - before.keys).map { it.name }.toSet())

        val later = start()
        val id = later.repo.add("Water the lawn")!!
        later.repo.setDone(3, true)
        later.repo.delete(9)
        later.repo.setPriority(id, TaskPriority.HIGH)
        later.job.cancelAndJoin()

        // A downgraded build reads these two keys, so they keep today's tasks exactly.
        val raw = readRaw()
        assertEquals(1, raw[intPreferencesKey("format_version")])
        assertEquals(TODAYS_TASKS, raw[stringPreferencesKey("tasks")])
        assertEquals("kept as is", raw[stringPreferencesKey("from_a_newer_build")])
    }

    @Test
    fun aSecondStartChangesNothing() = test {
        writeTodaysFile()
        start().also { it.repo.tasks.first() }.job.cancelAndJoin()
        val afterFirstStart = file().readBytes()

        // A move that ran again would stamp Inbox with this later time.
        val later = Clock.fixed(movedAt.plusSeconds(3_600), ZoneOffset.UTC)
        val second = start(InboxMove(later), now = later)
        assertEquals(TODAYS_TASKS_IN_INBOX, second.repo.tasks.first())
        assertEquals(movedAt, second.repo.projects.first().single().createdAt)
        second.repo.counts.first()
        second.repo.runAutoClear()
        second.job.cancelAndJoin()

        assertArrayEquals(afterFirstStart, file().readBytes())
    }

    @Test
    fun anInterruptedMoveLeavesTheOldDataAndTheNextStartCompletesIt() = test {
        writeTodaysFile()
        val before = readRaw()
        val move = InboxMove(clock)
        val interrupted = object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences) = move.shouldMigrate(currentData)

            // The failure comes inside the move's edit, after the new data is built and before it is written.
            override suspend fun migrate(currentData: Preferences): Preferences {
                move.migrate(currentData)
                throw IOException("interrupted")
            }

            override suspend fun cleanUp() = move.cleanUp()
        }

        val failed = start(interrupted)
        try {
            failed.store.data.first()
            fail("The interrupted move should fail the read")
        } catch (_: IOException) {
        }
        try {
            failed.repo.add("Lost write")
            fail("The interrupted move should fail the write")
        } catch (_: IOException) {
        }
        failed.job.cancelAndJoin()

        // The old data is still the only data, as a downgraded build would read it.
        assertEquals(before, readRaw())

        val next = start()
        assertEquals(TODAYS_TASKS_IN_INBOX, next.repo.tasks.first())
        assertEquals(listOf(Project(1, "Inbox", ProjectType.TO_DO, 1, movedAt)), next.repo.projects.first())
    }

    @Test
    fun anEditAsTheFirstCallWaitsForTheMoveAndActsOnTheMovedTasks() = test {
        val expired = """[{"id":3,"text":"Old","priority":"medium","order":1,"doneAt":"2026-12-01T09:00:00Z"},""" +
            """{"id":4,"text":"Open","priority":"low","order":2}]"""
        writeTodaysFile(expired)

        // As at app start: the startup auto clear is the first call, before any screen reads.
        val handle = start()
        assertEquals(1, handle.repo.runAutoClear())
        handle.job.cancelAndJoin()

        val raw = readRaw()
        assertEquals(expired, raw[stringPreferencesKey("tasks")])
        assertEquals(2, raw[intPreferencesKey("store_version")])
        assertEquals(
            listOf(Task(4, "Open", TaskPriority.LOW, null, 2, null, projectId = 1)),
            start().repo.tasks.first(),
        )
    }

    @Test
    fun theMoveNeverRunsOverProjectDataEvenWithoutTheVersion() = test {
        writeTodaysFile()
        val projects = """[{"id":1,"name":"Inbox","type":"to_do","order":1,"createdAt":"2026-12-01T08:00:00Z"}]"""
        val projectTasks = """[{"id":30,"project":1,"text":"Added after the move","priority":"high","order":1}]"""
        withPlainStore { store ->
            store.edit {
                it[stringPreferencesKey("projects")] = projects
                it[stringPreferencesKey("project_tasks")] = projectTasks
            }
        }
        val before = file().readBytes()

        val repo = start().repo

        assertEquals(
            listOf(Task(30, "Added after the move", TaskPriority.HIGH, null, 1, null, projectId = 1)),
            repo.tasks.first(),
        )
        assertEquals(Instant.parse("2026-12-01T08:00:00Z"), repo.projects.first().single().createdAt)
        jobs.forEach { it.cancelAndJoin() }
        assertArrayEquals(before, file().readBytes())
    }

    @Test
    fun aFileWithTheVersionButNoProjectsIsNotMovedAgain() = test {
        writeTodaysFile()
        withPlainStore { store -> store.edit { it[intPreferencesKey("store_version")] = 2 } }
        val before = file().readBytes()

        val repo = start().repo

        assertTrue(repo.projects.first().isEmpty())
        assertTrue(repo.tasks.first().isEmpty())
        jobs.forEach { it.cancelAndJoin() }
        assertArrayEquals(before, file().readBytes())
    }

    @Test
    fun aFileFromAFutureVersionIsNotMovedAndItsTasksKeepTheirProject() = test {
        writeTodaysFile()
        withPlainStore { store ->
            store.edit {
                it[intPreferencesKey("store_version")] = 3
                it[stringPreferencesKey("projects")] =
                    """[{"id":5,"name":"Work","type":"development","order":1,"createdAt":"2026-12-01T08:00:00Z"}]"""
                it[stringPreferencesKey("project_tasks")] =
                    """[{"id":50,"project":5,"text":"Ship it","priority":"high","order":1,"due":"2026-12-11"}]"""
            }
        }
        val before = file().readBytes()

        val repo = start().repo

        assertEquals(
            listOf(Project(5, "Work", ProjectType.DEVELOPMENT, 1, Instant.parse("2026-12-01T08:00:00Z"))),
            repo.projects.first(),
        )
        assertEquals(
            listOf(Task(50, "Ship it", TaskPriority.HIGH, LocalDate.of(2026, 12, 11), 1, null, projectId = 5)),
            repo.tasks.first(),
        )
        jobs.forEach { it.cancelAndJoin() }
        assertArrayEquals(before, file().readBytes())
    }

    @Test
    fun aMoveThatFailsIsTriedAgainOnTheNextRead() = test {
        writeTodaysFile()
        val move = InboxMove(clock)
        var failures = 1
        val flaky = object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences) = move.shouldMigrate(currentData)

            override suspend fun migrate(currentData: Preferences): Preferences {
                val moved = move.migrate(currentData)
                if (failures-- > 0) throw IOException("disk busy")
                return moved
            }

            override suspend fun cleanUp() = move.cleanUp()
        }
        val handle = start(flaky)

        // The repository shows defaults after a failed read, then reads again; that read runs the move again.
        assertEquals(TODAYS_TASKS_IN_INBOX, handle.repo.tasks.first { it.isNotEmpty() })
        assertEquals(listOf(Project(1, "Inbox", ProjectType.TO_DO, 1, movedAt)), handle.repo.projects.first())
    }

    @Test
    fun malformedOldEntriesAreSkippedAsTodaysReaderSkipsThemAndKeptInTheOldKey() = test {
        val malformed = """[{"id":1,"text":"valid","priority":"high","order":1,"due":"2026-12-12","future":"x"},""" +
            """{"id":2,"order":2},{"id":3,"text":"odd priority","priority":"urgent","order":3},""" +
            """{"id":4,"text":"bad date","order":4,"due":"not-a-date","doneAt":"never"},"not an object",""" +
            """{"id":1,"text":"repeated id","order":5},{"id":"6","text":"text id","order":6}]"""
        writeTodaysFile(malformed)

        val handle = start()

        assertEquals(
            listOf(
                Task(1, "valid", TaskPriority.HIGH, LocalDate.of(2026, 12, 12), 1, null, projectId = 1),
                Task(3, "odd priority", TaskPriority.MEDIUM, null, 3, null, projectId = 1),
                Task(4, "bad date", TaskPriority.MEDIUM, null, 4, null, projectId = 1),
            ),
            handle.repo.tasks.first(),
        )
        handle.job.cancelAndJoin()
        assertEquals(malformed, readRaw()[stringPreferencesKey("tasks")])
    }

    @Test
    fun oldTasksThatAreNotJsonMoveAsAnEmptyInboxAndStayStored() = test {
        writeTodaysFile("this is not json")

        val handle = start()

        assertTrue(handle.repo.tasks.first().isEmpty())
        assertEquals(listOf(Project(1, "Inbox", ProjectType.TO_DO, 1, movedAt)), handle.repo.projects.first())
        assertEquals(42L, handle.repo.add("Fresh start"))
        assertEquals(listOf("Fresh start"), handle.repo.tasks.first().map { it.text })
        handle.job.cancelAndJoin()
        assertEquals("this is not json", readRaw()[stringPreferencesKey("tasks")])
    }

    @Test
    fun anEmptyFileStartsWithAnEmptyInbox() = test {
        val handle = start()

        assertTrue(handle.repo.tasks.first().isEmpty())
        assertEquals(listOf(Project(1, "Inbox", ProjectType.TO_DO, 1, movedAt)), handle.repo.projects.first())
        handle.job.cancelAndJoin()
        assertEquals(setOf("store_version", "projects"), readRaw().keys.map { it.name }.toSet())
    }

    @Test
    fun malformedNewValuesDoNotCrash() = test {
        start().also { it.repo.tasks.first() }.job.cancelAndJoin()
        withPlainStore { store ->
            store.edit {
                it[stringPreferencesKey("projects")] = """[{"id":1,"name":"Inbox","type":"to_do","order":1},""" +
                    """{"id":2,"name":"Later","type":"kanban","order":2,"createdAt":"2026-12-10T10:00:00Z"},""" +
                    """{"id":3,"name":" ","type":"shopping","order":3,"createdAt":"2026-12-10T10:00:00Z"},""" +
                    """{"id":4,"name":"Groceries","type":"shopping","order":4,"createdAt":"2026-12-10T10:00:00Z"}]"""
                it[stringPreferencesKey("project_tasks")] = """[{"id":1,"text":"no project","order":1},""" +
                    """{"id":2,"text":"text project","order":2,"project":"4"},{"id":3,"project":4,"order":3},""" +
                    """{"id":4,"text":"groceries","order":4,"project":4}]"""
            }
        }

        val repo = start().repo

        assertEquals(
            listOf(Project(4, "Groceries", ProjectType.SHOPPING, 4, movedAt)),
            repo.projects.first(),
        )
        assertEquals(
            listOf(
                Task(1, "no project", order = 1, projectId = 1),
                Task(2, "text project", order = 2, projectId = 1),
                Task(4, "groceries", order = 4, projectId = 4),
            ),
            repo.tasks.first(),
        )
    }

    @Test
    fun tasksScreensHomeAndHubSeeTheSameListsAndCountsAfterTheMove() = test {
        writeTodaysFile()

        val repo = start().repo

        suspend fun texts(filter: TaskFilter) = repo.openTasks(filter).first().map { it.text }
        val sprintAndMonth = listOf("Renew the passport", "Call the bank", "Book the dentist")
        assertEquals(
            listOf("Renew the passport", "Call the bank", "Book the dentist", "Plan the trip", "Water the plants"),
            texts(TaskFilter.ALL),
        )
        assertEquals(listOf("Call the bank", "Book the dentist"), texts(TaskFilter.TODAY))
        assertEquals(listOf("Call the bank", "Book the dentist"), texts(TaskFilter.THIS_WEEK))
        assertEquals(sprintAndMonth, texts(TaskFilter.THIS_SPRINT))
        assertEquals(sprintAndMonth, texts(TaskFilter.THIS_MONTH))
        assertEquals(listOf("Pay the rent", "Buy stamps"), repo.doneTasks.first().map { it.text })
        // Home's indicator and the LAN hub both read these counts (AppContainer passes the same flow to the hub).
        assertEquals(TaskCounts(all = 5, today = 2, thisWeek = 2, thisSprint = 3, thisMonth = 3), repo.counts.first())
    }

    private companion object {
        /**
         * Today's `tasks` value: open, done, dated, undated, every priority, and orders that differ from ids. Done
         * times are within the fixture's 2-day auto clear, so a start's auto clear deletes nothing.
         */
        const val TODAYS_TASKS = "[" +
            """{"id":3,"text":"Call the bank","priority":"high","order":20,"due":"2026-12-10"},""" +
            """{"id":7,"text":"Buy stamps","priority":"low","order":10,"doneAt":"2026-12-09T08:30:00Z"},""" +
            """{"id":9,"text":"Book the dentist","priority":"medium","order":5,"due":"2026-12-08"},""" +
            """{"id":12,"text":"Renew the passport","priority":"high","order":2,"due":"2026-12-20"},""" +
            """{"id":15,"text":"Pay the rent","priority":"medium","order":30,"due":"2026-12-01",""" +
            """"doneAt":"2026-12-09T18:00:00Z"},""" +
            """{"id":18,"text":"Water the plants","priority":"low","order":1},""" +
            """{"id":21,"text":"Plan the trip","priority":"medium","order":40,"due":"2027-01-15"}""" +
            "]"

        val TODAYS_TASKS_IN_INBOX = listOf(
            Task(3, "Call the bank", TaskPriority.HIGH, LocalDate.of(2026, 12, 10), 20, null, projectId = 1),
            Task(7, "Buy stamps", TaskPriority.LOW, null, 10, Instant.parse("2026-12-09T08:30:00Z"), projectId = 1),
            Task(9, "Book the dentist", TaskPriority.MEDIUM, LocalDate.of(2026, 12, 8), 5, null, projectId = 1),
            Task(12, "Renew the passport", TaskPriority.HIGH, LocalDate.of(2026, 12, 20), 2, null, projectId = 1),
            Task(
                15,
                "Pay the rent",
                TaskPriority.MEDIUM,
                LocalDate.of(2026, 12, 1),
                30,
                Instant.parse("2026-12-09T18:00:00Z"),
                projectId = 1,
            ),
            Task(18, "Water the plants", TaskPriority.LOW, null, 1, null, projectId = 1),
            Task(21, "Plan the trip", TaskPriority.MEDIUM, LocalDate.of(2027, 1, 15), 40, null, projectId = 1),
        )
    }
}
