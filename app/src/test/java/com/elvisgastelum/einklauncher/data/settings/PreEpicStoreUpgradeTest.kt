package com.elvisgastelum.einklauncher.data.settings

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Fixture uses the keys and encodings written by the build before the e-ink UI epic (commit b728652),
 * as literal strings, so the test does not depend on today's serializers. Never derive fixture
 * values from [AppKey.serialized] or repository constants: that would hide a format change.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PreEpicStoreUpgradeTest {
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
        return Handle(job, SettingsRepository(SettingsDataStore.create(scope, file)))
    }

    private suspend fun readRaw(file: File): Map<Preferences.Key<*>, Any> {
        val job = Job()
        jobs += job
        val store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
        return store.data.first().asMap().also { job.cancelAndJoin() }
    }

    private suspend fun writePreEpicStore(file: File) {
        val job = Job()
        jobs += job
        val store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
        store.edit {
            it[stringPreferencesKey("text_size")] = "xl"
            it[stringPreferencesKey("theme")] = "dark"
            it[stringPreferencesKey("typeface")] = "public_sans"
            it[stringPreferencesKey("clock_format")] = "12h"
            it[booleanPreferencesKey("show_date")] = false
            it[booleanPreferencesKey("invert_tap_zones")] = true
            it[booleanPreferencesKey("refresh_flash")] = true
            it[intPreferencesKey("flash_every_n_flips")] = 3
            it[booleanPreferencesKey("first_run_done")] = true
            it[stringPreferencesKey("favorites")] = FAVORITES_LITERAL.joinToString("\n")
            it[stringSetPreferencesKey("hidden_apps")] = HIDDEN_LITERAL.toSet()
            it[stringPreferencesKey("label:com.example.mail/com.example.mail.Inbox#0")] = "Post"
            it[stringPreferencesKey("label:com.example.work/com.example.work.Main#10")] = "Work mail"
            it[stringPreferencesKey("label:com.example.notes/com.example.notes.A#B#0")] = "Notizen ✎"
            it[stringPreferencesKey("label:com.example.game/com.example.game.Main#0")] = "Game"
        }
        job.cancelAndJoin()
    }

    private suspend fun assertPreEpicDataLoaded(repo: SettingsRepository) {
        val s = repo.settings.first()
        assertEquals(TextSize.XL, s.textSize)
        assertEquals(ThemeMode.DARK, s.theme)
        assertEquals(LauncherTypeface.PUBLIC_SANS, s.typeface)
        assertEquals(ClockFormat.H12, s.clockFormat)
        assertEquals(false, s.showDate)
        assertEquals(true, s.refreshFlash)
        assertEquals(3, s.flashEveryNFlips)
        assertEquals(true, s.firstRunDone)
        assertEquals(EXPECTED_FAVORITES, repo.favorites.first())
        assertEquals(EXPECTED_HIDDEN, repo.hiddenApps.first())
        assertEquals(EXPECTED_LABELS, repo.customLabels.first())
    }

    private fun preEpicFile(): File = File(tmp.root, "pre_epic.preferences_pb")

    @Test
    fun preEpicStoreLoadsUnchanged() = test {
        val file = preEpicFile()
        writePreEpicStore(file)

        val repo = open(file).repo
        assertPreEpicDataLoaded(repo)

        val s = repo.settings.first()
        assertEquals(AppRowLayout.DEFAULT, s.appRowLayout)
        assertEquals("", s.footerNote)
        assertEquals(true, s.showNotificationCount)
        assertEquals(true, s.showNotificationBadges)
        assertEquals(LauncherSettings.DEFAULT_ACTION_BINDINGS, s.actionBindings)
    }

    @Test
    fun loadingPreEpicStoreLeavesFileUntouched() = test {
        val file = preEpicFile()
        writePreEpicStore(file)
        val snapshot = readRaw(file)

        val handle = open(file)
        handle.repo.settings.first()
        handle.repo.favorites.first()
        handle.repo.hiddenApps.first()
        handle.repo.customLabels.first()
        handle.job.cancelAndJoin()

        assertEquals(snapshot, readRaw(file))
        assertEquals(true, snapshot[booleanPreferencesKey("invert_tap_zones")])
    }

    @Test
    fun writingANewSettingKeepsPreEpicData() = test {
        val file = preEpicFile()
        writePreEpicStore(file)
        val snapshot = readRaw(file)

        val handle = open(file)
        handle.repo.setAppRowLayout(AppRowLayout.CENTERED)
        handle.repo.setAction(ActionBinding.DOUBLE_TAP, LauncherAction.LockScreen)
        handle.job.cancelAndJoin()

        // New keys may be added by the write; no existing pre-epic key may change or disappear.
        val after = readRaw(file)
        snapshot.forEach { (key, value) -> assertEquals(key.name, value, after[key]) }

        val fresh = open(file).repo
        assertPreEpicDataLoaded(fresh)
        val s = fresh.settings.first()
        assertEquals(AppRowLayout.CENTERED, s.appRowLayout)
        assertEquals(LauncherAction.LockScreen, s.action(ActionBinding.DOUBLE_TAP))
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private companion object {
        val FAVORITES_LITERAL = listOf(
            "com.example.mail/com.example.mail.Inbox#0",
            "com.example.alpha/.Main#0",
            "com.example.work/com.example.work.Main#10",
            "com.example.zeta/com.example.zeta.Launch#0",
            "com.example.cam/com.example.cam.Camera#0",
            "com.example.notes/com.example.notes.A#B#0",
            "com.example.maps/com.example.maps.Main#0",
            "com.example.books/com.example.books.Library#0",
        )

        val HIDDEN_LITERAL = listOf(
            "com.example.game/com.example.game.Main#0",
            "com.example.work/com.example.work.Main#10",
            "com.example.ads/com.example.ads.Main#0",
        )

        val EXPECTED_FAVORITES = listOf(
            AppKey("com.example.mail/com.example.mail.Inbox", 0L),
            AppKey("com.example.alpha/.Main", 0L),
            AppKey("com.example.work/com.example.work.Main", 10L),
            AppKey("com.example.zeta/com.example.zeta.Launch", 0L),
            AppKey("com.example.cam/com.example.cam.Camera", 0L),
            AppKey("com.example.notes/com.example.notes.A#B", 0L),
            AppKey("com.example.maps/com.example.maps.Main", 0L),
            AppKey("com.example.books/com.example.books.Library", 0L),
        )

        val EXPECTED_HIDDEN = setOf(
            AppKey("com.example.game/com.example.game.Main", 0L),
            AppKey("com.example.work/com.example.work.Main", 10L),
            AppKey("com.example.ads/com.example.ads.Main", 0L),
        )

        val EXPECTED_LABELS = mapOf(
            AppKey("com.example.mail/com.example.mail.Inbox", 0L) to "Post",
            AppKey("com.example.work/com.example.work.Main", 10L) to "Work mail",
            AppKey("com.example.notes/com.example.notes.A#B", 0L) to "Notizen ✎",
            AppKey("com.example.game/com.example.game.Main", 0L) to "Game",
        )
    }
}
