package com.elvisgastelum.einklauncher.data.settings

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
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
import java.io.File

/**
 * Fixture uses the literal keys and ids the build before Tasks became the left-to-right default
 * wrote. Never derive fixture values from repository constants: that would hide a format change.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TasksSwipeDefaultUpgradeTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private fun storeOn(file: File, job: Job) =
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)

    private suspend fun write(file: File, swipe: String?) {
        val job = Job()
        jobs += job
        storeOn(file, job).edit {
            it[stringPreferencesKey("theme")] = "dark"
            it[stringPreferencesKey("text_size")] = "xl"
            it[booleanPreferencesKey("first_run_done")] = true
            it[stringPreferencesKey("action:double_tap")] = "nothing"
            it[stringPreferencesKey("action:home_button")] = "search"
            if (swipe != null) it[stringPreferencesKey("action:swipe_left_to_right")] = swipe
        }
        job.cancelAndJoin()
    }

    private suspend fun readRaw(file: File): Map<Preferences.Key<*>, Any> {
        val job = Job()
        jobs += job
        return storeOn(file, job).data.first().asMap().also { job.cancelAndJoin() }
    }

    private suspend fun readSettings(file: File): LauncherSettings {
        val job = Job()
        jobs += job
        return SettingsRepository(storeOn(file, job)).settings.first().also { job.cancelAndJoin() }
    }

    private fun file(name: String) = File(tmp.root, "$name.preferences_pb")

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    @Test
    fun neverSetLeftToRightSwipeReadsTasksAndKeepsEverythingElse() = test {
        val file = file("never_set")
        write(file, swipe = null)

        val s = readSettings(file)
        assertEquals(LauncherAction.Tasks, s.action(ActionBinding.SWIPE_LEFT_TO_RIGHT))
        assertEquals(LauncherAction.DoNothing, s.action(ActionBinding.DOUBLE_TAP))
        assertEquals(LauncherAction.Search, s.action(ActionBinding.HOME_BUTTON))
        assertEquals(LauncherAction.AppList, s.action(ActionBinding.SWIPE_RIGHT_TO_LEFT))
        assertEquals(ThemeMode.DARK, s.theme)
        assertEquals(TextSize.XL, s.textSize)
        assertEquals(true, s.firstRunDone)
    }

    @Test
    fun ownerChoiceOfSearchStaysSearch() = test {
        val file = file("search")
        write(file, swipe = "search")
        assertEquals(LauncherAction.Search, readSettings(file).action(ActionBinding.SWIPE_LEFT_TO_RIGHT))
    }

    @Test
    fun ownerChoiceOfAppListStaysAppList() = test {
        val file = file("app_list")
        write(file, swipe = "app_list")
        assertEquals(LauncherAction.AppList, readSettings(file).action(ActionBinding.SWIPE_LEFT_TO_RIGHT))
    }

    @Test
    fun readingDoesNotWriteTheSwipeKey() = test {
        val key = stringPreferencesKey("action:swipe_left_to_right")
        val unset = file("unset")
        write(unset, swipe = null)
        val unsetBefore = readRaw(unset)
        readSettings(unset)
        assertEquals(unsetBefore, readRaw(unset))
        assertEquals(null, readRaw(unset)[key])

        val chosen = file("chosen")
        write(chosen, swipe = "search")
        readSettings(chosen)
        assertEquals("search", readRaw(chosen)[key])
    }
}
