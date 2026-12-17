package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.BoardMove
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.DONE
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_PROGRESS
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.IN_REVIEW
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState.TO_DO
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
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

/** What the computer's board stores (MVP-137): state and place in one edit, checked inside it, over the real tasks file. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BoardStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    /** The real file, counting the edits that reach it. */
    private class CountingStore(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        var edits = 0
        override val data: Flow<Preferences> = real.data
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            edits++
            return real.updateData(transform)
        }
    }

    private val job = Job()
    private val now = Instant.parse("2026-12-12T10:00:00Z")
    private val tasksKey = stringPreferencesKey("project_tasks")
    private lateinit var store: CountingStore
    private lateinit var repo: TasksRepository
    private var work = 0L

    @Before
    fun setUp() = test {
        store = CountingStore(TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "tasks.preferences_pb")))
        repo = TasksRepository(store, Clock.fixed(now, ZoneOffset.UTC), { ZoneOffset.UTC }, { Locale.UK })
        work = repo.createProject("Work", ProjectType.DEVELOPMENT)!!
    }

    @After
    fun tearDown() = runBlocking { job.cancelAndJoin() }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private suspend fun add(text: String, state: DevelopmentState = TO_DO, project: Long = work) =
        repo.add(text, projectId = project, state = state)!!

    private suspend fun stored(): String? = store.data.first()[tasksKey]

    private suspend fun task(id: Long) = repo.tasks.first().single { it.id == id }

    @Test
    fun aDropStoresTheStateAndThePlaceInOneEdit() = test {
        val first = add("First", IN_REVIEW)
        val second = add("Second", IN_REVIEW)
        val moving = add("Moving")
        store.edits = 0
        assertTrue(repo.moveOnBoard(work, BoardMove(moving, from = TO_DO, to = IN_REVIEW, before = second, after = first)))
        assertEquals(1, store.edits)
        assertEquals(IN_REVIEW, task(moving).state)
        assertEquals(listOf(first, moving, second), listOf(first, second, moving).map { task(it) }.sortedBy { it.order }.map { it.id })
    }

    @Test
    fun doneStampsTheClockAndStopsTheMinutesAndInProgressStartsNone() = test {
        val id = add("Task")
        assertTrue(repo.moveOnBoard(work, BoardMove(id, from = TO_DO, to = IN_PROGRESS)))
        assertNull(task(id).startedAt)
        repo.startTimer(id)
        assertNotNull(task(id).startedAt)
        assertTrue(repo.moveOnBoard(work, BoardMove(id, from = IN_PROGRESS, to = DONE)))
        assertEquals(now, task(id).doneAt)
        assertNull(task(id).startedAt)
    }

    @Test
    fun aTaskOfAnotherProjectOrOneOfAnotherTypeStoresNothing() = test {
        val mine = add("Mine")
        val other = repo.createProject("Other", ProjectType.DEVELOPMENT)!!
        val theirs = add("Theirs", project = other)
        val before = stored()
        val move = BoardMove(theirs, from = TO_DO, to = DONE)
        assertFalse(repo.moveOnBoard(work, move))
        assertFalse(repo.moveOnBoard(99, move))
        assertFalse(repo.moveOnBoard(work, BoardMove(99, from = TO_DO, to = DONE)))
        assertFalse(repo.changeDevelopmentTask(work, theirs) { TaskRules.delete(it, theirs) })
        // Out of date: the board showed the task in a state it left.
        assertFalse(repo.moveOnBoard(work, BoardMove(mine, from = IN_REVIEW, to = DONE)))
        repo.setProjectType(work, ProjectType.SIMPLE_LIST)
        assertFalse(repo.moveOnBoard(work, BoardMove(mine, from = TO_DO, to = DONE)))
        assertFalse(repo.changeDevelopmentTask(work, mine) { TaskRules.setText(it, mine, "Changed") })
        assertEquals(before, stored())
    }

    @Test
    fun storedValuesThisBuildCannotReadSurviveAMove() = test {
        val first = add("First")
        val second = add("Second")
        store.edit { prefs ->
            val tasks = JSONArray(prefs[tasksKey])
            tasks.getJSONObject(1).put("state", "blocked").put("epic", JSONObject().put("from", "a newer build"))
            prefs[tasksKey] = tasks.toString()
        }
        assertTrue(repo.moveOnBoard(work, BoardMove(second, from = TO_DO, to = TO_DO, before = first)))
        val entries = JSONArray(stored()).let { array -> (0 until array.length()).map(array::getJSONObject) }
        val moved = entries.single { it.getLong("id") == second }
        assertEquals("blocked", moved.getString("state"))
        assertEquals("""{"from":"a newer build"}""", moved.getJSONObject("epic").toString())
        assertTrue(moved.getLong("order") < entries.single { it.getLong("id") == first }.getLong("order"))
    }

    @Test
    fun anAddForAnEpicStoresTheTaskInItAndNothingOnceTheEpicIsGone() = test {
        val epic = repo.createEpic(work, "Hub launch")!!
        val types = setOf(ProjectType.DEVELOPMENT)
        val id = repo.addIfProjectIs(types, text = "Copy", projectId = work, state = TO_DO, epicId = epic)!!
        assertEquals(epic, task(id).epicId)
        assertEquals(TO_DO, task(id).state)
        repo.deleteEpic(work, epic)
        val before = stored()
        assertNull(repo.addIfProjectIs(types, text = "Late", projectId = work, state = TO_DO, epicId = epic))
        assertEquals(before, stored())
    }
}
