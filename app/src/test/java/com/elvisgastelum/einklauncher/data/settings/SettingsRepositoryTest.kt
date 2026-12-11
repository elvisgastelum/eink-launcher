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
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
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

    private fun open(file: File): Handle {
        val job = Job()
        jobs += job
        val scope = CoroutineScope(Dispatchers.IO + job)
        return Handle(job, SettingsRepository(SettingsDataStore.create(scope, file)))
    }

    private fun newRepo(file: File = File(tmp.root, "settings.preferences_pb")): SettingsRepository =
        open(file).repo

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
        assertEquals(LauncherAction.RefreshScreen, s.action(ActionBinding.DOUBLE_TAP))
        assertEquals(LauncherAction.AppList, s.action(ActionBinding.SWIPE_RIGHT_TO_LEFT))
        assertEquals(LauncherAction.Tasks, s.action(ActionBinding.SWIPE_LEFT_TO_RIGHT))
        assertEquals(LauncherAction.AppList, s.action(ActionBinding.HOME_BUTTON))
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
            setAction(ActionBinding.DOUBLE_TAP, LauncherAction.LockScreen)
            setAction(ActionBinding.SWIPE_RIGHT_TO_LEFT, LauncherAction.OpenApp(key(1)))
            setAction(ActionBinding.SWIPE_LEFT_TO_RIGHT, LauncherAction.DoNothing)
            setAction(ActionBinding.HOME_BUTTON, LauncherAction.Settings)
        }
        first.job.cancelAndJoin()

        val second = open(file)
        val s = second.repo.current()
        assertEquals(AppRowLayout.CENTERED, s.appRowLayout)
        assertEquals("Hello", s.footerNote)
        assertEquals(false, s.showNotificationCount)
        assertEquals(false, s.showNotificationBadges)
        assertEquals(LauncherAction.LockScreen, s.action(ActionBinding.DOUBLE_TAP))
        assertEquals(LauncherAction.OpenApp(key(1)), s.action(ActionBinding.SWIPE_RIGHT_TO_LEFT))
        assertEquals(LauncherAction.DoNothing, s.action(ActionBinding.SWIPE_LEFT_TO_RIGHT))
        assertEquals(LauncherAction.Settings, s.action(ActionBinding.HOME_BUTTON))

        second.repo.setAction(ActionBinding.DOUBLE_TAP, LauncherAction.RefreshScreen)
        assertEquals(LauncherAction.RefreshScreen, second.repo.current().action(ActionBinding.DOUBLE_TAP))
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
    fun unknownStoredActionDecodesToBindingDefault() = test {
        val file = File(tmp.root, "bogus-actions.preferences_pb")
        val job = Job()
        val store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
        store.edit {
            it[stringPreferencesKey("action:double_tap")] = "bogus"
            it[stringPreferencesKey("action:home_button")] = "open_app:broken"
        }
        job.cancelAndJoin()

        val s = newRepo(file).current()
        assertEquals(ActionBinding.DOUBLE_TAP.default, s.action(ActionBinding.DOUBLE_TAP))
        assertEquals(ActionBinding.HOME_BUTTON.default, s.action(ActionBinding.HOME_BUTTON))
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
        assertEquals(LauncherSettings.DEFAULT_ACTION_BINDINGS, s.actionBindings)
    }

    @Test
    fun removeAppDataForPackageKeepsActionBindings() = test {
        val repo = newRepo()
        repo.addFavorite(key(1))
        repo.setAction(ActionBinding.DOUBLE_TAP, LauncherAction.OpenApp(key(1)))
        repo.setAction(ActionBinding.HOME_BUTTON, LauncherAction.OpenApp(key(1)))
        repo.removeAppDataForPackage("com.example.app1", 0L)
        assertTrue(repo.favorites.first().isEmpty())
        val s = repo.current()
        assertEquals(LauncherAction.OpenApp(key(1)), s.action(ActionBinding.DOUBLE_TAP))
        assertEquals(LauncherAction.OpenApp(key(1)), s.action(ActionBinding.HOME_BUTTON))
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
    fun lanNameDefaultsToHibreak() = test {
        val repo = newRepo()
        assertEquals("hibreak", repo.current().lanName)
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
    fun invalidStoredLanNameLoadsAsHibreak() = test {
        val file = File(tmp.root, "lan_name_bogus.preferences_pb")
        val job = Job()
        jobs += job
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), file)
            .edit { it[stringPreferencesKey("lan_name")] = "bad name" }
        job.cancelAndJoin()
        assertEquals("hibreak", open(file).repo.current().lanName)
    }
}
