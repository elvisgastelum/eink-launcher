package com.elvisgastelum.einklauncher.data.settings

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * A store written before the redesign holds the layout as the literal "left_circles" (Left with circles) or
 * "centered". Fixture values are literal strings, never derived from [AppRowLayout.storageId], so a format change
 * cannot hide here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LeftWithCirclesUpgradeTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private class Handle(val job: Job, val repo: SettingsRepository)

    /** Opens the store; close the handle before anything else opens the same file. */
    private fun open(file: File): Handle {
        val job = Job()
        jobs += job
        return Handle(job, SettingsRepository(SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)))
    }

    private fun Handle.close() = runBlocking { job.cancelAndJoin() }

    private fun writeOldStore(file: File, layout: String) = runBlocking {
        val job = Job()
        val store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
        store.edit {
            it[stringPreferencesKey("app_row_layout")] = layout
            it[stringPreferencesKey("text_size")] = "l"
            it[stringPreferencesKey("footer_note")] = "Read 20 pages today"
            it[booleanPreferencesKey("first_run_done")] = true
        }
        job.cancelAndJoin()
    }

    private fun readRaw(file: File): Map<Preferences.Key<*>, Any> = runBlocking {
        val job = Job()
        val store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
        store.data.first().asMap().also { job.cancelAndJoin() }
    }

    @Test
    fun storedLeftWithCirclesLoadsAsLeftAndKeepsTheOtherSettings() {
        val file = File(tmp.root, "settings.preferences_pb")
        writeOldStore(file, "left_circles")

        val handle = open(file)
        val settings = runBlocking { handle.repo.settings.first() }
        handle.close()

        assertEquals(AppRowLayout.LEFT, settings.appRowLayout)
        assertEquals(TextSize.L, settings.textSize)
        assertEquals("Read 20 pages today", settings.footerNote)
        assertEquals(true, settings.firstRunDone)
        // Loading never rewrites the stored value.
        assertEquals("left_circles", readRaw(file)[stringPreferencesKey("app_row_layout")])
    }

    @Test
    fun storedCenteredStillLoadsAsCentered() {
        val file = File(tmp.root, "settings.preferences_pb")
        writeOldStore(file, "centered")

        val handle = open(file)
        assertEquals(AppRowLayout.CENTERED, runBlocking { handle.repo.settings.first() }.appRowLayout)
        handle.close()
    }

    @Test
    fun choosingLeftAfterTheUpgradeStoresLeft() {
        val file = File(tmp.root, "settings.preferences_pb")
        writeOldStore(file, "left_circles")
        val handle = open(file)

        runBlocking {
            handle.repo.setAppRowLayout(AppRowLayout.CENTERED)
            handle.repo.setAppRowLayout(AppRowLayout.LEFT)
        }

        assertEquals(AppRowLayout.LEFT, runBlocking { handle.repo.settings.first() }.appRowLayout)
        handle.close()
        assertEquals("left", readRaw(file)[stringPreferencesKey("app_row_layout")])
    }

    @Test
    fun layoutOffersOnlyLeftThenCentered() {
        assertEquals(listOf(AppRowLayout.LEFT, AppRowLayout.CENTERED), AppRowLayout.entries)
        assertEquals(AppRowLayout.LEFT, AppRowLayout.DEFAULT)
        assertEquals(AppRowLayout.LEFT, AppRowLayout.fromStorageId("left_circles"))
        assertEquals(AppRowLayout.LEFT, AppRowLayout.fromStorageId("left"))
        assertEquals(AppRowLayout.CENTERED, AppRowLayout.fromStorageId("centered"))
        assertEquals(AppRowLayout.LEFT, AppRowLayout.fromStorageId(null))
    }
}
