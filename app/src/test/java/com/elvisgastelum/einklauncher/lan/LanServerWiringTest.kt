package com.elvisgastelum.einklauncher.lan

import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.EinkLauncherApplication
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The server the phone starts (the app container's, made by [LanFileServer.forDevice]) changes the very tasks the phone
 * shows: the same [com.elvisgastelum.einklauncher.data.tasks.TasksRepository], so the computer's Tasks pages open
 * instead of saying Tasks can't be read. Requests go through the router a session of that server answers with.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanServerWiringTest {
    private val app = ApplicationProvider.getApplicationContext<EinkLauncherApplication>()
    private var now = 0L

    @After
    fun cleanStore() {
        runBlocking { TasksDataStore.get(app).edit { it.clear() } }
    }

    @Test
    fun theDeviceServerReadsAndChangesTheSameTasksAsThePhone() {
        runBlocking { app.startupAutoClear?.join() }
        val container = app.container
        val phone = container.tasksRepository
        val server = container.lanFileServer
        assertSame(phone, server.tasks)

        val errands = runBlocking { phone.createProject(name = "Errands", type = ProjectType.SIMPLE_LIST)!! }
        runBlocking { phone.add(text = "Post a letter", projectId = errands) }
        val router = server.newRouter(LanAuth(SequenceRandom(482913, 105726), nanoTime = { now }, sleep = { now += it })) { it == HOST }
        fun send(method: String, target: String, headers: List<Pair<String, String>>, body: String = ""): HttpResponse =
            router.handle(rawRequest(method = method, target = target, host = HOST, headers = headers, body = body), {}, onActive = {})
        val form = listOf("Content-Type" to "application/x-www-form-urlencoded", "Origin" to "http://$HOST")
        now += LanAuth.MIN_CHECK_INTERVAL_NANOS
        val signIn = send(method = "POST", target = "/signin", headers = form, body = TasksSite.form("pin" to "482913", "next" to "/"))
        val cookie = signIn.headerValues("Set-Cookie").first { it.startsWith("${LanRouter.SESSION_COOKIE}=") }.substringBefore(';')

        val page = send(method = "GET", target = "/tasks?project=$errands", headers = listOf("Cookie" to cookie))
        assertEquals(200, page.status)
        assertTrue(page.bodyText().contains("Post a letter"))

        val added = send(
            method = "POST",
            target = "/tasks/add?project=$errands",
            headers = form + ("Cookie" to cookie),
            body = TasksSite.form("text" to "Buy stamps"),
        )
        assertEquals(303, added.status)
        val stored = runBlocking { phone.tasks.first() }.filter { it.projectId == errands }.map { it.text }
        assertEquals(listOf("Post a letter", "Buy stamps"), stored)
    }

    @Test
    fun theDeviceServerShowsAndFixesTheSameHabitsAsThePhone() {
        runBlocking { app.startupAutoClear?.join() }
        val container = app.container
        val phone = container.tasksRepository
        val server = container.lanFileServer
        val tracker = runBlocking { phone.createProject(name = "Habits", type = ProjectType.HABIT_TRACKER)!! }
        val draft = HabitDraft(name = "Read 20 pages", kind = HabitKind.YES_NO, target = 1, schedule = HabitSchedule.EveryDay, group = null)
        val read = runBlocking { phone.addHabit(tracker, draft)!! }
        // Today can always be fixed, even on 1 January.
        val today = phone.calendar().today
        val router = server.newRouter(LanAuth(SequenceRandom(482913, 105726), nanoTime = { now }, sleep = { now += it })) { it == HOST }
        fun send(method: String, target: String, headers: List<Pair<String, String>>, body: String = ""): HttpResponse =
            router.handle(rawRequest(method = method, target = target, host = HOST, headers = headers, body = body), {}, onActive = {})
        val form = listOf("Content-Type" to "application/x-www-form-urlencoded", "Origin" to "http://$HOST")
        now += LanAuth.MIN_CHECK_INTERVAL_NANOS
        val signIn = send(method = "POST", target = "/signin", headers = form, body = TasksSite.form("pin" to "482913", "next" to "/"))
        val cookie = signIn.headerValues("Set-Cookie").first { it.startsWith("${LanRouter.SESSION_COOKIE}=") }.substringBefore(';')

        val page = send(method = "GET", target = "/tasks?project=$tracker", headers = listOf("Cookie" to cookie))
        assertEquals(200, page.status)
        assertTrue(page.bodyText().contains("""<h2 class="habit-name" id="habit-$read">Read 20 pages</h2>"""))

        val fixed = send(
            method = "POST",
            target = "/tasks/habit-day?project=$tracker&habit=$read",
            headers = form + ("Cookie" to cookie),
            body = TasksSite.form("date" to today.toString()),
        )
        // This test reads the real clock: a run that crosses into a new year gets the "only this year" page instead.
        if (phone.calendar().today.year != today.year) {
            assertEquals(400, fixed.status)
            assertEquals(0, runBlocking { phone.habitHistory.first() }.count(read, today))
            return
        }
        assertEquals(303, fixed.status)
        assertEquals(1, runBlocking { phone.habitHistory.first() }.count(read, today))
    }

    private companion object {
        const val HOST = "192.168.1.5:8080"
    }
}
