package com.elvisgastelum.einklauncher.ui.navigation

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.eink.RefreshEvent
import com.elvisgastelum.einklauncher.ui.actions.ACTION_SHEET_TAG
import com.elvisgastelum.einklauncher.ui.firstrun.FIRST_RUN_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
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

    private var swaps = 0
    private val launched = mutableListOf<AppEntry>()
    private val events = mutableListOf<RefreshEvent>()
    private lateinit var navigator: LauncherNavigator

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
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
        compose.setContent {
            EInkTheme {
                LauncherNavHost(
                    navigator = nav,
                    settings = settings,
                    apps = apps,
                    favorites = favorites,
                    repository = repository,
                    onLaunch = { launched += it },
                    onRefreshEvent = { events += it },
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

    private fun swipeUpOnHome() {
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeUp() }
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
        val shown = compose.onAllNodes(hasText("App ", substring = true))
            .fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].joinToString("") }
        assertEquals(names.reversed().take(24).map { "App $it" }, shown)
        assertFalse(tagText("App a"))
    }

    @Test
    fun screenSwapsAndBackNeverEmitRefreshEvents() {
        // Swaps go to onScreenSwap; PAGE_FLIP and CLOCK_MINUTE come only from the screens' own
        // callbacks. The clock reports CLOCK_MINUTE only when its displayed minute changes, which
        // never happens during this test, so the host must not emit anything by itself.
        show()
        swipeUpOnHome()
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
    fun swipeUpOpensListAndShortDownSwipeDoesNot() {
        show()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 30f)
        }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertEquals(0, swaps)

        swipeUpOnHome()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertFalse(tagExists(HOME_SCREEN_TAG))
        assertEquals(1, swaps)
    }

    @Test
    fun backFromListReturnsHomeAndBackAtHomeStays() {
        show()
        swipeUpOnHome()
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
        swipeUpOnHome()
        compose.runOnIdle { navigator.goHome() }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        swipeUpOnHome()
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
        swipeUpOnHome()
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
        swipeUpOnHome()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("abc")
        settle()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(hasText("abc"))

        compose.runOnIdle { navigator.goHome() }
        settle()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        swipeUpOnHome()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(hasText("abc").not())
    }

    @Test
    fun searchQueryClearsAfterBack() {
        show()
        swipeUpOnHome()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("abc")
        settle()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(hasText("abc"))

        pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()

        swipeUpOnHome()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(hasText("abc").not())
    }
}
