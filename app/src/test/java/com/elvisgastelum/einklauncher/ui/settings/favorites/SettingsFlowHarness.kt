package com.elvisgastelum.einklauncher.ui.settings.favorites

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavHost
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SECTION_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.pagePosition
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.settings.settleUntilStoredListShows
import com.elvisgastelum.einklauncher.ui.settings.swipeToNextPage
import com.elvisgastelum.einklauncher.ui.settings.swipeToPreviousPage
import com.elvisgastelum.einklauncher.ui.settleUntil
import com.elvisgastelum.einklauncher.ui.tasks.testTasksRepository
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * A live mini-host mirroring MainActivity for the settings sub-screen tests: settings, favorites and hidden apps
 * are collected from a real repository and rendered through LauncherNavHost, so every change is reflected on home,
 * in the list and in search exactly as in production.
 */
internal class SettingsFlowHarness(
    val compose: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>,
    storageDir: File,
    private val baseApps: List<AppEntry>,
) {
    private val job = Job()
    val repository = SettingsRepository(
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(storageDir, "settings.preferences_pb")),
    )

    private val tasksRepository = testTasksRepository(job, storageDir)

    /** What the host last drew: the stored settings (null until read), favorites and hidden apps. */
    private var drawn = StoredState(null, emptyList(), emptySet())

    private data class StoredState(val settings: LauncherSettings?, val favorites: List<AppKey>, val hidden: Set<AppKey>)

    /** Apps launched through the host, in order. */
    val launched = mutableListOf<AppEntry>()

    fun start() {
        compose.mainClock.autoAdvance = false
    }

    fun stop() {
        runBlocking { job.cancelAndJoin() }
    }

    /** Renders the host at [textSize]; [seed] runs first against the repository, firstRunDone is already true. */
    fun show(textSize: TextSize = TextSize.DEFAULT, seed: suspend SettingsRepository.() -> Unit = {}) {
        runBlocking {
            repository.setFirstRunDone(true)
            repository.seed()
        }
        val navigator = LauncherNavigator(SavedStateHandle(), onScreenSwap = {})
        compose.setContent {
            val settings by repository.settings.collectAsState(initial = null)
            val favorites by repository.favorites.collectAsState(initial = emptyList())
            val hidden by repository.hiddenApps.collectAsState(initial = emptySet())
            drawn = StoredState(settings, favorites, hidden)
            val apps = remember(hidden) { baseApps.map { it.copy(isHidden = it.key in hidden) } }
            EInkTheme(textSize = textSize) {
                LauncherNavHost(
                    navigator = navigator,
                    settings = settings,
                    apps = apps,
                    favorites = favorites,
                    repository = repository,
                    tasksRepository = tasksRepository,
                    onLaunch = { launched += it },
                    onRefreshEvent = {},
                )
            }
        }
        awaitDrawn()
        awaitTag(HOME_SCREEN_TAG)
    }

    fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    /**
     * Waits until [condition] holds for the stored state and the host has drawn that state. A screen that reads the
     * store itself (Favorites order, Hidden apps) can still be behind: wait for what it shows with [awaitUi].
     */
    fun await(condition: suspend SettingsRepository.() -> Boolean) {
        compose.settleUntil("the stored state meets the condition", ::settle) { runBlocking { repository.condition() } }
        awaitDrawn()
    }

    /** Waits until the host has drawn the settings, favorites and hidden apps as stored. */
    private fun awaitDrawn() = compose.settleUntil("the host draws the stored state", ::settle) {
        drawn == runBlocking { StoredState(repository.settings.first(), favorites(), hidden()) }
    }

    /** Waits until the screen shows [condition]; [await] only waits for the stored state and the host. */
    fun awaitUi(condition: () -> Boolean) =
        compose.settleUntil("the screen meets the condition", ::settle, condition)

    private fun awaitTag(tag: String) = compose.settleUntil("$tag shows", ::settle) { tagExists(tag) }

    fun favorites(): List<AppKey> = runBlocking { repository.favorites.first() }

    fun hidden(): Set<AppKey> = runBlocking { repository.hiddenApps.first() }

    fun clickable(text: String) = hasText(text, substring = true) and hasClickAction()

    fun exists(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    fun existsClickable(text: String) = compose.onAllNodes(clickable(text)).fetchSemanticsNodes().isNotEmpty()

    fun tagExists(tag: String) = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    fun click(text: String) {
        compose.onNode(clickable(text)).performClick()
        settle()
    }

    /** Swipes back to the first page, then forward until a node containing [text] is on screen. */
    fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    fun swipeUpOnPage() = compose.swipeToNextPage(::settle)

    fun swipeDownOnPage() = compose.swipeToPreviousPage(::settle)

    /** Current page (0-based) and page count; (0, 1) without dots. */
    fun position(): Pair<Int, Int> = compose.pagePosition()

    fun swipeLeftOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { swipeLeft() }
        settle()
    }

    fun swipeRightOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { swipeRight() }
        settle()
    }

    fun doubleTapOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { doubleClick(Offset(5f, centerY)) }
        settle()
    }

    fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    /** Opens the list from home with the default right-to-left swipe. */
    fun openListFromHome() {
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeLeft() }
        awaitTag(APP_LIST_SCREEN_TAG)
    }

    /**
     * Home, swipe right to left to the list, the Settings row, the [section] row, then the named settings row.
     * [section] defaults to "More", the only section whose rows the callers (Favorites order, Hidden apps) open.
     * Waits for each screen before the next tap, and for the opened one to show its stored list.
     */
    fun openSettingsScreen(row: String, section: String = "More") {
        openListFromHome()
        // The list pages by swipe; the Settings row ends its last page.
        var guard = 0
        while (!existsClickable("Settings") && guard++ < 10) {
            compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeUp() }
            settle()
        }
        click("Settings")
        awaitTag(SETTINGS_SCREEN_TAG)
        reveal(section)
        click(section)
        awaitTag(SETTINGS_SECTION_SCREEN_TAG)
        reveal(row)
        click(row)
        compose.settleUntilStoredListShows(::settle)
    }

    /** Texts of every node starting an app label ("App x"), in tree order. */
    fun appLabels(): List<String> = compose.onAllNodes(hasText("App ", substring = true))
        .fetchSemanticsNodes()
        .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }

    /** From a settings sub-page back to the app list: Back to the section, Back to the main list, then Close. */
    fun backToAppList() {
        click("Back")
        awaitTag(SETTINGS_SECTION_SCREEN_TAG)
        click("Back")
        awaitTag(SETTINGS_SCREEN_TAG)
        click("Close")
        awaitTag(APP_LIST_SCREEN_TAG)
    }

    /** From a settings sub-page back to home: to the app list, then system Back. */
    fun backToHome() {
        backToAppList()
        pressBack()
        awaitTag(HOME_SCREEN_TAG)
    }
}
