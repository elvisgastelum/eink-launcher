package com.elvisgastelum.einklauncher.data.settings

import android.content.ComponentName
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()

    @After
    fun cancelScopes() {
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
        jobs.clear()
    }

    private class Handle(val job: Job, val repo: SettingsRepository)

    private fun open(file: File, deviceName: String? = null): Handle = open(file, DeviceNameSource { deviceName })

    private fun open(file: File, source: DeviceNameSource): Handle {
        val job = Job()
        jobs += job
        val scope = CoroutineScope(Dispatchers.IO + job)
        return Handle(job, SettingsRepository(SettingsDataStore.create(scope, file), source))
    }

    private class FakeDeviceName(initial: String?) : DeviceNameSource {
        val name = MutableStateFlow(initial)
        override fun deviceName() = name.value
        override fun changes(): Flow<Unit> = name.map { }
    }

    private fun newRepo(
        file: File = File(tmp.root, "settings.preferences_pb"),
        deviceName: String? = null,
    ): SettingsRepository = open(file, deviceName).repo

    private suspend fun readRaw(file: File): Preferences {
        val job = Job()
        jobs += job
        return SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file).data.first()
    }

    private fun key(n: Int, serial: Long = 0L): AppKey =
        AppKey.of(ComponentName("com.example.app$n", "com.example.app$n.Main"), serial)

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private suspend fun SettingsRepository.current() = settings.first()

    private suspend fun SettingsRepository.addAll(vararg keys: AppKey) = keys.forEach { addFavorite(it) }

    @Test
    fun defaults() = test {
        val repo = newRepo()
        val s = repo.current()
        assertEquals(LauncherSettings(), s)
        assertEquals(TextSize.M, s.textSize)
        assertEquals(ThemeMode.LIGHT, s.theme)
        assertEquals(LauncherTypeface.INTER, s.typeface)
        assertEquals(ClockFormat.AUTOMATIC, s.clockFormat)
        assertEquals(true, s.showDate)
        assertEquals(false, s.refreshFlash)
        assertEquals(10, s.flashEveryNFlips)
        assertEquals(false, s.firstRunDone)
        assertTrue(repo.favorites.first().isEmpty())
        assertTrue(repo.hiddenApps.first().isEmpty())
        assertTrue(repo.customLabels.first().isEmpty())
    }

    @Test
    fun setTextSize() = test {
        val repo = newRepo()
        repo.setTextSize(TextSize.L)
        assertEquals(TextSize.L, repo.current().textSize)
    }

    @Test
    fun setTheme() = test {
        val repo = newRepo()
        repo.setTheme(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.current().theme)
    }

    @Test
    fun setTypeface() = test {
        val repo = newRepo()
        repo.setTypeface(LauncherTypeface.SYSTEM)
        assertEquals(LauncherTypeface.SYSTEM, repo.current().typeface)
    }

    @Test
    fun everyTypefaceStorageIdRoundTrips() = test {
        assertEquals(
            listOf("inter", "public_sans", "atkinson_hyperlegible", "system"),
            LauncherTypeface.entries.map { it.storageId },
        )
        for (face in LauncherTypeface.entries) {
            val repo = newRepo(File(tmp.root, "${face.storageId}.preferences_pb"))
            repo.setTypeface(face)
            assertEquals(face, repo.current().typeface)
        }
    }

    @Test
    fun setClockFormat() = test {
        val repo = newRepo()
        repo.setClockFormat(ClockFormat.H12)
        assertEquals(ClockFormat.H12, repo.current().clockFormat)
        repo.setClockFormat(ClockFormat.H24)
        assertEquals(ClockFormat.H24, repo.current().clockFormat)
    }

    @Test
    fun setShowDate() = test {
        val repo = newRepo()
        repo.setShowDate(false)
        assertEquals(false, repo.current().showDate)
    }

    @Test
    fun setRefreshFlash() = test {
        val repo = newRepo()
        repo.setRefreshFlash(true)
        assertEquals(true, repo.current().refreshFlash)
    }

    @Test
    fun setFlashEveryNFlipsOverrideAndClear() = test {
        val repo = newRepo()
        repo.setFlashEveryNFlips(3)
        assertEquals(3, repo.current().flashEveryNFlips)
        repo.setFlashEveryNFlips(null)
        val s = repo.current()
        assertNull(s.flashEveryNFlipsOverride)
        assertEquals(10, s.flashEveryNFlips)
    }

    @Test
    fun setFirstRunDone() = test {
        val repo = newRepo()
        repo.setFirstRunDone(true)
        assertEquals(true, repo.current().firstRunDone)
    }

    @Test
    fun flashDefaultIsFiveInDarkWithoutOverride() = test {
        val repo = newRepo()
        repo.setTheme(ThemeMode.DARK)
        assertEquals(5, repo.current().flashEveryNFlips)
    }

    @Test
    fun explicitFlashOverrideWinsInDark() = test {
        val repo = newRepo()
        repo.setTheme(ThemeMode.DARK)
        repo.setFlashEveryNFlips(20)
        assertEquals(20, repo.current().flashEveryNFlips)
    }

    @Test
    fun flashEveryNFlipsRejectsZero() = test {
        val repo = newRepo()
        try {
            repo.setFlashEveryNFlips(0)
            throw AssertionError("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun flashEveryNFlipsRejects101() = test {
        val repo = newRepo()
        try {
            repo.setFlashEveryNFlips(101)
            throw AssertionError("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun settingsFlowEmitsChange() = runBlocking {
        withTimeout(30_000) {
            val repo = newRepo()
            val sawFirst = CompletableDeferred<Unit>()
            val changed = async(Dispatchers.IO) {
                repo.settings.onEach { sawFirst.complete(Unit) }.first { it.theme == ThemeMode.DARK }
            }
            sawFirst.await()
            repo.setTheme(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, changed.await().theme)
        }
    }

    @Test
    fun addEightFavoritesPreservesOrder() = test {
        val repo = newRepo()
        val keys = (1..8).map { key(it) }
        keys.forEach { assertEquals(AddFavoriteResult.ADDED, repo.addFavorite(it)) }
        assertEquals(keys, repo.favorites.first())
    }

    @Test
    fun twentyFourFavoritesAddedThenTwentyFifthIsLimitReached() = test {
        val repo = newRepo()
        val keys = (1..24).map { key(it) }
        keys.forEach { assertEquals(AddFavoriteResult.ADDED, repo.addFavorite(it)) }
        assertEquals(AddFavoriteResult.LIMIT_REACHED, repo.addFavorite(key(25)))
        assertEquals(keys, repo.favorites.first())
    }

    @Test
    fun reAddingFavoriteIsAlreadyFavorite() = test {
        val repo = newRepo()
        repo.addFavorite(key(1))
        assertEquals(AddFavoriteResult.ALREADY_FAVORITE, repo.addFavorite(key(1)))
        assertEquals(listOf(key(1)), repo.favorites.first())
    }

    @Test
    fun moveFavoriteUpSwapsWithPrevious() = test {
        val repo = newRepo()
        repo.addAll(key(1), key(2), key(3))
        repo.moveFavoriteUp(key(2))
        assertEquals(listOf(key(2), key(1), key(3)), repo.favorites.first())
    }

    @Test
    fun moveFavoriteDownSwapsWithNext() = test {
        val repo = newRepo()
        repo.addAll(key(1), key(2), key(3))
        repo.moveFavoriteDown(key(2))
        assertEquals(listOf(key(1), key(3), key(2)), repo.favorites.first())
    }

    @Test
    fun moveUpOnFirstIsNoOp() = test {
        val repo = newRepo()
        repo.addAll(key(1), key(2), key(3))
        repo.moveFavoriteUp(key(1))
        assertEquals(listOf(key(1), key(2), key(3)), repo.favorites.first())
    }

    @Test
    fun moveDownOnLastIsNoOp() = test {
        val repo = newRepo()
        repo.addAll(key(1), key(2), key(3))
        repo.moveFavoriteDown(key(3))
        assertEquals(listOf(key(1), key(2), key(3)), repo.favorites.first())
    }

    @Test
    fun moveOfNonFavoriteIsNoOp() = test {
        val repo = newRepo()
        repo.addAll(key(1), key(2))
        repo.moveFavoriteUp(key(9))
        repo.moveFavoriteDown(key(9))
        assertEquals(listOf(key(1), key(2)), repo.favorites.first())
    }

    @Test
    fun removeFavoriteKeepsOrderOfOthers() = test {
        val repo = newRepo()
        repo.addAll(key(1), key(2), key(3))
        repo.removeFavorite(key(2))
        assertEquals(listOf(key(1), key(3)), repo.favorites.first())
    }

    @Test
    fun removeFromFullListAllowsAddingAgain() = test {
        val repo = newRepo()
        (1..SettingsRepository.MAX_FAVORITES).forEach { repo.addFavorite(key(it)) }
        repo.removeFavorite(key(4))
        assertEquals(AddFavoriteResult.ADDED, repo.addFavorite(key(SettingsRepository.MAX_FAVORITES + 1)))
        assertEquals(SettingsRepository.MAX_FAVORITES, repo.favorites.first().size)
        assertEquals(key(SettingsRepository.MAX_FAVORITES + 1), repo.favorites.first().last())
    }

    @Test
    fun removeAppDataForPackageDropsFavoritesHiddenAndLabelsOfThatProfileOnly() = test {
        val repo = newRepo()
        val otherActivity = AppKey.of(ComponentName("com.example.app2", "com.example.app2.Other"), 0L)
        repo.addAll(key(1), key(2), key(3), key(2, serial = 10L), key(20))
        repo.setHidden(otherActivity, true)
        repo.setHidden(key(2, serial = 10L), true)
        repo.setHidden(key(4), true)
        repo.setCustomLabel(key(2), "Two")
        repo.setCustomLabel(otherActivity, "Other")
        repo.setCustomLabel(key(2, serial = 10L), "Work two")
        repo.setCustomLabel(key(1), "One")

        repo.removeAppDataForPackage("com.example.app2", userSerial = 0L)

        assertEquals(listOf(key(1), key(3), key(20)), repo.favorites.first())
        assertEquals(setOf(key(2, serial = 10L), key(4)), repo.hiddenApps.first())
        assertEquals(mapOf(key(2, serial = 10L) to "Work two", key(1) to "One"), repo.customLabels.first())
    }

    @Test
    fun removeAppDataForPackageInWorkProfileKeepsPersonalProfileData() = test {
        val repo = newRepo()
        repo.addAll(key(2), key(2, serial = 10L))
        repo.setCustomLabel(key(2), "Mine")
        repo.setCustomLabel(key(2, serial = 10L), "Work")
        repo.setHidden(key(3), true)
        repo.setHidden(key(3, serial = 10L), true)

        repo.removeAppDataForPackage("com.example.app2", userSerial = 10L)
        repo.removeAppDataForPackage("com.example.app3", userSerial = 10L)

        assertEquals(listOf(key(2)), repo.favorites.first())
        assertEquals(mapOf(key(2) to "Mine"), repo.customLabels.first())
        assertEquals(setOf(key(3)), repo.hiddenApps.first())
    }

    @Test
    fun removeAppDataForPackageWithNoMatchKeepsEverything() = test {
        val repo = newRepo()
        repo.addAll(key(1), key(2))
        repo.setHidden(key(3), true)
        repo.setCustomLabel(key(1), "One")
        repo.removeAppDataForPackage("com.example.missing", userSerial = 0L)
        assertEquals(listOf(key(1), key(2)), repo.favorites.first())
        assertEquals(setOf(key(3)), repo.hiddenApps.first())
        assertEquals(mapOf(key(1) to "One"), repo.customLabels.first())
    }

    @Test
    fun removeAppDataForPackageOnEmptySettingsIsNoOp() = test {
        val repo = newRepo()
        repo.removeAppDataForPackage("com.example.app1", userSerial = 0L)
        assertTrue(repo.favorites.first().isEmpty())
        assertTrue(repo.hiddenApps.first().isEmpty())
        assertTrue(repo.customLabels.first().isEmpty())
    }

    @Test
    fun removeAppDataForPackagePersistsAcrossReopen() = test {
        val file = File(tmp.root, "remove-package.preferences_pb")
        val first = open(file)
        first.repo.addAll(key(1), key(2))
        first.repo.setCustomLabel(key(1), "One")
        first.repo.removeAppDataForPackage("com.example.app1", userSerial = 0L)
        first.job.cancelAndJoin()

        val second = newRepo(file)
        assertEquals(listOf(key(2)), second.favorites.first())
        assertTrue(second.customLabels.first().isEmpty())
    }

    @Test
    fun hidingRemovesFromFavoritesAndMarksHidden() = test {
        val repo = newRepo()
        repo.addAll(key(1), key(2))
        repo.setHidden(key(1), true)
        assertEquals(listOf(key(2)), repo.favorites.first())
        assertEquals(setOf(key(1)), repo.hiddenApps.first())
    }

    @Test
    fun unhidingDoesNotRestoreFavorite() = test {
        val repo = newRepo()
        repo.addFavorite(key(1))
        repo.setHidden(key(1), true)
        repo.setHidden(key(1), false)
        assertTrue(repo.hiddenApps.first().isEmpty())
        assertTrue(repo.favorites.first().isEmpty())
    }

    @Test
    fun addFavoriteOnHiddenKeyIsHidden() = test {
        val repo = newRepo()
        repo.addFavorite(key(2))
        repo.setHidden(key(1), true)
        assertEquals(AddFavoriteResult.HIDDEN, repo.addFavorite(key(1)))
        assertEquals(listOf(key(2)), repo.favorites.first())
    }

    @Test
    fun customLabelShows() = test {
        val repo = newRepo()
        repo.setCustomLabel(key(1), "Mail")
        assertEquals(mapOf(key(1) to "Mail"), repo.customLabels.first())
    }

    @Test
    fun customLabelWithSpecialCharsRoundTrips() = test {
        val repo = newRepo()
        repo.setCustomLabel(key(1), "a/b#c\nd")
        assertEquals("a/b#c\nd", repo.customLabels.first()[key(1)])
    }

    @Test
    fun nullLabelClears() = test {
        val repo = newRepo()
        repo.setCustomLabel(key(1), "Mail")
        repo.setCustomLabel(key(1), null)
        assertTrue(repo.customLabels.first().isEmpty())
    }

    @Test
    fun blankLabelClears() = test {
        val repo = newRepo()
        repo.setCustomLabel(key(1), "Mail")
        repo.setCustomLabel(key(1), "  ")
        assertTrue(repo.customLabels.first().isEmpty())
    }

    @Test
    fun keysArePerUserSerial() = test {
        val repo = newRepo()
        val owner = key(1, 0L)
        val work = key(1, 10L)
        assertEquals(AddFavoriteResult.ADDED, repo.addFavorite(owner))
        assertEquals(AddFavoriteResult.ADDED, repo.addFavorite(work))
        assertEquals(listOf(owner, work), repo.favorites.first())
    }

    @Test
    fun everythingPersistsAcrossRepositories() = test {
        val file = File(tmp.root, "persist.preferences_pb")
        val first = open(file)
        with(first.repo) {
            setTextSize(TextSize.XL)
            setTheme(ThemeMode.DARK)
            setClockFormat(ClockFormat.H24)
            setFirstRunDone(true)
            addFavorite(key(3))
            addFavorite(key(1))
            setHidden(key(5), true)
            setCustomLabel(key(1), "Mail")
        }
        val expectedSettings = first.repo.current()
        first.job.cancelAndJoin()

        val second = newRepo(file)
        assertEquals(expectedSettings, second.current())
        assertEquals(TextSize.XL, second.current().textSize)
        assertEquals(ThemeMode.DARK, second.current().theme)
        assertEquals(ClockFormat.H24, second.current().clockFormat)
        assertEquals(true, second.current().firstRunDone)
        assertEquals(listOf(key(3), key(1)), second.favorites.first())
        assertEquals(setOf(key(5)), second.hiddenApps.first())
        assertEquals(mapOf(key(1) to "Mail"), second.customLabels.first())
    }

    @Test
    fun corruptFileFallsBackToDefaults() = test {
        val file = File(tmp.root, "corrupt.preferences_pb")
        file.writeBytes("not a protobuf".toByteArray())
        val repo = newRepo(file)
        assertEquals(LauncherSettings(), repo.current())
        assertTrue(repo.favorites.first().isEmpty())
        // Writing only succeeds if the corruption handler replaced the file.
        repo.setTheme(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, repo.current().theme)
    }

    @Test
    fun transientReadErrorEmitsDefaultsThenRecovers() = test {
        val stored = mutablePreferencesOf(stringPreferencesKey("theme") to "dark")
        var reads = 0
        val flaky = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow {
                if (reads++ == 0) throw IOException("disk busy")
                emit(stored)
            }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) = stored
        }
        val emitted = SettingsRepository(flaky).settings.take(2).toList()
        assertEquals(listOf(LauncherSettings(), LauncherSettings(theme = ThemeMode.DARK)), emitted)
    }

    @Test
    fun unknownStorageIdsDecodeToDefaults() {
        assertEquals(TextSize.DEFAULT, TextSize.fromStorageId("bogus"))
        assertEquals(ThemeMode.DEFAULT, ThemeMode.fromStorageId("bogus"))
        assertEquals(LauncherTypeface.DEFAULT, LauncherTypeface.fromStorageId("bogus"))
        assertEquals(ClockFormat.DEFAULT, ClockFormat.fromStorageId("bogus"))
        assertEquals(AppRowLayout.DEFAULT, AppRowLayout.fromStorageId("bogus"))
    }

    @Test
    fun newSettingsDefaults() = test {
        val s = newRepo().current()
        assertEquals(AppRowLayout.LEFT, s.appRowLayout)
        assertEquals("", s.footerNote)
        assertEquals(true, s.showNotificationCount)
        assertEquals(true, s.showNotificationBadges)
    }

    @Test
    fun newSettingsRoundTripAcrossRepositories() = test {
        val file = File(tmp.root, "new-settings.preferences_pb")
        val first = open(file)
        with(first.repo) {
            setAppRowLayout(AppRowLayout.CENTERED)
            setFooterNote("Hello")
            setShowNotificationCount(false)
            setShowNotificationBadges(false)
        }
        first.job.cancelAndJoin()

        val second = open(file)
        val s = second.repo.current()
        assertEquals(AppRowLayout.CENTERED, s.appRowLayout)
        assertEquals("Hello", s.footerNote)
        assertEquals(false, s.showNotificationCount)
        assertEquals(false, s.showNotificationBadges)
    }

    @Test
    fun footerNoteIsSingleLineAndEmptyClears() = test {
        val repo = newRepo()
        repo.setFooterNote("a\nb\r\nc d")
        assertEquals("a b c d", repo.current().footerNote)
        repo.setFooterNote("")
        assertEquals("", repo.current().footerNote)
    }

    @Test
    fun storeWrittenByCurrentBuildLoadsUnchanged() = test {
        val file = File(tmp.root, "legacy.preferences_pb")
        val favorites = (1..8).map { key(it) }
        val hidden = setOf(key(20), key(21, serial = 10L))
        val job = Job()
        val store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
        store.edit {
            it[stringPreferencesKey("text_size")] = "l"
            it[stringPreferencesKey("theme")] = "dark"
            it[stringPreferencesKey("typeface")] = "atkinson_hyperlegible"
            it[stringPreferencesKey("clock_format")] = "24h"
            it[booleanPreferencesKey("show_date")] = false
            it[booleanPreferencesKey("invert_tap_zones")] = true
            it[booleanPreferencesKey("refresh_flash")] = true
            it[intPreferencesKey("flash_every_n_flips")] = 7
            it[booleanPreferencesKey("first_run_done")] = true
            it[stringPreferencesKey("favorites")] = favorites.joinToString("\n") { k -> k.serialized }
            it[stringSetPreferencesKey("hidden_apps")] = hidden.mapTo(mutableSetOf()) { k -> k.serialized }
            it[stringPreferencesKey("label:" + key(1).serialized)] = "One"
            it[stringPreferencesKey("label:" + key(2, serial = 10L).serialized)] = "Two"
        }
        job.cancelAndJoin()

        val repo = newRepo(file)
        val s = repo.current()
        assertEquals(TextSize.L, s.textSize)
        assertEquals(ThemeMode.DARK, s.theme)
        assertEquals(LauncherTypeface.ATKINSON_HYPERLEGIBLE, s.typeface)
        assertEquals(ClockFormat.H24, s.clockFormat)
        assertEquals(false, s.showDate)
        assertEquals(true, s.refreshFlash)
        assertEquals(7, s.flashEveryNFlips)
        assertEquals(true, s.firstRunDone)
        assertEquals(favorites, repo.favorites.first())
        assertEquals(hidden, repo.hiddenApps.first())
        assertEquals(mapOf(key(1) to "One", key(2, serial = 10L) to "Two"), repo.customLabels.first())
        assertEquals(AppRowLayout.LEFT, s.appRowLayout)
        assertEquals("", s.footerNote)
        assertEquals(true, s.showNotificationCount)
        assertEquals(true, s.showNotificationBadges)
    }

    @Test
    fun removingAnAppsDataLeavesSavedGestureBindingsUntouched() = test {
        val file = File(tmp.root, "removal-bindings.preferences_pb")
        val openApp = "open_app:" + key(1).serialized
        val setup = Job()
        jobs += setup
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + setup), file).edit {
            it[stringPreferencesKey("action:double_tap")] = openApp
            it[stringPreferencesKey("action:home_button")] = "lock_screen"
        }
        setup.cancelAndJoin()

        val handle = open(file)
        handle.repo.addFavorite(key(1))
        handle.repo.removeAppDataForPackage("com.example.app1", 0L)
        assertTrue(handle.repo.favorites.first().isEmpty())
        handle.job.cancelAndJoin()

        val read = Job()
        jobs += read
        val raw = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + read), file).data.first()
        read.cancelAndJoin()
        assertEquals(openApp, raw[stringPreferencesKey("action:double_tap")])
        assertEquals("lock_screen", raw[stringPreferencesKey("action:home_button")])
    }

    @Test
    fun appKeyParseRoundTripsAndRejectsMalformed() {
        assertEquals(key(1), AppKey.parse(key(1).serialized))
        assertNull(AppKey.parse(""))
        assertNull(AppKey.parse("noserial"))
        assertNull(AppKey.parse("a#x"))
        assertNull(AppKey.parse("#5"))
        val withHash = AppKey.of(ComponentName("com.example", "com.example.A#B"), 10L)
        assertEquals(withHash, AppKey.parse(withHash.serialized))
        assertNull(AppKey.ofOrNull(ComponentName("com.example", "com.example.A\nB"), 0L))
    }

    @Test
    fun tasksOnHomeDefaultsToThisWeek() = test {
        val repo = newRepo()
        assertEquals(TasksOnHome.THIS_WEEK, repo.current().tasksOnHome)
    }

    @Test
    fun tasksOnHomeRoundTripsAcrossRepositories() = test {
        val file = File(tmp.root, "tasks_on_home.preferences_pb")
        TasksOnHome.entries.forEach { choice ->
            val handle = open(file)
            handle.repo.setTasksOnHome(choice)
            handle.job.cancelAndJoin()
            val reader = open(file)
            assertEquals(choice, reader.repo.current().tasksOnHome)
            reader.job.cancelAndJoin()
        }
    }

    @Test
    fun tasksOnHomeIsStoredAsItsStorageIdUnderTasksOnHome() = test {
        val file = File(tmp.root, "tasks_on_home_key.preferences_pb")
        val handle = open(file)
        handle.repo.setTasksOnHome(TasksOnHome.THIS_SPRINT)
        handle.job.cancelAndJoin()
        val job = Job()
        jobs += job
        val raw = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file).data.first()
        assertEquals("this_sprint", raw[stringPreferencesKey("tasks_on_home")])
    }

    @Test
    fun unknownStoredTasksOnHomeLoadsAsTheDefault() = test {
        val file = File(tmp.root, "tasks_on_home_bogus.preferences_pb")
        val job = Job()
        jobs += job
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
            .edit { it[stringPreferencesKey("tasks_on_home")] = "bogus" }
        job.cancelAndJoin()
        assertEquals(TasksOnHome.THIS_WEEK, open(file).repo.current().tasksOnHome)
    }

    @Test
    fun hapticFeedbackDefaultsToLight() = test {
        val repo = newRepo()
        assertEquals(HapticFeedback.LIGHT, repo.current().hapticFeedback)
    }

    @Test
    fun hapticFeedbackRoundTripsAcrossRepositories() = test {
        val file = File(tmp.root, "haptic_feedback.preferences_pb")
        listOf(HapticFeedback.OFF, HapticFeedback.STRONG).forEach { choice ->
            val handle = open(file)
            handle.repo.setHapticFeedback(choice)
            handle.job.cancelAndJoin()
            val reader = open(file)
            assertEquals(choice, reader.repo.current().hapticFeedback)
            reader.job.cancelAndJoin()
        }
    }

    @Test
    fun hapticFeedbackIsStoredByItsStorageId() = test {
        val file = File(tmp.root, "haptic_feedback_key.preferences_pb")
        listOf(
            HapticFeedback.OFF to "off",
            HapticFeedback.LIGHT to "light",
            HapticFeedback.STRONG to "strong",
        ).forEach { (choice, storageId) ->
            val handle = open(file)
            handle.repo.setHapticFeedback(choice)
            handle.job.cancelAndJoin()
            val job = Job()
            jobs += job
            val raw = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file).data.first()
            job.cancelAndJoin()
            assertEquals(storageId, raw[stringPreferencesKey("haptic_feedback")])
        }
    }

    @Test
    fun unknownHapticFeedbackLoadsAsLight() = test {
        val file = File(tmp.root, "haptic_feedback_bogus.preferences_pb")
        val job = Job()
        jobs += job
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
            .edit { it[stringPreferencesKey("haptic_feedback")] = "bogus" }
        job.cancelAndJoin()
        assertEquals(HapticFeedback.LIGHT, open(file).repo.current().hapticFeedback)
    }

    @Test
    fun lanNameDefaultsToThePhonesNameAndIsNeverStored() = test {
        val file = File(tmp.root, "lan_name_default.preferences_pb")
        val handle = open(file, "Hibreak S")
        assertEquals("hibreak-s", handle.repo.current().lanName)
        handle.job.cancelAndJoin()
        assertNull(readRaw(file)[stringPreferencesKey("lan_name")])
    }

    @Test
    fun lanNameFallsBackToEinkLauncherWithoutAUsablePhoneName() = test {
        assertEquals("eink-launcher", newRepo(deviceName = null).current().lanName)
        val other = File(tmp.root, "lan_name_unusable.preferences_pb")
        assertEquals("eink-launcher", newRepo(other, "!!!").current().lanName)
    }

    @Test
    fun aStoredLanNameWinsOverThePhonesName() = test {
        val file = File(tmp.root, "lan_name_wins.preferences_pb")
        val handle = open(file, "Hibreak S")
        assertTrue(handle.repo.setLanName("kitchen"))
        assertEquals("kitchen", handle.repo.current().lanName)
        handle.job.cancelAndJoin()
        val reader = open(file, "Hibreak S")
        assertEquals("kitchen", reader.repo.current().lanName)
        reader.job.cancelAndJoin()
        assertEquals("kitchen", readRaw(file)[stringPreferencesKey("lan_name")])
    }

    @Test
    fun defaultLanNameIsThePhonesNameEvenWithANameStored() = test {
        val repo = newRepo(deviceName = "Elvis's Phone")
        assertTrue(repo.setLanName("kitchen"))
        assertEquals("elviss-phone", repo.defaultLanName())
        assertEquals("kitchen", repo.current().lanName)
    }

    @Test
    fun aRenamedPhoneChangesTheDefaultForALongLivedCollector() = test {
        val fake = FakeDeviceName("Hibreak S")
        val repo = open(File(tmp.root, "settings.preferences_pb"), fake).repo
        val seen = MutableStateFlow<String?>(null)
        val collector = CoroutineScope(Dispatchers.IO).launch { repo.settings.collect { seen.value = it.lanName } }
        try {
            seen.first { it == "hibreak-s" }
            fake.name.value = "Reader"
            seen.first { it == "reader" }
        } finally {
            collector.cancelAndJoin()
        }
    }

    @Test
    fun aRenamedPhoneLeavesAStoredNameAlone() = test {
        val fake = FakeDeviceName("Hibreak S")
        val repo = open(File(tmp.root, "settings.preferences_pb"), fake).repo
        assertTrue(repo.setLanName("kitchen"))
        fake.name.value = "Reader"
        assertEquals("kitchen", repo.current().lanName)
    }

    @Test
    fun savingANameEqualToThePhonesDefaultStoresIt() = test {
        val file = File(tmp.root, "settings.preferences_pb")
        val fake = FakeDeviceName("Hibreak S")
        val handle = open(file, fake)
        assertTrue(handle.repo.setLanName("kitchen"))
        assertTrue(handle.repo.setLanName("Hibreak-S"))
        assertEquals("hibreak-s", handle.repo.current().lanName)
        fake.name.value = "Reader"
        assertEquals("hibreak-s", handle.repo.current().lanName)
        handle.job.cancelAndJoin()
        assertEquals("hibreak-s", readRaw(file)[stringPreferencesKey("lan_name")])
    }

    @Test
    fun savingTheStoredNameUnchangedKeepsItWhenItEqualsThePhonesDefault() = test {
        val file = File(tmp.root, "settings.preferences_pb")
        val fake = FakeDeviceName("Kitchen")
        val handle = open(file, fake)
        assertTrue(handle.repo.setLanName("kitchen"))
        assertTrue(handle.repo.setLanName("kitchen"))
        fake.name.value = "Reader"
        assertEquals("kitchen", handle.repo.current().lanName)
        handle.job.cancelAndJoin()
        assertEquals("kitchen", readRaw(file)[stringPreferencesKey("lan_name")])
    }

    @Test
    fun lanNameRoundTripsAcrossRepositories() = test {
        val file = File(tmp.root, "lan_name.preferences_pb")
        val handle = open(file)
        assertTrue(handle.repo.setLanName("my-phone-2"))
        handle.job.cancelAndJoin()
        val reader = open(file)
        assertEquals("my-phone-2", reader.repo.current().lanName)
        reader.job.cancelAndJoin()
    }

    @Test
    fun lanNameIsStoredNormalizedUnderLanName() = test {
        val file = File(tmp.root, "lan_name_key.preferences_pb")
        val handle = open(file)
        assertTrue(handle.repo.setLanName("My-Phone"))
        handle.job.cancelAndJoin()
        val job = Job()
        jobs += job
        val raw = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file).data.first()
        assertEquals("my-phone", raw[stringPreferencesKey("lan_name")])
    }

    @Test
    fun invalidLanNameStoresNothingAndKeepsThePreviousName() = test {
        val repo = newRepo()
        assertTrue(repo.setLanName("kitchen"))
        assertEquals(false, repo.setLanName("bad name"))
        assertEquals("kitchen", repo.current().lanName)
    }

    @Test
    fun invalidStoredLanNameLoadsAsThePhonesNameAndStaysAsStored() = test {
        val file = File(tmp.root, "lan_name_bogus.preferences_pb")
        val job = Job()
        jobs += job
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
            .edit { it[stringPreferencesKey("lan_name")] = "bad name" }
        job.cancelAndJoin()
        val handle = open(file, "Hibreak S")
        assertEquals("hibreak-s", handle.repo.current().lanName)
        handle.job.cancelAndJoin()
        assertEquals("bad name", readRaw(file)[stringPreferencesKey("lan_name")])
    }

    @Test
    fun savedGestureBindingsNamingRemovedOrUnknownActionsLoadAndStayByteForByte() = test {
        val file = File(tmp.root, "bindings.preferences_pb")
        val saved = mapOf(
            "action:double_tap" to "lock_screen",
            "action:swipe_left_to_right" to "recent_apps",
            "action:swipe_right_to_left" to "notifications_panel",
            "action:home_button" to "nothing",
            "action:home_button_x" to "not-an-action",
        )
        suspend fun editRaw(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
            val job = Job()
            jobs += job
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file).edit { block(it) }
            job.cancelAndJoin()
        }
        suspend fun readRaw(): Map<String, Any> {
            val job = Job()
            jobs += job
            val data = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file).data.first()
            job.cancelAndJoin()
            return data.asMap().mapKeys { it.key.name }
        }
        editRaw { prefs ->
            saved.forEach { (k, v) -> prefs[stringPreferencesKey(k)] = v }
            prefs[stringPreferencesKey("theme")] = "dark"
        }
        val before = file.readBytes()

        val handle = open(file)
        handle.repo.settings.first()
        assertTrue("loading changed the file", before.contentEquals(file.readBytes()))

        handle.repo.setFooterNote("A note")
        assertEquals("A note", handle.repo.settings.first().footerNote)
        handle.job.cancelAndJoin()

        val after = readRaw()
        saved.forEach { (k, v) -> assertEquals(k, v, after[k]) }
    }
}
