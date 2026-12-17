package com.elvisgastelum.einklauncher.ui.navigation

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TasksOnHome
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.ui.tasks.TASK_ROW_TAG
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.ui.home.HOME_TIMER_LINE_TAG
import com.elvisgastelum.einklauncher.ui.tasks.development.TASK_PAGE_TAG
import kotlinx.coroutines.flow.first
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.eink.RefreshEvent
import com.elvisgastelum.einklauncher.ui.actions.ACTION_SHEET_TAG
import com.elvisgastelum.einklauncher.ui.firstrun.FIRST_RUN_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.clock.HOME_CLOCK_TIME_TAG
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.home.HOME_SHARING_SIGN_TAG
import com.elvisgastelum.einklauncher.ui.lan.FakeLanSharing
import com.elvisgastelum.einklauncher.ui.lan.LAN_SHARING_TAG
import com.elvisgastelum.einklauncher.ui.lan.LocalLanSharing
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.search.LAUNCHER_SETTINGS_LABEL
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
        lifecycleOwner: LifecycleOwner? = null,
        lan: FakeLanSharing? = null,
    ) {
        currentSettings = settings
        compose.setContent {
            val host = @androidx.compose.runtime.Composable {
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
            val withLan = @androidx.compose.runtime.Composable {
                if (lan == null) host() else CompositionLocalProvider(LocalLanSharing provides lan.deps) { host() }
            }
            if (lifecycleOwner == null) withLan() else CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) { withLan() }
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
        // In the middle of the screen, clear of the favorites: with home's 56 dp rows at text size M, the second
        // favorite reaches mid-height, and its touch target, widened to 48 dp, covers the left edge there.
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { doubleClick(center) }
        settle()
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
        compose.onNodeWithText("Inbox ▾").assertIsDisplayed()
        assertEquals(Destination.TASKS, navigator.destination.value)
        assertFalse(tagExists(HOME_SCREEN_TAG))
    }

    private fun tab(label: String) =
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun waitForText(text: String) {
        var guard = 0
        while (!tagText(text) && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
        assertTrue("missing: $text", tagText(text))
    }

    private fun waitForLastTab(expected: TaskFilter) {
        var guard = 0
        while (runBlocking { tasksRepository.lastTab.first() } != expected && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
        assertEquals(expected, runBlocking { tasksRepository.lastTab.first() })
    }

    @Test
    fun tappingTheHomeCountOpensTasksOnTheTodayTab() {
        runBlocking {
            repository.setFirstRunDone(true)
            repository.setTasksOnHome(TasksOnHome.TODAY)
            tasksRepository.add("Water plants", tasksRepository.calendar().today)
            tasksRepository.add("Someday")
        }
        show(settings = null)
        currentSettings = runBlocking { repository.settings.first() }
        settle()
        waitForText("1 today")
        compose.onNodeWithText("1 today").performClick()
        waitForTasksLoaded()
        tab("Today").assertIsSelected()
        assertTrue(tagText("Water plants"))
        assertFalse(tagText("Someday"))
        assertEquals(1, compose.onAllNodesWithTag(TASK_ROW_TAG).fetchSemanticsNodes().size)
        assertEquals(Destination.TASKS, navigator.destination.value)
        waitForLastTab(TaskFilter.TODAY)
    }

    @Test
    fun tappingASprintCountOpensTasksOnTheAllTab() {
        runBlocking {
            repository.setFirstRunDone(true)
            repository.setTasksOnHome(TasksOnHome.THIS_SPRINT)
            tasksRepository.setLastTab(TaskFilter.TODAY)
            tasksRepository.add("Water plants", tasksRepository.calendar().today)
            tasksRepository.add("Someday")
        }
        show(settings = null)
        currentSettings = runBlocking { repository.settings.first() }
        settle()
        waitForText("1 this sprint")
        compose.onNodeWithText("1 this sprint").performClick()
        waitForTasksLoaded()
        tab("All").assertIsSelected()
        assertTrue(tagText("Someday"))
        waitForLastTab(TaskFilter.ALL)
    }

    /** Steps one frame at a time until [fresh] shows, failing if [stale] shows on any frame before or with it. */
    private fun assertNeverShowsUntil(stale: String, fresh: String) {
        var guard = 0
        while (!tagText(fresh) && guard++ < 250) {
            assertFalse("showed the stale count $stale", tagText(stale))
            Thread.sleep(20)
            compose.mainClock.advanceTimeByFrame()
        }
        assertFalse("showed the stale count $stale", tagText(stale))
        assertTrue("missing: $fresh", tagText(fresh))
    }

    /** Lets background store reads land, without waiting for anything on screen. */
    private fun letStoresCatchUp() = repeat(15) {
        Thread.sleep(20)
        settle()
    }

    @Test
    fun aTaskFinishedInTasksShowsInTheHomeCountFromTheFirstFrameBack() {
        val today = tasksRepository.calendar().today
        val watering = runBlocking {
            tasksRepository.add("Feed cat", today)
            tasksRepository.add("Water plants", today)!!
        }
        show(settings = LauncherSettings(firstRunDone = true, tasksOnHome = TasksOnHome.TODAY))
        waitForText("2 today")
        compose.onNodeWithText("2 today").performClick()
        waitForTasksLoaded()
        runBlocking { tasksRepository.setDone(watering, true) }
        waitForText("Completed · 1")
        letStoresCatchUp()

        compose.runOnUiThread { navigator.back() }

        assertNeverShowsUntil(stale = "2 today", fresh = "1 today")
    }

    @Test
    fun turningTheCountOffAndOnAgainNeverShowsTheOldCount() {
        val today = tasksRepository.calendar().today
        runBlocking { tasksRepository.add("Water plants", today) }
        val thisWeek = LauncherSettings(firstRunDone = true, tasksOnHome = TasksOnHome.THIS_WEEK)
        show(settings = thisWeek)
        waitForText("1 this week")
        currentSettings = thisWeek.copy(tasksOnHome = TasksOnHome.OFF)
        settle()
        assertFalse(tagText("1 this week"))
        runBlocking { tasksRepository.add("Feed cat", today) }
        letStoresCatchUp()

        currentSettings = thisWeek

        assertNeverShowsUntil(stale = "1 this week", fresh = "2 this week")
    }

    @Test
    fun theHomeCountWaitsWhileTheLauncherIsStoppedAndCatchesUpWhenItStarts() {
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this)
            override val lifecycle: Lifecycle get() = registry
        }
        owner.registry.currentState = Lifecycle.State.RESUMED
        val today = tasksRepository.calendar().today
        runBlocking { tasksRepository.add("Water plants", today) }
        show(settings = LauncherSettings(firstRunDone = true, tasksOnHome = TasksOnHome.TODAY), lifecycleOwner = owner)
        waitForText("1 today")

        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
        settle()
        runBlocking { tasksRepository.add("Feed cat", today) }
        letStoresCatchUp()
        assertTrue("a stopped launcher keeps the last count", tagText("1 today"))
        assertFalse(tagText("2 today"))

        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
        waitForText("2 today")
    }

    @Test
    fun systemBackOnTasksReturnsHome() {
        openTasksFromHome()
        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(TASKS_SCREEN_TAG))
    }

    @Test
    fun reopeningTasksShowsTheFirstToDoProjectAgainNotTheLastOneOpen() {
        runBlocking { tasksRepository.createProject("Ideas", ProjectType.SIMPLE_LIST) }
        openTasksFromHome()
        compose.onNodeWithText("Inbox ▾").performClick()
        settle()
        compose.onNodeWithText("Ideas").performClick()
        settle()
        waitForText("Ideas ▾")
        compose.onNodeWithText("Close").performClick()
        settle()
        // Tasks is really gone (its saved state with it) before it opens again.
        assertEquals(Destination.HOME, navigator.destination.value)
        assertFalse(tagExists(TASKS_SCREEN_TAG))
        swipeRightOn(HOME_SCREEN_TAG)
        waitForTasksLoaded()
        waitForText("Inbox ▾")
        assertFalse(tagText("Ideas ▾"))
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
    fun defaultRightToLeftOnHomeOpensListWithoutSearchFocus() {
        show()
        swipeLeftOn(HOME_SCREEN_TAG)
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsNotFocused()
    }

    @Test
    fun rightToLeftOnTasksOpenedFromSettingsGoesHome() {
        show()
        navigator.openSettings()
        settle()
        compose.runOnIdle { navigator.openTasks() }
        waitForTasksLoaded()
        assertEquals(Destination.TASKS, navigator.destination.value)

        swipeLeftOn("pagedScreen")
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertEquals(Destination.HOME, navigator.destination.value)
        // Home is the only screen left: Back has nothing to return to.
        assertFalse(compose.runOnIdle { navigator.back() })
    }

    @Test
    fun leftToRightOnTheListOpenedFromSettingsGoesHome() {
        show()
        navigator.openSettings()
        settle()
        compose.runOnIdle { navigator.openList() }
        settle()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()

        swipeRightOn(APP_LIST_PAGE_TAG)
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertEquals(Destination.HOME, navigator.destination.value)
        assertFalse(compose.runOnIdle { navigator.back() })
    }

    @Test
    fun closeOnTasksOpenedFromSettingsReturnsToSettings() {
        show()
        navigator.openSettings()
        settle()
        compose.runOnIdle { navigator.openTasks() }
        waitForTasksLoaded()

        compose.onNodeWithText("Close").performClick()
        settle()
        assertEquals(Destination.SETTINGS, navigator.destination.value)
    }

    @Test
    fun firstRunDoubleTapFlashesAndSwipesDoNothing() {
        show(settings = LauncherSettings(firstRunDone = false))
        doubleTapOn(FIRST_RUN_SCREEN_TAG)
        assertEquals(1, flashes)

        compose.onNodeWithTag(FIRST_RUN_SCREEN_TAG).performTouchInput { longClick(Offset(5f, centerY)) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        settle()
        compose.onNodeWithTag(FIRST_RUN_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(SETTINGS_SCREEN_TAG))

        swipeRightOn(FIRST_RUN_SCREEN_TAG)
        swipeLeftOn(FIRST_RUN_SCREEN_TAG)
        compose.onNodeWithTag(FIRST_RUN_SCREEN_TAG).assertIsDisplayed()
        assertEquals(Destination.HOME, navigator.destination.value)
        assertEquals(1, flashes)
    }

    @Test
    fun backFromSettingsReturnsToTheOpener() {
        show()
        navigator.openSettings()
        settle()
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
        compose.onNodeWithText(LAUNCHER_SETTINGS_LABEL).performClick()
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
        compose.onNodeWithText(LAUNCHER_SETTINGS_LABEL).performClick()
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

    private fun withLanSharing(block: (FakeLanSharing) -> Unit) {
        val lan = FakeLanSharing()
        try {
            block(lan)
        } finally {
            lan.close()
        }
    }

    private fun openLanSharingFromHome(lan: FakeLanSharing) {
        show(lan = lan)
        compose.onNodeWithContentDescription("LAN sharing").performClick()
        settle()
        compose.onNodeWithTag(LAN_SHARING_TAG).assertIsDisplayed()
    }

    @Test
    fun tappingTheHomeLanSharingIconOpensTheLanScreen() = withLanSharing { lan ->
        openLanSharingFromHome(lan)
        assertFalse(tagExists(HOME_SCREEN_TAG))
        assertFalse("nothing listens until Start sharing", lan.server.isRunning)
    }

    @Test
    fun homePressWhileSharingLeavesTheLanScreenAndKeepsSharing() = withLanSharing { lan ->
        openLanSharingFromHome(lan)
        compose.onNodeWithText("Start sharing").performClick()
        settle()
        assertTrue(lan.server.isRunning)

        compose.runOnIdle { navigator.goHome() }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(LAN_SHARING_TAG))
        assertTrue(lan.server.isRunning)
        assertEquals(0, lan.server.stops)
    }

    @Test
    fun backWhileSharingLeavesTheLanScreenAndKeepsSharing() = withLanSharing { lan ->
        openLanSharingFromHome(lan)
        compose.onNodeWithText("Start sharing").performClick()
        settle()
        assertTrue(lan.server.isRunning)

        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(LAN_SHARING_TAG))
        assertTrue(lan.server.isRunning)
        assertEquals(0, lan.server.stops)
    }

    @Test
    fun homeShowsTheSharingSignWhileSharingAndItsTapOpensTheLanScreen() = withLanSharing { lan ->
        openLanSharingFromHome(lan)
        compose.onNodeWithText("Start sharing").performClick()
        settle()
        assertTrue(lan.server.isRunning)

        compose.runOnIdle { navigator.goHome() }
        settle()
        compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).assertIsDisplayed()
        compose.onNodeWithText("http://192.168.1.5:8080", useUnmergedTree = true).assertIsDisplayed()

        compose.onNodeWithText("LAN sharing is on").performClick()
        settle()
        compose.onNodeWithTag(LAN_SHARING_TAG).assertIsDisplayed()
        assertTrue(lan.server.isRunning)
        assertEquals(0, lan.server.stops)
    }

    @Test
    fun stopOnHomeStopsSharingAndTheSignGoes() = withLanSharing { lan ->
        openLanSharingFromHome(lan)
        compose.onNodeWithText("Start sharing").performClick()
        settle()
        assertTrue(lan.server.isRunning)

        compose.runOnIdle { navigator.goHome() }
        settle()
        compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).assertIsDisplayed()

        compose.onNode(hasText("Stop") and hasClickAction()).performClick()
        settle()
        assertFalse(lan.server.isRunning)
        assertEquals(1, lan.server.stops)
        assertFalse(tagExists(HOME_SHARING_SIGN_TAG))
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
    }

    private fun waitForTag(tag: String) {
        var guard = 0
        while (!tagExists(tag) && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
        assertTrue("missing: $tag", tagExists(tag))
    }

    @Test
    fun theHomeTimerLineOpensTheTaskPageAndBackReturnsThroughTheListToHome() {
        startATask()
        show()
        waitForTag(HOME_TIMER_LINE_TAG)
        compose.onNodeWithTag(HOME_TIMER_LINE_TAG).performClick()
        settle()
        waitForTag(TASK_PAGE_TAG)
        waitForText("Write the hub copy")
        assertEquals(Destination.TASKS, navigator.destination.value)

        pressBack()
        waitForNoTag(TASK_PAGE_TAG)
        waitForText("Write the hub copy")
        assertEquals(Destination.TASKS, navigator.destination.value)

        pressBack()
        waitForTag(HOME_TIMER_LINE_TAG)
        assertEquals(Destination.HOME, navigator.destination.value)
    }

    /** A Development task whose minutes count. */
    private fun startATask() = runBlocking {
        val project = tasksRepository.createProject("Launcher", ProjectType.DEVELOPMENT)!!
        val id = tasksRepository.add(text = "Write the hub copy", projectId = project, state = DevelopmentState.TO_DO)
        tasksRepository.startTimer(id!!)
    }

    private fun waitForNoTag(tag: String) {
        var guard = 0
        while (tagExists(tag) && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
        assertFalse("still shown: $tag", tagExists(tag))
    }

    @Test
    fun theHomeTimerLineHidesWhileTasksOnHomeIsOff() {
        startATask()
        show()
        waitForTag(HOME_TIMER_LINE_TAG)

        currentSettings = LauncherSettings(firstRunDone = true, tasksOnHome = TasksOnHome.OFF)
        waitForNoTag(HOME_TIMER_LINE_TAG)
        letStoresCatchUp()
        assertFalse(tagExists(HOME_TIMER_LINE_TAG))

        currentSettings = LauncherSettings(firstRunDone = true)
        waitForTag(HOME_TIMER_LINE_TAG)
    }

    @Test
    fun theHomeTimerLineHidesDuringAFavoriteMove() {
        startATask()
        show()
        waitForTag(HOME_TIMER_LINE_TAG)

        compose.onNode(hasText("App b") and hasClickAction()).performTouchInput { longClick() }
        settle()
        compose.onNode(hasText("Move") and hasClickAction()).performClick()
        settle()
        compose.onNode(hasText("Moving App b", substring = true)).assertExists()
        assertFalse(tagExists(HOME_TIMER_LINE_TAG))

        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        settle()
        waitForTag(HOME_TIMER_LINE_TAG)
    }

    @Test
    fun homeHasNoTimerLineWhenNoTaskRuns() {
        show()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        letStoresCatchUp()
        assertFalse(tagExists(HOME_TIMER_LINE_TAG))
    }
}
