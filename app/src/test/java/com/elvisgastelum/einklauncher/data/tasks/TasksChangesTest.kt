package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** [TasksRepository.changes] and [TasksRepository.revision], which keep a computer's open pages up to date. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TasksChangesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val job = Job()
    private val store by lazy { TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(temp.root, "tasks.preferences_pb")) }
    private val repository by lazy { TasksRepository(store) }

    @After
    fun tearDown() = runBlocking { job.cancelAndJoin() }

    @Test
    fun everyEditIsFollowedByAChangeThatFindsANewRevision() = runBlocking {
        val changes = Channel<Unit>(Channel.CONFLATED)
        val collecting = launch(Dispatchers.Default) { repository.changes.collect { changes.send(it) } }
        withTimeout(10_000) {
            changes.receive()
            var id = 0L
            val edits = listOf<suspend () -> Unit>(
                { id = repository.createProject(name = "Home", type = ProjectType.SIMPLE_LIST)!! },
                { repository.add(text = "Milk", projectId = id) },
                { repository.renameProject(id, "House") },
                { repository.deleteProject(id) },
            )
            for (edit in edits) {
                val before = repository.revision()
                edit()
                while (repository.revision() == before) changes.receive()
            }
        }
        collecting.cancelAndJoin()
    }

    @Test
    fun theSameContentHasTheSameRevisionEvenInAnotherProcess() = runBlocking {
        repository.createProject(name = "Home", type = ProjectType.SIMPLE_LIST)
        val first = repository.revision()!!

        assertEquals(first, repository.revision())
        assertEquals(first, TasksRepository(store).revision())
        assertFalse(first.id.contains("Home"))
        repository.createProject(name = "Work", type = ProjectType.SIMPLE_LIST)
        assertNotEquals(first, repository.revision())
    }

    @Test
    fun aFileThatCannotBeReadHasNoRevision() = runBlocking {
        val broken = object : DataStore<Preferences> {
            override val data = flow<Preferences> { throw IOException("disk") }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = throw IOException("disk")
        }

        assertNull(TasksRepository(broken).revision())
    }
}
