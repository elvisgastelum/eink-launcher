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
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavHost
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import com.elvisgastelum.einklauncher.ui.settings.pagePosition
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.settings.swipeToNextPage
import com.elvisgastelum.einklauncher.ui.settings.swipeToPreviousPage
import com.elvisgastelum.einklauncher.ui.tasks.testTasksRepository
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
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
        settle()
        var guard = 0
        while (!tagExists(HOME_SCREEN_TAG) && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
    }

    fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    /** Waits until [condition] holds for the stored state, then lets the UI catch up. */
    fun await(condition: suspend SettingsRepository.() -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        var met = runBlocking { repository.condition() }
        while (!met && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            met = runBlocking { repository.condition() }
        }
        assertTrue("stored state did not reach the expected condition within 5s", met)
        settle()
        settle()
    }

    /** Waits until the screen shows [condition]; [await] only waits for the stored state. */
    fun awaitUi(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        var met = condition()
        while (!met && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            settle()
            met = condition()
        }
        assertTrue("screen did not reach the expected condition within 5s", met)
    }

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
        settle()
    }

    /**
     * Home, swipe right to left to the list, the Settings row, the [section] row, then the named settings row.
     * [section] defaults to "More", the only section whose rows the callers (Favorites order, Hidden apps) open.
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
        reveal(section)
        click(section)
        reveal(row)
        click(row)
    }

    /** Texts of every node starting an app label ("App x"), in tree order. */
    fun appLabels(): List<String> = compose.onAllNodes(hasText("App ", substring = true))
        .fetchSemanticsNodes()
        .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }

    /** From a settings sub-page back to home: Back to the section, Back to the main list, Close, then system Back. */
    fun backToHome() {
        click("Back")
        click("Back")
        click("Close")
        pressBack()
    }
}
