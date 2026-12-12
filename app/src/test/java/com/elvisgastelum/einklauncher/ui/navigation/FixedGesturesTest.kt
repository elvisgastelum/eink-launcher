package com.elvisgastelum.einklauncher.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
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
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.actions.ACTION_SHEET_TAG
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.home.HOME_ACTION_BUTTON_TAG
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.lan.FakeLanSharing
import com.elvisgastelum.einklauncher.ui.lan.LAN_SHARING_TAG
import com.elvisgastelum.einklauncher.ui.lan.LocalLanSharing
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.permissions.PERMISSION_EXPLANATION_TAG
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SECTION_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.about.ABOUT_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.tasks.COMPLETED_BAR_TAG
import com.elvisgastelum.einklauncher.ui.tasks.COMPLETED_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASKS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.tasks.TASK_ROW_TAG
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

/**
 * The owner's fixed gesture map, pinned through the whole app: what a swipe, a double tap and a
 * long-press do on home, the app list, Tasks, Completed and every Settings page. Saved gesture
 * bindings are ignored: they stay in storage and have no effect.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FixedGesturesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var store: DataStore<Preferences>
    private lateinit var repository: SettingsRepository
    private lateinit var tasksRepository: TasksRepository

    private var flashes = 0
    private var keyboardShows = 0
    private val launched = mutableListOf<AppEntry>()
    private lateinit var navigator: LauncherNavigator

    private val keyboard = object : SoftwareKeyboardController {
        override fun show() {
            keyboardShows++
        }

        override fun hide() {}
    }

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        store = SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb"))
        repository = SettingsRepository(store)
        tasksRepository = testTasksRepository(job, tmp.root)
        navigator = LauncherNavigator(SavedStateHandle(), onScreenSwap = {})
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)

    private fun app(name: String) = AppEntry(key(name), label = "App $name", isSystemApp = false, isHidden = false)

    private fun numbered(count: Int) = List(count) { "%02d".format(it) }

    private fun show(
        settings: LauncherSettings? = LauncherSettings(firstRunDone = true),
        apps: List<AppEntry> = listOf(app("a"), app("b"), app("c")),
        favorites: List<AppKey> = listOf(key("a"), key("b")),
        lan: FakeLanSharing? = null,
    ) {
        compose.setContent {
            val host = @androidx.compose.runtime.Composable {
                EInkTheme {
                    LauncherNavHost(
                        navigator = navigator,
                        settings = settings,
                        apps = apps,
                        favorites = favorites,
                        repository = repository,
                        tasksRepository = tasksRepository,
                        onLaunch = { launched += it },
                        onRefreshEvent = {},
                        onFlash = { flashes++ },
                    )
                }
            }
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                if (lan == null) host() else CompositionLocalProvider(LocalLanSharing provides lan.deps) { host() }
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

    private fun swipeLeftOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { swipeLeft() }
        settle()
    }

    private fun swipeRightOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { swipeRight() }
        settle()
    }

    private fun swipeUpOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { swipeUp() }
        settle()
    }

    private fun swipeDownOn(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { swipeDown() }
        settle()
    }

    /**
     * The spot used for double taps and long-presses on [tag]: the middle of the screen's width (or its left edge when [edge]),
     * [heightFraction] of the way down. Fails when anything clickable or long-clickable covers it, so the gesture lands on empty space.
     */
    private fun emptySpot(tag: String, heightFraction: Float, edge: Boolean): Offset {
        val bounds = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val spot = Offset(if (edge) 5f else bounds.width / 2, bounds.height * heightFraction)
        val inRoot = Offset(bounds.left + spot.x, bounds.top + spot.y)
        val covering = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick) or
                SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick),
        ).fetchSemanticsNodes().filter { it.boundsInRoot.contains(inRoot) }
        assertTrue("spot $spot on $tag is covered by $covering", covering.isEmpty())
        return spot
    }

    private fun doubleTapOn(tag: String, heightFraction: Float = 0.5f, edge: Boolean = false) {
        val spot = emptySpot(tag, heightFraction, edge)
        compose.onNodeWithTag(tag).performTouchInput { doubleClick(spot) }
        settle()
    }

    private fun longPressOn(tag: String, heightFraction: Float = 0.5f, edge: Boolean = false) {
        val spot = emptySpot(tag, heightFraction, edge)
        compose.onNodeWithTag(tag).performTouchInput { longClick(spot) }
        afterLongPress()
    }

    private fun afterLongPress() {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        settle()
    }

    private fun tagExists(tag: String) =
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun tagText(text: String): Boolean =
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** Everything shown on screen (paged screens keep off-page rows composed) that reads "[prefix] NN", in display order, without repeats. */
    private fun shownLabels(prefix: String): List<String> {
        val pattern = Regex("$prefix \\d\\d")
        return compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes()
            .flatMap { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().flatMap { pattern.findAll(it.text).map { m -> m.value } }
            }
            .distinct()
            .filter { isDisplayed(hasText(it, substring = true)) }
    }

    /** Whether the first node matching [matcher] is composed and on screen. */
    private fun isDisplayed(matcher: SemanticsMatcher): Boolean {
        if (compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) return false
        return try {
            compose.onAllNodes(matcher).onFirst().assertIsDisplayed()
            true
        } catch (_: AssertionError) {
            false
        }
    }

    private fun assertOnHome() {
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
    }

    private fun assertOnSettings() {
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(SETTINGS_SECTION_SCREEN_TAG))
    }

    private fun assertOnAppList() {
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
    }

    private fun assertSearchNotFocused() {
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsNotFocused()
    }

    private fun waitForTasksLoaded() {
        var guard = 0
        while (!tagText("Completed · 0") && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertIsDisplayed()
    }

    private fun seedTasks(count: Int) {
        repeat(count) { runBlocking { tasksRepository.add("Task %02d".format(it), null) } }
    }

    private fun openListFromHome() {
        swipeLeftOn(HOME_SCREEN_TAG)
        assertOnAppList()
    }

    /** Opens Tasks from home with left-to-right. */
    private fun openTasksFromHome(tasks: Int = 1, apps: List<AppEntry> = listOf(app("a"), app("b"), app("c"))) {
        seedTasks(tasks)
        show(apps = apps)
        swipeRightOn(HOME_SCREEN_TAG)
        waitForTasksLoaded()
    }

    private fun openCompleted() {
        compose.onNodeWithTag(COMPLETED_BAR_TAG).performClick()
        settle()
        compose.onNodeWithTag(COMPLETED_SCREEN_TAG).assertIsDisplayed()
    }

    private fun popUpOpen() = tagExists(POP_UP_TAG)

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { isDisplayed(hasText(text)) }

    private fun openSection(section: String) {
        assertOnSettings()
        reveal(section)
        compose.onNode(hasText(section) and hasClickAction()).performClick()
        // A section lays its rows out one frame after it opens.
        settle()
        settle()
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
    }

    private fun withLanSharing(block: (FakeLanSharing) -> Unit) {
        val lan = FakeLanSharing()
        try {
            block(lan)
        } finally {
            lan.close()
        }
    }

    // ---------------------------------------------------------------- HOME

    @Test
    fun homeSwipeUpThenDownTurnsFavoritesPagesForwardAndBack() {
        val names = numbered(24)
        show(apps = names.map(::app), favorites = names.map(::key))
        val first = shownLabels("App")
        assertTrue(first.isNotEmpty() && first.size < 24)
        swipeUpOn(HOME_SCREEN_TAG)
        val second = shownLabels("App")
        assertTrue("page 2 shows other favorites", second.isNotEmpty() && second.none { it in first })
        swipeDownOn(HOME_SCREEN_TAG)
        assertEquals(first, shownLabels("App"))
        assertOnHome()
    }

    @Test
    fun homeRightToLeftOpensTheAppListWithSearchNotFocused() {
        show()
        swipeLeftOn(HOME_SCREEN_TAG)
        assertOnAppList()
        assertSearchNotFocused()
    }

    @Test
    fun homeLeftToRightOpensTasks() {
        show()
        swipeRightOn(HOME_SCREEN_TAG)
        waitForTasksLoaded()
        assertFalse(tagExists(HOME_SCREEN_TAG))
    }

    @Test
    fun homeDoubleTapOnEmptySpaceFlashesOnceAndStaysHome() {
        show()
        doubleTapOn(HOME_SCREEN_TAG)
        assertEquals(1, flashes)
        assertOnHome()
    }

    @Test
    fun homeLongPressOnEmptySpaceOpensSettings() {
        show()
        longPressOn(HOME_SCREEN_TAG)
        assertOnSettings()
        assertFalse(tagExists(HOME_SCREEN_TAG))
        assertTrue(launched.isEmpty())
    }

    @Test
    fun homeLongPressOnAFavoriteOpensItsActionSheetNotSettings() {
        show()
        compose.onNode(hasText("App a")).performTouchInput { longClick() }
        afterLongPress()
        compose.onNodeWithTag(ACTION_SHEET_TAG).assertIsDisplayed()
        assertFalse(tagExists(SETTINGS_SCREEN_TAG))
    }

    @Test
    fun homeBottomRightButtonOpensTheAppListWithSearchNotFocused() {
        show()
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).performClick()
        settle()
        assertOnAppList()
        assertSearchNotFocused()
    }

    // ---------------------------------------------------------------- APP LIST

    @Test
    fun appListSwipeUpThenDownTurnsPages() {
        val names = numbered(40)
        show(apps = names.map(::app), favorites = listOf(key("00")))
        openListFromHome()
        val first = shownLabels("App")
        assertTrue(first.isNotEmpty())
        swipeUpOn(APP_LIST_PAGE_TAG)
        val second = shownLabels("App")
        assertTrue("page 2 shows other apps", second.isNotEmpty() && second.none { it in first })
        swipeDownOn(APP_LIST_PAGE_TAG)
        assertEquals(first, shownLabels("App"))
        assertOnAppList()
    }

    @Test
    fun appListSwipeDownOnPageOneFocusesSearchAndAsksForTheKeyboard() {
        show()
        openListFromHome()
        assertEquals(0, keyboardShows)
        swipeDownOn(APP_LIST_PAGE_TAG)
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
        assertTrue("keyboard shows: $keyboardShows", keyboardShows >= 1)
    }

    @Test
    fun appListLeftToRightGoesHome() {
        show()
        openListFromHome()
        swipeRightOn(APP_LIST_SCREEN_TAG)
        assertOnHome()
        assertFalse(tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun appListRightToLeftDoesNothing() {
        show()
        openListFromHome()
        swipeLeftOn(APP_LIST_SCREEN_TAG)
        assertOnAppList()
        assertSearchNotFocused()
    }

    @Test
    fun appListDoubleTapOnEmptySpaceFlashesOnce() {
        show()
        openListFromHome()
        doubleTapOn(APP_LIST_SCREEN_TAG, heightFraction = 0.8f)
        assertEquals(1, flashes)
        assertOnAppList()
        assertTrue(launched.isEmpty())
    }

    @Test
    fun appListLongPressOnEmptySpaceOpensSettings() {
        show()
        openListFromHome()
        longPressOn(APP_LIST_SCREEN_TAG, heightFraction = 0.8f)
        assertOnSettings()
        assertTrue(launched.isEmpty())
        assertFalse(tagExists(ACTION_SHEET_TAG))
    }

    @Test
    fun appListLongPressOnAnAppRowOpensTheActionSheetNotSettings() {
        show()
        openListFromHome()
        compose.onNode(hasText("App c")).performTouchInput { longClick() }
        afterLongPress()
        compose.onNodeWithTag(ACTION_SHEET_TAG).assertIsDisplayed()
        assertFalse(tagExists(SETTINGS_SCREEN_TAG))
    }

    // ---------------------------------------------------------------- TASKS

    @Test
    fun tasksSwipeUpThenDownTurnsPages() {
        openTasksFromHome(tasks = 30)
        val first = shownLabels("Task")
        assertTrue(first.isNotEmpty())
        swipeUpOn("pagedScreen")
        val second = shownLabels("Task")
        // A row cut by the page edge can show on both pages, so compare the pages' first and last rows.
        assertTrue("page 2 starts past page 1's first task: $first / $second", second.isNotEmpty() && first.first() !in second)
        swipeDownOn("pagedScreen")
        val back = shownLabels("Task")
        assertEquals(first.first(), back.first())
        assertFalse(second.last() in back)
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun tasksSwipeDownOnPageOneFocusesTheAddFieldAndAsksForTheKeyboard() {
        openTasksFromHome()
        assertEquals(0, keyboardShows)
        swipeDownOn("pagedScreen")
        compose.onNodeWithTag(TASK_FIELD_TAG).assertIsFocused()
        assertTrue("keyboard shows: $keyboardShows", keyboardShows >= 1)
    }

    @Test
    fun tasksRightToLeftGoesHome() {
        openTasksFromHome()
        swipeLeftOn(TASKS_SCREEN_TAG)
        assertOnHome()
        assertFalse(tagExists(TASKS_SCREEN_TAG))
    }

    @Test
    fun tasksLeftToRightIsBack() {
        show()
        navigator.openSettings()
        settle()
        navigator.openTasks()
        settle()
        waitForTasksLoaded()
        swipeRightOn(TASKS_SCREEN_TAG)
        assertOnSettings()
        assertFalse(tagExists(HOME_SCREEN_TAG))
    }

    @Test
    fun tasksDoubleTapOnEmptySpaceFlashesOnce() {
        openTasksFromHome()
        doubleTapOn(TASKS_SCREEN_TAG, heightFraction = 0.6f)
        assertEquals(1, flashes)
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun tasksLongPressOnEmptySpaceOpensSettings() {
        openTasksFromHome()
        longPressOn(TASKS_SCREEN_TAG, heightFraction = 0.6f)
        assertOnSettings()
        assertFalse(popUpOpen())
    }

    @Test
    fun tasksLongPressOnATaskRowOpensTheTaskMenuNotSettings() {
        openTasksFromHome()
        compose.onNode(hasTestTag(TASK_ROW_TAG) and hasText("Task 00")).performTouchInput { longClick() }
        afterLongPress()
        assertTrue(popUpOpen())
        compose.onNode(inPopUp("Edit")).assertIsDisplayed()
        compose.onNode(inPopUp("Delete")).assertIsDisplayed()
        assertFalse(tagExists(SETTINGS_SCREEN_TAG))
    }

    // ---------------------------------------------------------------- COMPLETED

    @Test
    fun completedSwipeDownOnPageOneDoesNotFocusTheAddFieldOrAskForTheKeyboard() {
        openTasksFromHome()
        openCompleted()
        swipeDownOn("pagedScreen")
        compose.onNodeWithTag(COMPLETED_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(TASK_FIELD_TAG))
        assertEquals(0, keyboardShows)
    }

    @Test
    fun completedLeftToRightReturnsToTheTasksList() {
        openTasksFromHome()
        openCompleted()
        swipeRightOn(COMPLETED_SCREEN_TAG)
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(COMPLETED_SCREEN_TAG))
    }

    @Test
    fun completedRightToLeftGoesHome() {
        openTasksFromHome()
        openCompleted()
        swipeLeftOn(COMPLETED_SCREEN_TAG)
        assertOnHome()
    }

    @Test
    fun completedDoubleTapOnEmptySpaceFlashesOnce() {
        openTasksFromHome()
        openCompleted()
        doubleTapOn(COMPLETED_SCREEN_TAG, heightFraction = 0.6f)
        assertEquals(1, flashes)
        compose.onNodeWithTag(COMPLETED_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun completedLongPressOnEmptySpaceOpensSettings() {
        openTasksFromHome()
        openCompleted()
        longPressOn(COMPLETED_SCREEN_TAG, heightFraction = 0.6f)
        assertOnSettings()
    }

    // ---------------------------------------------------------------- SETTINGS, LAN, ABOUT, PERMISSION

    @Test
    fun settingsListLeftToRightGoesBackHome() {
        show()
        navigator.openSettings()
        settle()
        assertOnSettings()
        swipeRightOn(SETTINGS_SCREEN_TAG)
        assertOnHome()
        assertFalse(tagExists(SETTINGS_SCREEN_TAG))
    }

    @Test
    fun settingsSectionLeftToRightReturnsToTheSectionList() {
        show()
        navigator.openSettings()
        settle()
        openSection("Display")
        swipeRightOn(SETTINGS_SECTION_SCREEN_TAG)
        assertOnSettings()
    }

    @Test
    fun settingsRightToLeftDoesNothing() {
        show()
        navigator.openSettings()
        settle()
        swipeLeftOn(SETTINGS_SCREEN_TAG)
        assertOnSettings()
        assertFalse(tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun settingsDoubleTapFlashesOnce() {
        show()
        navigator.openSettings()
        settle()
        doubleTapOn(SETTINGS_SCREEN_TAG, edge = true)
        assertEquals(1, flashes)
        assertOnSettings()
    }

    @Test
    fun settingsSectionLongPressOnEmptySpaceOpensTheSectionList() {
        show()
        navigator.openSettings()
        settle()
        openSection("Display")
        longPressOn(SETTINGS_SECTION_SCREEN_TAG, edge = true)
        assertOnSettings()
    }

    @Test
    fun aboutLongPressOnEmptySpaceOpensTheSectionList() {
        show()
        navigator.openSettings()
        settle()
        openSection("More")
        reveal("About & licences")
        compose.onNode(hasText("About & licences") and hasClickAction()).performClick()
        settle()
        settle()
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        longPressOn(ABOUT_SCREEN_TAG, edge = true)
        assertOnSettings()
    }

    private fun showLanSharing(lan: FakeLanSharing) {
        show(lan = lan)
        navigator.openSettings()
        settle()
        navigator.openLanSharing()
        settle()
        compose.onNodeWithTag(LAN_SHARING_TAG).assertIsDisplayed()
    }

    @Test
    fun lanSharingLeftToRightIsBack() = withLanSharing { lan ->
        showLanSharing(lan)
        swipeRightOn(LAN_SHARING_TAG)
        assertOnSettings()
        assertFalse(tagExists(LAN_SHARING_TAG))
    }

    @Test
    fun lanSharingLongPressOnEmptySpaceOpensSettings() = withLanSharing { lan ->
        showLanSharing(lan)
        longPressOn(LAN_SHARING_TAG, edge = true)
        assertOnSettings()
        assertFalse(tagExists(LAN_SHARING_TAG))
    }

    @Test
    fun lanSharingDoubleTapFlashesOnce() = withLanSharing { lan ->
        showLanSharing(lan)
        doubleTapOn(LAN_SHARING_TAG, edge = true)
        assertEquals(1, flashes)
        compose.onNodeWithTag(LAN_SHARING_TAG).assertIsDisplayed()
    }

    /**
     * Reaches the permission page the way a user does: Settings > Notifications > "Notification access". The stack is then
     * home, Settings (with the Notifications section open) and the permission page.
     */
    private fun showPermissionPage() {
        show()
        navigator.openSettings()
        settle()
        openSection("Notifications")
        reveal("Notification access")
        compose.onNode(hasText("Notification access") and hasClickAction()).performClick()
        settle()
        settle()
        compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()
    }

    private fun assertOnNotificationsSection() {
        // A section lays its rows out one frame after it opens.
        settle()
        settle()
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
        assertTrue(isDisplayed(hasText("Notification access")))
        assertFalse(tagExists(PERMISSION_EXPLANATION_TAG))
    }

    @Test
    fun permissionPageLeftToRightReturnsToTheNotificationsSection() {
        showPermissionPage()
        swipeRightOn(PERMISSION_EXPLANATION_TAG)
        assertOnNotificationsSection()
    }

    @Test
    fun permissionPageRightToLeftStays() {
        showPermissionPage()
        swipeLeftOn(PERMISSION_EXPLANATION_TAG)
        compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()
        assertFalse(tagExists(APP_LIST_SCREEN_TAG))
    }

    @Test
    fun permissionPageLongPressOnEmptySpaceOpensTheSectionList() {
        showPermissionPage()
        longPressOn(PERMISSION_EXPLANATION_TAG, edge = true)
        assertOnSettings()
        assertFalse(tagExists(PERMISSION_EXPLANATION_TAG))
    }

    @Test
    fun permissionPageDoubleTapFlashesOnce() {
        showPermissionPage()
        doubleTapOn(PERMISSION_EXPLANATION_TAG, edge = true)
        assertEquals(1, flashes)
        compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()
    }

    @Test
    fun systemBackOnASettingsSectionReturnsToTheSectionList() {
        show()
        navigator.openSettings()
        settle()
        openSection("Display")
        pressBack()
        assertOnSettings()
    }

    // ---------------------------------------------------------------- SAVED BINDINGS

    @Test
    fun savedGestureBindingsAreIgnoredAndKeptInStorage() {
        val saved = mapOf(
            "action:double_tap" to "settings",
            "action:swipe_left_to_right" to "search",
            "action:swipe_right_to_left" to "settings",
            "action:home_button" to "search",
        )
        runBlocking {
            repository.setFirstRunDone(true)
            store.edit { prefs -> saved.forEach { (k, v) -> prefs[stringPreferencesKey(k)] = v } }
        }
        show(settings = runBlocking { repository.settings.first() })

        doubleTapOn(HOME_SCREEN_TAG)
        assertEquals(1, flashes)
        assertOnHome()

        swipeRightOn(HOME_SCREEN_TAG)
        waitForTasksLoaded()
        pressBack()
        assertOnHome()

        swipeLeftOn(HOME_SCREEN_TAG)
        assertOnAppList()
        assertSearchNotFocused()
        pressBack()
        assertOnHome()

        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).performClick()
        settle()
        assertOnAppList()
        assertSearchNotFocused()

        val stored = runBlocking { store.data.first() }.asMap().mapKeys { it.key.name }
        saved.forEach { (key, value) -> assertEquals(key, value, stored[key]) }
    }

    @Test
    fun homeButtonOpensTheAppListEvenWithASavedNothingBinding() {
        runBlocking {
            repository.setFirstRunDone(true)
            store.edit { it[stringPreferencesKey("action:home_button")] = "nothing" }
        }
        show(settings = runBlocking { repository.settings.first() })

        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertIsDisplayed()
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).performClick()
        settle()
        assertOnAppList()
    }
}
