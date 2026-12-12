package com.elvisgastelum.einklauncher

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.tasks.TaskCodec
import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.Task
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.temporal.ChronoUnit

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class EinkLauncherApplicationTest {
    private val app = ApplicationProvider.getApplicationContext<EinkLauncherApplication>()

    @After
    fun cleanStore() {
        runBlocking { TasksDataStore.get(app).edit { it.clear() } }
    }

    @Test
    fun startingTheAppClearsOldDoneTasksAndKeepsOpenOnes() = runBlocking {
        withTimeout(30_000) {
            app.startupAutoClear?.join()
            val repository = app.container.tasksRepository
            repository.setAutoClearDelay(AutoClearDelay.ONE_DAY)
            val old = Task(id = 1, text = "Old", order = 1, doneAt = Instant.now().minus(3, ChronoUnit.DAYS))
            val open = Task(id = 2, text = "Open", order = 2)
            TasksDataStore.get(app).edit {
                it[intPreferencesKey("store_version")] = TaskCodec.FORMAT_VERSION
                it[stringPreferencesKey("project_tasks")] = TaskCodec.encode(listOf(old, open))
            }
            assertEquals(listOf("Old", "Open"), repository.tasks.first().map { it.text })

            app.clearOldDoneTasks().join()

            assertEquals(listOf("Open"), repository.tasks.first().map { it.text })
        }
    }
}
