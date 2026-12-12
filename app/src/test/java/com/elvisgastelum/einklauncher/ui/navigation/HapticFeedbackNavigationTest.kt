package com.elvisgastelum.einklauncher.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.HapticFeedback
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.haptics.LocalHaptics
import com.elvisgastelum.einklauncher.ui.haptics.RecordingHaptics
import com.elvisgastelum.einklauncher.ui.haptics.pageTickFeedback
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.tasks.testTasksRepository
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** The app shell hands every screen the stored "Haptic feedback" choice: a page swipe ticks (or not) accordingly. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HapticFeedbackNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var store: DataStore<Preferences>
    private lateinit var repository: SettingsRepository
    private lateinit var tasksRepository: TasksRepository
    private val haptics = RecordingHaptics()

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb"))
        repository = SettingsRepository(store)
        tasksRepository = testTasksRepository(job, tmp.root)
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun app(index: Int): AppEntry {
        val name = "App %02d".format(index)
        return AppEntry(AppKey("com.example.app$index/.Main", 0), label = name, isSystemApp = false, isHidden = false)
    }

    private fun settle() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun exists(text: String): Boolean = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** Shows the app list through the real host with the stored settings, [stored] written first when not null. */
    private fun showAppList(stored: HapticFeedback?) {
        val settings = runBlocking {
            repository.setFirstRunDone(true)
            if (stored != null) repository.setHapticFeedback(stored)
            repository.settings.first()
        }
        compose.setContent {
            CompositionLocalProvider(LocalHaptics provides haptics) {
                EInkTheme {
                    LauncherNavHost(
                        navigator = LauncherNavigator(SavedStateHandle(), onScreenSwap = {}),
                        settings = settings,
                        apps = List(40, ::app),
                        favorites = listOf(AppKey("com.example.app0/.Main", 0)),
                        repository = repository,
                        tasksRepository = tasksRepository,
                        onLaunch = {},
                        onRefreshEvent = {},
                        onFlash = {},
                    )
                }
            }
        }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeLeft() }
        settle()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertExists()
        assertTrue(exists("App 00"))
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    private fun swipeNext() {
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeUp() }
        settle()
    }

    @Test
    fun storedOffChangesThePageAndPerformsNothing() {
        showAppList(HapticFeedback.OFF)
        swipeNext()
        assertFalse(exists("App 00"))
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun storedStrongPerformsTheStrongTick() {
        showAppList(HapticFeedback.STRONG)
        swipeNext()
        assertFalse(exists("App 00"))
        assertEquals(listOf(pageTickFeedback(HapticFeedback.STRONG)), haptics.performed)
    }

    @Test
    fun nothingStoredPerformsTheLightTick() {
        showAppList(null)
        swipeNext()
        assertFalse(exists("App 00"))
        assertEquals(listOf(pageTickFeedback(HapticFeedback.LIGHT)), haptics.performed)
    }
}
