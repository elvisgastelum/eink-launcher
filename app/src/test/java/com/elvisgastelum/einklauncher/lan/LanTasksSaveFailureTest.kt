package com.elvisgastelum.einklauncher.lan

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** A tasks file that reads but can't be written (a full disk): the computer gets a page that says so, and nothing changes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanTasksSaveFailureTest {
    @get:Rule
    val temp = TemporaryFolder()

    /** The real tasks file; once [failWrites] is set, every save throws as a full disk does. */
    private class FullDiskStore(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        var failWrites = false

        override val data: Flow<Preferences> = real.data

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            if (failWrites) throw IOException("No space left on device")
            return real.updateData(transform)
        }
    }

    private val job = Job()
    private lateinit var store: FullDiskStore
    private lateinit var site: TasksSite
    private var inbox = 0L
    private var task = 0L

    @Before
    fun setUp() {
        store = FullDiskStore(TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(temp.root, "tasks.preferences_pb")))
        site = TasksSite(temp.root, store)
        inbox = site.seed { createProject(name = "Home", type = ProjectType.TO_DO)!! }
        task = site.seed { add(text = "Pay rent", projectId = inbox)!! }
    }

    @Test
    fun anEpicChangeTheFileCannotTakeAnswersAPageAndChangesNothing() {
        val cookie = site.signIn()
        val work = site.seed { createProject(name = "Work", type = ProjectType.DEVELOPMENT)!! }
        val epic = site.seed { createEpic(work, "Hub")!! }
        val before = site.projects()
        store.failWrites = true
        listOf(
            site.post("/tasks/epic-new?project=$work&view=epics", cookie, "name" to "Docs"),
            site.post("/tasks/epic-edit?project=$work&view=epics&epic=$epic", cookie, "name" to "Hub launch"),
            site.post("/tasks/epic-delete?project=$work&view=epics&epic=$epic", cookie, "confirm" to "1"),
        ).forEach { response ->
            assertEquals(503, response.status)
            assertTrue(response.bodyText().contains("Tasks can&#39;t be saved on the phone right now. Try again in a moment."))
            assertTrue(response.bodyText().contains("""href="/tasks?project=$work&amp;view=epics""""))
        }
        assertEquals(before, site.projects())
    }

    @After
    fun tearDown() {
        site.close()
        runBlocking { job.cancelAndJoin() }
    }

    @Test
    fun aChangeTheFileCannotTakeAnswersAPageAndChangesNothing() {
        val cookie = site.signIn()
        val before = site.tasks()
        store.failWrites = true

        val responses = listOf(
            site.post("/tasks/add?project=$inbox", cookie, "text" to "Buy milk"),
            site.post("/tasks/done?project=$inbox&task=$task", cookie, "done" to "1"),
            site.post("/tasks/edit?project=$inbox&task=$task", cookie, "text" to "Pay the rent"),
            site.post("/tasks/delete?project=$inbox&task=$task", cookie),
        )

        responses.forEach { response ->
            assertEquals(503, response.status)
            assertTrue(response.bodyText().contains("Tasks can&#39;t be saved on the phone right now. Try again in a moment."))
            assertTrue(response.bodyText().contains("""href="/tasks?project=$inbox""""))
        }
        assertEquals(before, site.tasks())
    }
}
