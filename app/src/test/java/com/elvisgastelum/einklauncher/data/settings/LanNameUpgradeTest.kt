package com.elvisgastelum.einklauncher.data.settings

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Fixture holds every setting key written by a build before "lan_name" existed, each with a
 * non-default value, as literal strings (never derived from storage ids or serializers), so a
 * format change cannot hide behind the fixture.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanNameUpgradeTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private class Handle(val job: Job, val repo: SettingsRepository)

    private fun open(file: File): Handle {
        val job = Job()
        jobs += job
        val scope = CoroutineScope(Dispatchers.IO + job)
        return Handle(job, SettingsRepository(SettingsDataStore.create(scope, file), DeviceNameSource { "Hibreak S" }))
    }

    private suspend fun readRaw(file: File): Map<Preferences.Key<*>, Any> {
        val job = Job()
        jobs += job
        val store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
        return store.data.first().asMap().also { job.cancelAndJoin() }
    }

    private suspend fun writeStoreBeforeLanName(file: File) {
        val job = Job()
        jobs += job
        val store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
        store.edit {
            it[stringPreferencesKey("text_size")] = "xl"
            it[stringPreferencesKey("theme")] = "dark"
            it[stringPreferencesKey("typeface")] = "public_sans"
            it[stringPreferencesKey("clock_format")] = "12h"
            it[booleanPreferencesKey("show_date")] = false
            it[booleanPreferencesKey("refresh_flash")] = true
            it[intPreferencesKey("flash_every_n_flips")] = 3
            it[booleanPreferencesKey("first_run_done")] = true
            it[stringPreferencesKey("app_row_layout")] = "centered"
            it[stringPreferencesKey("tasks_on_home")] = "this_month"
            it[stringPreferencesKey("footer_note")] = "Stay inspired"
            it[booleanPreferencesKey("show_notification_count")] = false
            it[booleanPreferencesKey("show_notification_badges")] = false
            it[stringPreferencesKey("action:double_tap")] = "nothing"
            it[stringPreferencesKey("action:swipe_right_to_left")] = "search"
            it[stringPreferencesKey("action:swipe_left_to_right")] = "settings"
            it[stringPreferencesKey("action:home_button")] = "nothing"
            it[stringPreferencesKey("favorites")] = FAVORITES_LITERAL.joinToString("\n")
            it[stringSetPreferencesKey("hidden_apps")] = HIDDEN_LITERAL.toSet()
            it[stringPreferencesKey("label:com.example.mail/com.example.mail.Inbox#0")] = "Post"
            it[stringPreferencesKey("label:com.example.work/com.example.work.Main#10")] = "Work mail"
        }
        job.cancelAndJoin()
    }

    private suspend fun assertEveryOtherValueIsKept(repo: SettingsRepository) {
        val s = repo.settings.first()
        assertEquals(TextSize.XL, s.textSize)
        assertEquals(ThemeMode.DARK, s.theme)
        assertEquals(LauncherTypeface.PUBLIC_SANS, s.typeface)
        assertEquals(ClockFormat.H12, s.clockFormat)
        assertEquals(false, s.showDate)
        assertEquals(true, s.refreshFlash)
        assertEquals(3, s.flashEveryNFlips)
        assertEquals(true, s.firstRunDone)
        assertEquals(AppRowLayout.CENTERED, s.appRowLayout)
        assertEquals("Stay inspired", s.footerNote)
        assertEquals(TasksOnHome.THIS_MONTH, s.tasksOnHome)
        assertEquals(false, s.showNotificationCount)
        assertEquals(false, s.showNotificationBadges)
        assertEquals(EXPECTED_FAVORITES, repo.favorites.first())
        assertEquals(EXPECTED_HIDDEN, repo.hiddenApps.first())
        assertEquals(EXPECTED_LABELS, repo.customLabels.first())
    }

    /** The old `action:*` strings are no longer read, but the upgrade load must leave them as they were. */
    private suspend fun assertGestureBindingsStayInTheStore(file: File) {
        val raw = readRaw(file)
        assertEquals("nothing", raw[stringPreferencesKey("action:double_tap")])
        assertEquals("search", raw[stringPreferencesKey("action:swipe_right_to_left")])
        assertEquals("settings", raw[stringPreferencesKey("action:swipe_left_to_right")])
        assertEquals("nothing", raw[stringPreferencesKey("action:home_button")])
    }

    private fun storeFile(): File = File(tmp.root, "before_lan_name.preferences_pb")

    @Test
    fun storeWrittenBeforeTheKeyLoadsWithThePhonesNameAndKeepsEveryOtherValue() = test {
        val file = storeFile()
        writeStoreBeforeLanName(file)
        assertFalse(readRaw(file).keys.any { it.name == "lan_name" })

        val handle = open(file)
        val repo = handle.repo

        assertEquals("hibreak-s", repo.settings.first().lanName)
        assertEveryOtherValueIsKept(repo)
        handle.job.cancelAndJoin()
        assertGestureBindingsStayInTheStore(file)
        assertFalse(readRaw(file).keys.any { it.name == "lan_name" })
    }

    @Test
    fun choosingANameKeepsEveryOtherValue() = test {
        val file = storeFile()
        writeStoreBeforeLanName(file)
        val snapshot = readRaw(file)

        val handle = open(file)
        handle.repo.setLanName("kitchen")
        handle.job.cancelAndJoin()

        val fresh = open(file)
        assertEquals("kitchen", fresh.repo.settings.first().lanName)
        assertEveryOtherValueIsKept(fresh.repo)
        fresh.job.cancelAndJoin()
        assertGestureBindingsStayInTheStore(file)
        val after = readRaw(file)
        snapshot.forEach { (key, value) -> assertEquals(key.name, value, after[key]) }
    }

    @Test
    fun aStoredHibreakStaysOnAPhoneNamedHibreakS() = test {
        val file = storeFile()
        val writer = Job()
        jobs += writer
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + writer), file)
            .edit { it[stringPreferencesKey("lan_name")] = "hibreak" }
        writer.cancelAndJoin()

        val handle = open(file)
        assertEquals("hibreak", handle.repo.settings.first().lanName)
        handle.job.cancelAndJoin()
        assertEquals("hibreak", readRaw(file)[stringPreferencesKey("lan_name")])
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private companion object {
        val FAVORITES_LITERAL = listOf(
            "com.example.mail/com.example.mail.Inbox#0",
            "com.example.alpha/.Main#0",
            "com.example.work/com.example.work.Main#10",
        )

        val HIDDEN_LITERAL = listOf(
            "com.example.game/com.example.game.Main#0",
            "com.example.ads/com.example.ads.Main#0",
        )

        val EXPECTED_FAVORITES = listOf(
            AppKey("com.example.mail/com.example.mail.Inbox", 0L),
            AppKey("com.example.alpha/.Main", 0L),
            AppKey("com.example.work/com.example.work.Main", 10L),
        )

        val EXPECTED_HIDDEN = setOf(
            AppKey("com.example.game/com.example.game.Main", 0L),
            AppKey("com.example.ads/com.example.ads.Main", 0L),
        )

        val EXPECTED_LABELS = mapOf(
            AppKey("com.example.mail/com.example.mail.Inbox", 0L) to "Post",
            AppKey("com.example.work/com.example.work.Main", 10L) to "Work mail",
        )
    }
}
