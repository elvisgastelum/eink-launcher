package com.elvisgastelum.einklauncher.ui.tasks

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LaunchWriteTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val storeJob = Job()

    @After
    fun closeStore() = runBlocking { storeJob.cancelAndJoin() }

    @Test fun writeStillRunsOnAnAlreadyCancelledScope() = runBlocking {
        val repository = testTasksRepository(storeJob, folder.newFolder())
        repository.add("Ticked", null)
        val id = repository.tasks.first().single().id
        val scope = CoroutineScope(Dispatchers.Default + Job()).also { it.coroutineContext[Job]!!.cancel() }

        scope.launchWrite { repository.setDone(id, true) }.join()

        assertTrue(repository.tasks.first().single().isDone)
    }

    @Test fun plainLaunchOnACancelledScopeNeverRuns() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job()).also { it.coroutineContext[Job]!!.cancel() }
        var ran = false

        scope.launch { ran = true }.join()

        assertFalse(ran)
        assertEquals(false, ran)
    }
}
