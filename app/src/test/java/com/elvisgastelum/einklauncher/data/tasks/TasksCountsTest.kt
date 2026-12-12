package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * What home and the LAN hub count ([TasksRepository.counts]): the open tasks of To-do and Development projects and the
 * habits of Habit tracker projects left today. Saturday 12 December 2026, UK weeks (Monday to Sunday).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TasksCountsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    private class TestClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
        override fun instant(): Instant = now
    }

    private val clock = TestClock(Instant.parse("2026-12-12T10:00:00Z"))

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

    private fun project(id: Int, type: String) =
        """{"id":$id,"name":"P$id","type":"$type","order":$id,"createdAt":"2026-12-10T10:00:00Z"}"""

    private fun task(id: Int, project: Int, due: String? = null, doneAt: String? = null) =
        """{"id":$id,"project":$project,"text":"t$id","priority":"medium","order":$id""" +
            (due?.let { ""","due":"$it"""" } ?: "") + (doneAt?.let { ""","doneAt":"$it"""" } ?: "") + "}"

    private fun habit(id: Int, project: Int, often: String = """"often":"every_day"""", target: Int? = null) =
        """{"id":$id,"project":$project,"name":"h$id","kind":"${if (target == null) "yes_no" else "count"}",""" +
            (target?.let { """"target":$it,""" } ?: "") + """$often,"order":$id,"since":"2026-12-01"}"""

    private suspend fun Handle.write(projects: List<String>, tasks: List<String>, habits: List<String> = emptyList()) {
        store.edit {
            it[intPreferencesKey("store_version")] = 2
            it[stringPreferencesKey("projects")] = projects.joinToString(",", "[", "]")
            it[stringPreferencesKey("project_tasks")] = tasks.joinToString(",", "[", "]")
            it[longPreferencesKey("next_id")] = 100L
            it[longPreferencesKey("next_project_id")] = 100L
            if (habits.isNotEmpty()) it[stringPreferencesKey("habits")] = habits.joinToString(",", "[", "]")
        }
    }

    @Test
    fun onlyToDoTasksGiveTheSameCountsAsBeforeAndNoHabitsLeft() = test {
        val handle = open()
        handle.write(
            projects = listOf(project(1, "to_do")),
            tasks = listOf(
                task(1, 1, due = "2026-12-12"),
                task(2, 1, due = "2026-12-13"),
                task(3, 1, due = "2026-12-20"),
                task(4, 1, due = "2027-01-02"),
                task(5, 1),
                task(6, 1, due = "2026-12-12", doneAt = "2026-12-11T09:00:00Z"),
            ),
        )
        assertEquals(
            TaskCounts(all = 5, today = 1, thisWeek = 2, thisSprint = 3, thisMonth = 3, habitsLeft = 0),
            handle.repo.counts.first(),
        )
    }

    @Test
    fun countsTheOpenTasksOfToDoAndDevelopmentProjectsAndTheHabitsLeftAcrossProjects() = test {
        val handle = open()
        handle.write(
            projects = listOf(
                project(1, "to_do"),
                project(2, "development"),
                project(3, "simple_list"),
                project(4, "shopping"),
                project(5, "checklist"),
                project(6, "habit_tracker"),
                project(9, "greenhouse"),
            ),
            tasks = listOf(
                task(1, 1, due = "2026-12-12"),
                task(2, 2, due = "2026-12-12"),
                task(3, 2, due = "2026-12-12", doneAt = "2026-12-12T08:00:00Z"),
                task(4, 3, due = "2026-12-12"),
                task(5, 4, due = "2026-12-12"),
                task(6, 5, due = "2026-12-12"),
                task(7, 9, due = "2026-12-12"),
                task(8, 99, due = "2026-12-12"),
            ),
            habits = listOf(
                habit(1, 6),
                habit(2, 6, often = """"often":"days","days":[1,3]"""),
                habit(3, 6, often = """"often":"days","days":[6]"""),
                habit(4, 6, often = """"often":"times_a_week","times":3"""),
                habit(5, 6, often = """"often":"times_a_week","times":1"""),
                habit(6, 6, target = 3),
                habit(7, 3),
                habit(8, 9),
                habit(9, 99),
            ),
        )
        val repo = handle.repo
        // Open: To-do 1, Development 2 and the task of the missing project 8 (done 3, other types 4-7 stay out).
        assertEquals(
            TaskCounts(all = 3, today = 3, thisWeek = 3, thisSprint = 3, thisMonth = 3, habitsLeft = 5),
            repo.counts.first(),
        )
        // Habit 5 (once a week) is met by a tick today, so it is done and not left; habit 4 (three a week) is still left.
        repo.tickHabit(5)
        assertEquals(4, repo.counts.first().habitsLeft)
        // The count habit is left until its target of 3 is reached.
        repeat(2) { repo.tickHabit(6) }
        assertEquals(4, repo.counts.first().habitsLeft)
        repo.tickHabit(6)
        assertEquals(3, repo.counts.first().habitsLeft)
    }

    @Test
    fun aWeekAlreadyMetLeavesATimesAWeekHabitOutAndANewHabitRaisesTheCount() = test {
        val handle = open()
        handle.write(
            projects = listOf(project(6, "habit_tracker")),
            tasks = emptyList(),
            habits = listOf(habit(1, 6, often = """"often":"times_a_week","times":1""")),
        )
        val repo = handle.repo
        assertEquals(1, repo.counts.first().habitsLeft)
        // Met on Monday (yesterday's week), not today: done earlier this week, so not due.
        handle.store.edit {
            it[stringPreferencesKey("habit_history")] = """{"1":{"2026-12-07":1}}"""
        }
        assertEquals(0, repo.counts.first().habitsLeft)
        val draft = HabitDraft(name = "Read", kind = HabitKind.YES_NO, target = 1, schedule = HabitSchedule.EveryDay, group = null)
        repo.addHabit(6, draft)
        assertEquals(1, repo.counts.first().habitsLeft)
    }
}
