package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.elvisgastelum.einklauncher.accessibility.GlobalAction
import com.elvisgastelum.einklauncher.accessibility.SystemActions
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.notifications.NotificationListenerSource
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavHost
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import com.elvisgastelum.einklauncher.ui.permissions.OptInServices
import com.elvisgastelum.einklauncher.ui.search.LAUNCHER_SETTINGS_LABEL
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.tasks.testTasksRepository
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import java.io.File

/** A system-actions fake whose service is on or off and that records what it performed. */
internal class FakeSystemActions(enabled: Boolean) : SystemActions {
    override val isEnabled: StateFlow<Boolean> = MutableStateFlow(enabled)
    val performed = mutableListOf<GlobalAction>()

    override fun perform(action: GlobalAction): Boolean {
        performed += action
        return true
    }
}

/**
 * A live mini-host for the gesture settings tests: LauncherNavHost over a real repository, with the accessibility
 * service on or off ([systemActions]) and an [installed] app list the test can shrink to uninstall an app.
 */
internal class ActionsTestHost(
    val compose: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>,
    storageDir: File,
    apps: List<AppEntry>,
    private val systemActions: FakeSystemActions = FakeSystemActions(enabled = false),
) {
    private val job = Job()
    val repository = SettingsRepository(
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(storageDir, "settings.preferences_pb")),
    )
    private val tasksRepository = testTasksRepository(job, storageDir)
    private val installed = mutableStateOf(apps)

    fun start() {
        compose.mainClock.autoAdvance = false
    }

    fun stop() {
        runBlocking { job.cancelAndJoin() }
    }

    fun uninstall(app: AppEntry) {
        installed.value = installed.value.filterNot { it.key == app.key }
        settle()
    }

    fun show(seed: suspend SettingsRepository.() -> Unit = {}) {
        runBlocking {
            repository.setFirstRunDone(true)
            repository.seed()
        }
        val navigator = LauncherNavigator(SavedStateHandle(), onScreenSwap = {})
        val services = OptInServices(NotificationListenerSource(flowOf(emptySet())), systemActions)
        compose.setContent {
            val settings by repository.settings.collectAsState(initial = null)
            val favorites by repository.favorites.collectAsState(initial = emptyList())
            val hidden by repository.hiddenApps.collectAsState(initial = emptySet())
            val shown = remember(hidden, installed.value) { installed.value.map { it.copy(isHidden = it.key in hidden) } }
            EInkTheme {
                CompositionLocalProvider(LocalOptInServices provides services) {
                    LauncherNavHost(
                        navigator = navigator,
                        settings = settings,
                        apps = shown,
                        favorites = favorites,
                        repository = repository,
                        tasksRepository = tasksRepository,
                        onLaunch = {},
                        onRefreshEvent = {},
                    )
                }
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

    /** Waits until the screen shows [condition]. */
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

    /** Waits until the stored settings satisfy [condition]. */
    fun awaitStored(condition: (LauncherSettings) -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        while (!condition(stored()) && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertTrue("stored settings did not reach the expected condition within 5s", condition(stored()))
        settle()
        settle()
    }

    fun stored(): LauncherSettings = runBlocking { repository.settings.first() }

    fun storedAction(binding: ActionBinding) = stored().action(binding)

    fun performed(): List<GlobalAction> = systemActions.performed.toList()

    fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    fun tagExists(tag: String) = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    fun existsClickable(text: String) =
        compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    /** Pages to the node with exactly [text], then taps it. */
    fun click(text: String) {
        reveal(text)
        compose.onNode(hasText(text) and hasClickAction()).performClick()
        settle()
    }

    /** Back to the first page, then forward until a node with exactly [text] is on screen. */
    fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    /** System back through the activity's dispatcher. */
    fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    /** Swipes right to left across [tag], starting at [startFraction] of its width (1 = its right edge). */
    fun swipeLeftOn(tag: String, startFraction: Float = 1f) {
        compose.onNodeWithTag(tag).performTouchInput { swipeLeft(startX = right * startFraction, endX = left) }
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

    fun searchFocused() = compose.onAllNodes(hasTestTag(com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG))
        .fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.Focused) == true

    /**
     * Home, swipe to the list, the Settings row, the [section] row, then the named settings row.
     * [section] defaults to "Gestures", the only section whose row (Double tap) the callers open.
     */
    fun openSettingsRow(row: String, section: String = "Gestures") {
        openSettings()
        reveal(section)
        click(section)
        click(row)
    }

    /** Home, swipe to the list, then its launcher settings row. */
    fun openSettings() {
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeLeft() }
        settle()
        var guard = 0
        while (!existsClickable(LAUNCHER_SETTINGS_LABEL) && guard++ < 10) {
            compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeUp() }
            settle()
        }
        click(LAUNCHER_SETTINGS_LABEL)
    }
}
