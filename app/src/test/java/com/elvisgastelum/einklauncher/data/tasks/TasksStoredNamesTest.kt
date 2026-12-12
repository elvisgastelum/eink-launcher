package com.elvisgastelum.einklauncher.data.tasks

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.AutoClear
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * Fixture holds every stored name of the Tasks storage before projects (the `tasks` file, the format
 * version, the task fields and the setting keys), each with a non-default value, as literal strings
 * (never derived from the production constants, keys or codec), so a renamed key or field fails here.
 * It is written with no Inbox move, as the build before projects wrote it; the names the move adds
 * are checked the same way after the writes.
 *
 * Runs under a plain [Application]: the launcher's own application opens the process-wide tasks
 * store on this same file at startup, and DataStore forbids a second active instance.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class TasksStoredNamesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file = File(context.filesDir, "datastore/tasks.preferences_pb")
    private val jobs = mutableListOf<Job>()

    private val formatVersionKey = intPreferencesKey("format_version")
    private val tasksKey = stringPreferencesKey("tasks")
    private val storeVersionKey = intPreferencesKey("store_version")
    private val projectsKey = stringPreferencesKey("projects")
    private val projectTasksKey = stringPreferencesKey("project_tasks")
    private val nextIdKey = longPreferencesKey("next_id")
    private val autoClearKey = booleanPreferencesKey("auto_clear")
    private val autoClearDaysKey = intPreferencesKey("auto_clear_days")
    private val lastTabKey = stringPreferencesKey("last_tab")

    @Before
    fun deleteFixture() {
        file.delete()
    }

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
        file.delete()
    }

    private class Handle(val job: Job, val repo: TasksRepository)

    private fun scope(): Pair<Job, CoroutineScope> {
        val job = Job()
        jobs += job
        return job to CoroutineScope(Dispatchers.IO + job)
    }

    // Opens the store as production does, with its default migrations, so a missing Inbox move fails here.
    private fun open(): Handle {
        val (job, scope) = scope()
        val store = TasksDataStore.create(scope, context.preferencesDataStoreFile(TasksDataStore.FILE_NAME))
        val clock = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC)
        return Handle(job, TasksRepository(store, clock, { ZoneOffset.UTC }, { Locale.UK }))
    }

    private suspend fun writeFixture() {
        file.parentFile?.mkdirs()
        val (job, scope) = scope()
        val store = TasksDataStore.create(scope, file, migrations = emptyList())
        store.edit {
            it[intPreferencesKey("format_version")] = 1
            it[stringPreferencesKey("tasks")] = TASKS_LITERAL
            it[longPreferencesKey("next_id")] = 42L
            it[booleanPreferencesKey("auto_clear")] = true
            it[intPreferencesKey("auto_clear_days")] = 2
            it[stringPreferencesKey("last_tab")] = "this_week"
        }
        job.cancelAndJoin()
    }

    private suspend fun readRaw(): Preferences {
        val (job, scope) = scope()
        val store = TasksDataStore.create(scope, file, migrations = emptyList())
        return store.data.first().also { job.cancelAndJoin() }
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    @Test
    fun aStoreWrittenWithTheStoredNamesLoadsEveryValue() = test {
        writeFixture()

        val repo = open().repo

        assertEquals(
            listOf(
                Task(
                    id = 3,
                    text = "Call the bank",
                    priority = TaskPriority.HIGH,
                    dueDate = LocalDate.of(2026, 12, 15),
                    order = 20,
                    doneAt = null,
                ),
                Task(
                    id = 7,
                    text = "Buy stamps",
                    priority = TaskPriority.LOW,
                    dueDate = null,
                    order = 10,
                    doneAt = Instant.parse("2026-12-10T08:30:00Z"),
                ),
            ),
            repo.tasks.first(),
        )
        assertEquals(AutoClear(enabled = true, delay = AutoClearDelay.TWO_DAYS), repo.autoClear.first())
        assertEquals(TaskFilter.THIS_WEEK, repo.lastTab.first())
        assertEquals(42L, repo.add("Water the plants"))
    }

    @Test
    fun theStoreAsProductionOpensItMovesTodaysTasksIntoInbox() = test {
        writeFixture()
        val startedAt = Instant.now()

        val repo = open().repo

        assertEquals(listOf(3L, 7L), repo.tasks.first().map { it.id })
        assertEquals(listOf(1L, 1L), repo.tasks.first().map { it.projectId })
        val inbox = repo.projects.first().single()
        assertEquals(1L, inbox.id)
        assertEquals("Inbox", inbox.name)
        assertEquals(ProjectType.TO_DO, inbox.type)
        assertEquals(1L, inbox.order)
        assertFalse(inbox.createdAt.isBefore(startedAt))
        assertFalse(inbox.createdAt.isAfter(Instant.now()))
    }

    @Test
    fun writesUseTheSameStoredNames() = test {
        writeFixture()
        val startedAt = Instant.now()

        val handle = open()
        handle.repo.tasks.first()
        handle.repo.add("Water the plants")
        handle.repo.setAutoClearDelay(AutoClearDelay.FIVE_DAYS)
        handle.repo.setLastTab(TaskFilter.TODAY)
        handle.job.cancelAndJoin()

        val raw = readRaw()
        // The fixture already holds every old name, so a write under a renamed key shows only as an extra name.
        assertEquals(
            setOf(
                "format_version",
                "tasks",
                "next_id",
                "auto_clear",
                "auto_clear_days",
                "last_tab",
                "store_version",
                "projects",
                "project_tasks",
            ),
            raw.asMap().keys.map { it.name }.toSet(),
        )
        // The old task keys keep the fixture as it was, for a downgraded build; tasks are now written to project_tasks.
        assertEquals(1, raw[formatVersionKey])
        assertEquals(TASKS_LITERAL, raw[tasksKey])
        assertEquals(2, raw[storeVersionKey])
        assertEquals(43L, raw[nextIdKey])
        assertEquals(true, raw[autoClearKey])
        assertEquals(5, raw[autoClearDaysKey])
        assertEquals("today", raw[lastTabKey])

        val projects = JSONArray(raw[projectsKey])
        assertEquals(1, projects.length())
        val inbox = projects.getJSONObject(0)
        assertEquals(setOf("id", "name", "type", "order", "createdAt"), inbox.keys().asSequence().toSet())
        assertEquals(1L, inbox.getLong("id"))
        assertEquals("Inbox", inbox.getString("name"))
        assertEquals("to_do", inbox.getString("type"))
        assertEquals(1L, inbox.getLong("order"))
        // The move stamps Inbox with the real clock, as production does.
        assertFalse(Instant.parse(inbox.getString("createdAt")).isBefore(startedAt))

        val tasks = JSONArray(raw[projectTasksKey])
        assertEquals(3, tasks.length())
        val first = tasks.getJSONObject(0)
        val second = tasks.getJSONObject(1)
        val third = tasks.getJSONObject(2)
        assertEquals(setOf("id", "project", "text", "priority", "order", "due"), first.keys().asSequence().toSet())
        assertEquals(setOf("id", "project", "text", "priority", "order", "doneAt"), second.keys().asSequence().toSet())
        assertEquals(setOf("id", "project", "text", "priority", "order"), third.keys().asSequence().toSet())
        assertEquals(3L, first.getLong("id"))
        assertEquals(1L, first.getLong("project"))
        assertEquals("Call the bank", first.getString("text"))
        assertEquals("high", first.getString("priority"))
        assertEquals(20L, first.getLong("order"))
        assertEquals("2026-12-15", first.getString("due"))
        assertEquals(7L, second.getLong("id"))
        assertEquals(1L, second.getLong("project"))
        assertEquals("Buy stamps", second.getString("text"))
        assertEquals("low", second.getString("priority"))
        assertEquals(10L, second.getLong("order"))
        assertEquals("2026-12-10T08:30:00Z", second.getString("doneAt"))
        assertEquals(42L, third.getLong("id"))
        assertEquals(1L, third.getLong("project"))
        assertEquals("Water the plants", third.getString("text"))
        assertEquals("medium", third.getString("priority"))
    }

    private companion object {
        const val TASKS_LITERAL =
            """[{"id":3,"text":"Call the bank","priority":"high","order":20,"due":"2026-12-15"},""" +
                """{"id":7,"text":"Buy stamps","priority":"low","order":10,"doneAt":"2026-12-10T08:30:00Z"}]"""
    }
}
