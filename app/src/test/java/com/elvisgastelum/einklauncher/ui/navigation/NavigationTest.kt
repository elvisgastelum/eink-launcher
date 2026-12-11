package com.elvisgastelum.einklauncher.ui.navigation

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.eink.RefreshEvent
import com.elvisgastelum.einklauncher.ui.actions.ACTION_SHEET_TAG
import com.elvisgastelum.einklauncher.ui.firstrun.FIRST_RUN_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.clock.HOME_CLOCK_TIME_TAG
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.permissions.PERMISSION_EXPLANATION_TAG
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.ui.tasks.TASKS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.tasks.testTasksRepository
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository
    private lateinit var tasksRepository: TasksRepository

    private var swaps = 0
    private var flashes = 0
    private var currentSettings: LauncherSettings? by mutableStateOf(null)
    private val launched = mutableListOf<AppEntry>()
    private val events = mutableListOf<RefreshEvent>()
    private lateinit var navigator: LauncherNavigator

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        tasksRepository = testTasksRepository(job, tmp.root)
        navigator = LauncherNavigator(SavedStateHandle(), onScreenSwap = { swaps++ })
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)

    private fun app(name: String, hidden: Boolean = false) =
        AppEntry(key(name), label = "App $name", isSystemApp = false, isHidden = hidden)

    private fun show(
        settings: LauncherSettings? = LauncherSettings(firstRunDone = true),
        apps: List<AppEntry>? = listOf(app("a"), app("b"), app("c")),
        favorites: List<AppKey> = listOf(key("a"), key("b")),
        nav: LauncherNavigator = navigator,
    ) {
        currentSettings = settings
        compose.setContent {
            EInkTheme {
                LauncherNavHost(
                    navigator = nav,
                    settings = currentSettings,
                    apps = apps,
                    favorites = favorites,
                    repository = repository,
                    tasksRepository = tasksRepository,
                    onLaunch = { launched += it },
                    onRefreshEvent = { events += it },
                    onFlash = { flashes++ },
                )
            }
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    /** Opens the list from home with the default right-to-left binding. */
    private fun openListFromHome() = swipeLeftOn(HOME_SCREEN_TAG)

    private fun swipeLeftOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { swipeLeft() }
        settle()
    }

    private fun swipeRightOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { swipeRight() }
        settle()
    }

    private fun doubleTapOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { doubleClick(Offset(5f, centerY)) }
        settle()
    }

    private fun withBinding(binding: ActionBinding, action: LauncherAction) =
        LauncherSettings(
            firstRunDone = true,
            actionBindings = LauncherSettings().actionBindings + (binding to action),
        )

    private fun tagExists(tag: String) =
        compose.onAllNodesWithTagCount(tag) > 0

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTagCount(tag: String): Int =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size

    @Test
    fun homeShowsFavoritesInOrderCappedAtTwentyFour() {
        val names = ('a'..'y').map { it.toString() }
        val apps = names.map(::app)
        // Favorites in reverse catalog order to prove favorites order wins.
        show(apps = apps, favorites = names.reversed().map(::key))
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(APP_LIST_SCREEN_TAG))
        // Home is paged: swipe up page by page and collect every row shown.
        val shown = mutableListOf<String>()
        repeat(10) {
            val page = compose.onAllNodes(hasText("App ", substring = true))
                .fetchSemanticsNodes()
                .map { node -> node.config[SemanticsProperties.Text].joinToString("") }
            if (page.isNotEmpty() && page.last() == shown.lastOrNull()) return@repeat
            shown += page
            compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeUp() }
            settle()
        }
        assertEquals(names.reversed().take(24).map { "App $it" }, shown)
        assertFalse(tagText("App a"))
    }

    @Test
    fun screenSwapsAndBackNeverEmitRefreshEvents() {
        // Swaps go to onScreenSwap; PAGE_FLIP and CLOCK_MINUTE come only from the screens' own
        // callbacks. The clock reports CLOCK_MINUTE only when its displayed minute changes, which
        // never happens during this test, so the host must not emit anything by itself.
        show()
        openListFromHome()
        pressBack()
        assertEquals(2, swaps)
        assertTrue(events.isEmpty())
    }

    private fun tagText(text: String): Boolean =
        compose.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun hiddenFavoriteNeverAppearsOnHome() {
        show(apps = listOf(app("a"), app("b", hidden = true)), favorites = listOf(key("a"), key("b")))
        compose.onNodeWithText("App a").assertIsDisplayed()
        assertFalse(tagText("App b"))
    }

    @Test
    fun swipeUpOnHomeDoesNotOpenTheList() {
        show()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeUp() }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(APP_LIST_SCREEN_TAG))
        assertEquals(0, swaps)
    }

    @Test
    fun longPressOnHomeClockOpensSettings() {
        show()
        compose.onNodeWithTag(HOME_CLOCK_TIME_TAG).performTouchInput { longClick() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        settle()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(HOME_SCREEN_TAG))
    }

    @Test
    fun pageFlipOnHomeEmitsExactlyOnePageFlipEvent() {
        val names = ('a'..'x').map { it.toString() }
        show(apps = names.map(::app), favorites = names.map(::key))
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeUp() }
        settle()
        assertEquals(listOf(RefreshEvent.PAGE_FLIP), events)
        assertFalse(tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun defaultDoubleTapOnHomeFlashesOnce() {
        show()
        doubleTapOn(HOME_SCREEN_TAG)
        assertEquals(1, flashes)
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
    }

    private fun waitForTasksLoaded() {
        // The clock is manual, so poll by stepping frames until the stored tasks have loaded.
        var guard = 0
        while (!tagText("Completed · 0") && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertIsDisplayed()
    }

    private fun openTasksFromHome() {
        show()
        swipeRightOn(HOME_SCREEN_TAG)
        waitForTasksLoaded()
    }

    @Test
    fun defaultLeftToRightOnHomeOpensTasks() {
        show()
        swipeRightOn(HOME_SCREEN_TAG)
        waitForTasksLoaded()
        compose.onNodeWithText("Tasks").assertIsDisplayed()
        assertEquals(Destination.TASKS, navigator.destination.value)
        assertFalse(tagExists(HOME_SCREEN_TAG))
    }

    @Test
    fun systemBackOnTasksReturnsHome() {
        openTasksFromHome()
        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(TASKS_SCREEN_TAG))
    }

    @Test
    fun closeOnTasksReturnsHome() {
        openTasksFromHome()
        compose.onNodeWithText("Close").performClick()
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(TASKS_SCREEN_TAG))
    }

    @Test
    fun searchBindingLeftToRightOnHomeOpensListWithSearchFocused() {
        show()
        compose.runOnIdle { currentSettings = withBinding(ActionBinding.SWIPE_LEFT_TO_RIGHT, LauncherAction.Search) }
        settle()
        swipeRightOn(HOME_SCREEN_TAG)
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
        assertFalse(navigator.focusSearch.value)
    }

    @Test
    fun defaultRightToLeftOnHomeOpensListWithoutSearchFocus() {
        show()
        swipeLeftOn(HOME_SCREEN_TAG)
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertFalse(navigator.focusSearch.value)
    }

    @Test
    fun changedBindingAppliesWithoutRestart() {
        show()
        compose.runOnIdle { currentSettings = withBinding(ActionBinding.DOUBLE_TAP, LauncherAction.Settings) }
        settle()
        doubleTapOn(HOME_SCREEN_TAG)
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertEquals(0, flashes)
    }

    @Test
    fun settingsScreenRunsBindings() {
        show()
        navigator.openSettings()
        settle()
        doubleTapOn(SETTINGS_SCREEN_TAG)
        assertEquals(1, flashes)
        swipeLeftOn(SETTINGS_SCREEN_TAG)
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun settingsScreenLeftToRightOpensListWithSearch() {
        show()
        compose.runOnIdle { currentSettings = withBinding(ActionBinding.SWIPE_LEFT_TO_RIGHT, LauncherAction.Search) }
        navigator.openSettings()
        settle()
        swipeRightOn(SETTINGS_SCREEN_TAG)
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
    }

    private fun openPermissionPage() {
        show()
        compose.runOnIdle { currentSettings = withBinding(ActionBinding.DOUBLE_TAP, LauncherAction.LockScreen) }
        settle()
        doubleTapOn(HOME_SCREEN_TAG)
        compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()
    }

    @Test
    fun permissionPageLeftToRightRunsSearchBinding() {
        openPermissionPage()
        compose.runOnIdle {
            currentSettings = LauncherSettings(
                firstRunDone = true,
                actionBindings = LauncherSettings().actionBindings +
                    (ActionBinding.DOUBLE_TAP to LauncherAction.LockScreen) +
                    (ActionBinding.SWIPE_LEFT_TO_RIGHT to LauncherAction.Search),
            )
        }
        settle()
        swipeRightOn(PERMISSION_EXPLANATION_TAG)
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
    }

    @Test
    fun permissionPageRightToLeftRunsAppListBinding() {
        openPermissionPage()
        swipeLeftOn(PERMISSION_EXPLANATION_TAG)
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertFalse(navigator.focusSearch.value)
    }

    @Test
    fun systemActionWithServiceOffOpensPermissionPage() {
        show()
        compose.runOnIdle { currentSettings = withBinding(ActionBinding.DOUBLE_TAP, LauncherAction.LockScreen) }
        settle()
        doubleTapOn(HOME_SCREEN_TAG)
        compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()

        compose.runOnIdle { currentSettings = LauncherSettings(firstRunDone = true) }
        settle()
        doubleTapOn(PERMISSION_EXPLANATION_TAG)
        assertEquals(1, flashes)

        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(PERMISSION_EXPLANATION_TAG))
    }

    @Test
    fun firstRunDoubleTapFlashesAndSwipesDoNothing() {
        show(settings = LauncherSettings(firstRunDone = false, actionBindings = mapOf(ActionBinding.DOUBLE_TAP to LauncherAction.DoNothing)))
        doubleTapOn(FIRST_RUN_SCREEN_TAG)
        assertEquals(1, flashes)

        swipeRightOn(FIRST_RUN_SCREEN_TAG)
        swipeLeftOn(FIRST_RUN_SCREEN_TAG)
        compose.onNodeWithTag(FIRST_RUN_SCREEN_TAG).assertIsDisplayed()
        assertEquals(Destination.HOME, navigator.destination.value)
        assertEquals(1, flashes)
    }

    @Test
    fun backFromSettingsReturnsToTheOpener() {
        show()
        compose.runOnIdle { currentSettings = withBinding(ActionBinding.DOUBLE_TAP, LauncherAction.Settings) }
        settle()
        doubleTapOn(HOME_SCREEN_TAG)
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        swipeLeftOn(HOME_SCREEN_TAG)
        compose.runOnIdle { navigator.openSettings() }
        settle()
        pressBack()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun backFromListReturnsHomeAndBackAtHomeStays() {
        show()
        openListFromHome()
        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(APP_LIST_SCREEN_TAG))
        assertEquals(2, swaps)

        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        var finishing = true
        compose.activityRule.scenario.onActivity { finishing = it.isFinishing }
        assertFalse(finishing)
        assertEquals(2, swaps)
    }

    @Test
    fun goHomeReturnsFromListAndFromSettings() {
        show()
        openListFromHome()
        compose.runOnIdle { navigator.goHome() }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        openListFromHome()
        compose.onNodeWithText("Settings").performClick()
        settle()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        compose.runOnIdle { navigator.goHome() }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(SETTINGS_SCREEN_TAG))
    }

    @Test
    fun homeIntentDetection() {
        assertTrue(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).isHomeIntent())
        assertFalse(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).isHomeIntent())
        assertFalse(Intent(Intent.ACTION_VIEW).addCategory(Intent.CATEGORY_HOME).isHomeIntent())
    }

    @Test
    fun settingsRowOpensSettingsAndBackReturnsToList() {
        show()
        openListFromHome()
        compose.onNodeWithText("Settings").performClick()
        settle()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(SETTINGS_SCREEN_TAG))
    }

    @Test
    fun tappingFavoriteLaunchesIt() {
        show()
        compose.onNodeWithText("App b").performClick()
        settle()
        assertEquals(listOf(app("b")), launched)
    }

    @Test
    fun longPressFavoriteOpensActionSheetAndBackClosesIt() {
        show()
        assertFalse(tagExists(ACTION_SHEET_TAG))
        compose.onNodeWithText("App a").performTouchInput { longClick() }
        settle()
        compose.onNodeWithTag(ACTION_SHEET_TAG).assertIsDisplayed()
        assertEquals(key("a"), navigator.actionTarget.value)

        pressBack()
        assertFalse(tagExists(ACTION_SHEET_TAG))
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun stateLivesInSavedStateHandle() {
        val handle = SavedStateHandle()
        val first = LauncherNavigator(handle)
        first.openList()
        first.openActions(key("a"))

        val second = LauncherNavigator(handle)
        assertEquals(Destination.LIST, second.destination.value)
        assertEquals(key("a"), second.actionTarget.value)

        val bogus = LauncherNavigator(SavedStateHandle(mapOf("destination" to "BOGUS")))
        assertEquals(Destination.HOME, bogus.destination.value)
        assertNull(bogus.actionTarget.value)
    }

    @Test
    fun firstRunCoversHome() {
        show(settings = LauncherSettings(firstRunDone = false))
        compose.onNodeWithTag(FIRST_RUN_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(HOME_SCREEN_TAG))
    }

    @Test
    fun unknownSettingsDrawNothing() {
        show(settings = null)
        assertFalse(tagExists(HOME_SCREEN_TAG))
        assertFalse(tagExists(FIRST_RUN_SCREEN_TAG))
        assertFalse(tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun onlyHomeListSwapsCountAsScreenSwaps() {
        navigator.openList()
        assertEquals(1, swaps)
        navigator.openSettings()
        assertEquals(1, swaps)
        assertTrue(navigator.back())
        assertEquals(Destination.LIST, navigator.destination.value)
        assertEquals(1, swaps)
        navigator.back()
        assertEquals(2, swaps)
        assertFalse(navigator.back())
        assertEquals(2, swaps)
    }

    @Test
    fun searchQueryClearsAfterHome() {
        show()
        openListFromHome()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("abc")
        settle()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(hasText("abc"))

        compose.runOnIdle { navigator.goHome() }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        openListFromHome()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(hasText("abc").not())
    }

    @Test
    fun searchQueryClearsAfterBack() {
        show()
        openListFromHome()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("abc")
        settle()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(hasText("abc"))

        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        openListFromHome()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(hasText("abc").not())
    }
}
