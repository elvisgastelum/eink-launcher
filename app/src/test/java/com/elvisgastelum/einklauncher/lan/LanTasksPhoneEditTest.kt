package com.elvisgastelum.einklauncher.lan

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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

/**
 * The phone saves between the computer's read and its add: the add lands only if the project is still there and still
 * one the computer may change, so no task is ever stored for a project that is gone (it would count on home and the hub).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanTasksPhoneEditTest {
    @get:Rule
    val temp = TemporaryFolder()

    /** The real tasks file; [phoneEdit] runs just before the computer's next edit, as if the phone saved first. */
    private class PhoneFirstStore(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        var phoneEdit: (suspend () -> Unit)? = null

        override val data: Flow<Preferences> = real.data

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            phoneEdit?.let { edit ->
                phoneEdit = null
                edit()
            }
            return real.updateData(transform)
        }
    }

    private val job = Job()
    private lateinit var store: PhoneFirstStore
    private lateinit var phone: TasksRepository
    private lateinit var site: TasksSite

    @Before
    fun setUp() {
        val real = TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(temp.root, "tasks.preferences_pb"))
        store = PhoneFirstStore(real)
        phone = TasksRepository(real)
        site = TasksSite(temp.root, store)
    }

    @After
    fun tearDown() {
        site.close()
        runBlocking { job.cancelAndJoin() }
    }

    @Test
    fun anAddLandingAfterThePhoneDeletedTheProjectStoresNothingAndSaysItIsGone() {
        val cookie = site.signIn()
        val inbox = site.seed { createProject(name = "Home", type = ProjectType.TO_DO)!! }
        site.seed { add(text = "Pay rent", projectId = inbox) }
        val shop = site.seed { createProject(name = "Groceries", type = ProjectType.SHOPPING)!! }
        val counts = runBlocking { site.repository.counts.first() }
        store.phoneEdit = { phone.deleteProject(shop) }

        val response = site.post("/tasks/add?project=$shop", cookie, "text" to "Eggs", "amount" to "12")

        assertEquals(404, response.status)
        assertTrue(response.bodyText().contains("This project is no longer on the phone."))
        assertTrue(site.projects().none { it.id == shop })
        assertEquals(listOf("Pay rent"), site.tasks().map { it.text })
        assertEquals(counts, runBlocking { site.repository.counts.first() })
    }

    @Test
    fun anAddLandingAfterThePhoneMadeTheProjectADevelopmentProjectStoresNothing() {
        val cookie = site.signIn()
        val errands = site.seed { createProject(name = "Errands", type = ProjectType.SIMPLE_LIST)!! }
        store.phoneEdit = { phone.setProjectType(errands, ProjectType.DEVELOPMENT) }

        val response = site.post("/tasks/add?project=$errands", cookie, "text" to "Post a letter")

        assertEquals(403, response.status)
        assertTrue(response.bodyText().contains("Development projects open on the phone for now."))
        assertEquals(ProjectType.DEVELOPMENT, site.project(errands).type)
        assertTrue(site.tasks().isEmpty())
    }
}
