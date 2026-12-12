package com.elvisgastelum.einklauncher.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
import com.elvisgastelum.einklauncher.notifications.NotificationListenerSource
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import com.elvisgastelum.einklauncher.ui.permissions.OptInServices
import com.elvisgastelum.einklauncher.ui.permissions.PERMISSION_EXPLANATION_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SECTION_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.about.ABOUT_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.actions.ACTION_PICKER_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.actions.FakeSystemActions
import com.elvisgastelum.einklauncher.ui.settings.pagePosition
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.tasks.TASKS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.tasks.testTasksRepository
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.flowOf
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

/** Back and Close land on the screen, Settings section and page the user left. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NavigationStateTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository
    private lateinit var tasksRepository: TasksRepository
    private var savedState = SavedStateHandle()
    private lateinit var navigator: LauncherNavigator

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        tasksRepository = testTasksRepository(job, tmp.root)
        navigator = LauncherNavigator(savedState, onScreenSwap = {})
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)

    private fun app(name: String) = AppEntry(key(name), label = "App $name", isSystemApp = false, isHidden = false)

    private fun numbered(count: Int) = (1..count).map { "%02d".format(it) }

    private fun content(
        apps: List<AppEntry>,
        favorites: List<AppKey>,
        registry: SaveableStateRegistry?,
    ) = @Composable {
        val services = OptInServices(NotificationListenerSource(flowOf(emptySet())), FakeSystemActions(enabled = false))
        EInkTheme {
            CompositionLocalProvider(
                LocalOptInServices provides services,
                LocalSaveableStateRegistry provides (registry ?: LocalSaveableStateRegistry.current),
            ) {
                LauncherNavHost(
                    navigator = navigator,
                    settings = LauncherSettings(firstRunDone = true),
                    apps = apps,
                    favorites = favorites,
                    repository = repository,
                    tasksRepository = tasksRepository,
                    onLaunch = {},
                    onRefreshEvent = {},
                )
            }
        }
    }

    private fun show(
        apps: List<AppEntry> = listOf(app("a"), app("b"), app("c")),
        favorites: List<AppKey> = listOf(key("a"), key("b")),
        restoration: StateRestorationTester? = null,
        registry: SaveableStateRegistry? = null,
    ) {
        val body = content(apps, favorites, registry)
        if (restoration != null) restoration.setContent { body() } else compose.setContent { body() }
        settle()
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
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

    private fun tagExists(tag: String) = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun textExists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun clickableExists(text: String, substring: Boolean = false) =
        compose.onAllNodes(hasText(text, substring = substring) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    private fun awaitUi(condition: () -> Boolean) {
        var guard = 0
        while (!condition() && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
        assertTrue("screen did not reach the expected condition", condition())
    }

    private fun waitForTasksLoaded() {
        awaitUi { textExists("Completed · 0") }
        compose.onNodeWithTag(TASKS_SCREEN_TAG).assertIsDisplayed()
    }

    /** Pages to the node with exactly [text], then taps it. */
    private fun click(text: String) {
        compose.revealOnPagedScreen(::settle) { clickableExists(text) }
        compose.onNode(hasText(text) and hasClickAction()).performClick()
        settle()
    }

    private fun openSettings() {
        compose.runOnIdle { navigator.openSettings() }
        settle()
    }

    private fun openTasks() {
        compose.runOnIdle { navigator.openTasks() }
        settle()
    }

    private fun openList() {
        compose.runOnIdle { navigator.openList() }
        settle()
    }

    private fun openAbout() {
        openSettings()
        click("More")
        click("About & licences")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
    }

    /** Counts the values in a saved state, however deeply its maps and lists nest them. */
    private fun savedValueCount(value: Any?): Int = when (value) {
        is Map<*, *> -> value.values.sumOf(::savedValueCount)
        is Collection<*> -> value.sumOf(::savedValueCount)
        else -> 1
    }

    private fun assertOnMain() {
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertDoesNotExist()
    }

    private fun assertOnSection(title: String) {
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertDoesNotExist()
        compose.onNode(hasText(title)).assertIsDisplayed()
    }

    @Test
    fun backFromTheAccessibilityPageReturnsToTheGesturePickerItWasOpenedFrom() {
        show()
        openSettings()
        click("Gestures")
        click("Double tap")
        click("Lock screen")
        awaitUi { tagExists(PERMISSION_EXPLANATION_TAG) }

        pressBack()
        assertFalse(tagExists(PERMISSION_EXPLANATION_TAG))
        assertFalse("the list of sections", tagExists(SETTINGS_SCREEN_TAG))
        assertFalse("Close on the picker", textExists("Close"))
        compose.onNodeWithTag(ACTION_PICKER_SCREEN_TAG).assertIsDisplayed()

        pressBack()
        assertOnSection("Gestures")

        pressBack()
        assertOnMain()
    }

    @Test
    fun closeOnTasksOpenedFromAboutReturnsToAbout() {
        show()
        openAbout()
        openTasks()
        waitForTasksLoaded()
        compose.onNodeWithText("Close").performClick()
        settle()
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun backOnTheListOpenedFromAboutReturnsToAbout() {
        show()
        openAbout()
        openList()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun settingsOpenedFromTheListsLastPageReturnsToThatPage() {
        val names = numbered(40)
        show(apps = names.map(::app), favorites = listOf(key("01")))
        swipeLeftOn(HOME_SCREEN_TAG)
        var guard = 0
        while (!clickableExists("Settings", substring = true) && guard++ < 30) {
            compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeUp() }
            settle()
        }
        assertTrue("the Settings row was never reached", clickableExists("Settings", substring = true))
        assertTrue("the list has several pages", guard > 0)
        compose.onNode(hasText("Settings", substring = true) and hasClickAction()).performClick()
        settle()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()

        pressBack()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertTrue("the last page's last app", textExists("App 40"))
        assertFalse("the first page", textExists("App 01"))
    }

    @Test
    fun homeKeepsItsPageAfterARoundTrip() {
        val names = numbered(30)
        show(apps = names.map(::app), favorites = names.map(::key))
        val pages = compose.pagePosition().second
        assertTrue("home has several pages", pages >= 2)
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeUp() }
        settle()
        assertEquals(1, compose.pagePosition().first)

        swipeLeftOn(HOME_SCREEN_TAG)
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertEquals(1, compose.pagePosition().first)

        swipeLeftOn(HOME_SCREEN_TAG)
        swipeRightOn(APP_LIST_SCREEN_TAG)
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertEquals(1, compose.pagePosition().first)
    }

    @Test
    fun settingsOpensOnTheSectionListAfterItWasLeftWithBack() {
        show()
        openAbout()
        var guard = 0
        while (!tagExists(HOME_SCREEN_TAG) && guard++ < 6) pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        openSettings()
        assertOnMain()
    }

    @Test
    fun settingsOpensOnTheSectionListAfterItWasLeftForHome() {
        show()
        openSettings()
        click("More")
        assertOnSection("More")
        openList()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        swipeRightOn(APP_LIST_SCREEN_TAG)
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        openSettings()
        assertOnMain()
    }

    @Test
    fun settingsOpensOnTheSectionListAfterTheListBelowItWasReturnedTo() {
        show()
        swipeLeftOn(HOME_SCREEN_TAG)
        openSettings()
        click("More")
        assertOnSection("More")
        // The list is already on the stack under Settings: opening it returns to it and takes Settings off the stack.
        openList()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()

        openSettings()
        assertOnMain()
        pressBack()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun aScreenTakenOffTheStackLeavesNothingInTheSavedState() {
        val registry = SaveableStateRegistry(restoredValues = null) { true }
        show(registry = registry)
        fun visitMoreAndLeaveWithBack() {
            openSettings()
            click("More")
            assertOnSection("More")
            pressBack()
            pressBack()
            compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        }

        visitMoreAndLeaveWithBack()
        val afterOneVisit = compose.runOnIdle { savedValueCount(registry.performSave()) }
        repeat(3) { visitMoreAndLeaveWithBack() }
        assertEquals(afterOneVisit, compose.runOnIdle { savedValueCount(registry.performSave()) })
    }

    @Test
    fun theOpenSettingsSectionSurvivesRecreationWithARestoredNavigator() {
        val restoration = StateRestorationTester(compose)
        show(restoration = restoration)
        openSettings()
        click("More")
        assertOnSection("More")

        navigator = LauncherNavigator(savedState, onScreenSwap = {})
        compose.mainClock.autoAdvance = true
        restoration.emulateSavedInstanceStateRestore()
        compose.mainClock.autoAdvance = false
        settle()

        assertOnSection("More")
        pressBack()
        assertOnMain()
    }
}
