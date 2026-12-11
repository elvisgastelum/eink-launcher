package com.elvisgastelum.einklauncher.ui.settings.hidden

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.favorites.SettingsFlowHarness
import kotlinx.coroutines.flow.first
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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HiddenAppsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)
    private fun app(name: String) = AppEntry(key(name), label = "App $name", isSystemApp = false, isHidden = false)

    private lateinit var host: SettingsFlowHarness

    @Before
    fun setUp() {
        host = SettingsFlowHarness(compose, tmp.root, listOf(app("a"), app("b"), app("c")))
        host.start()
    }

    @After
    fun tearDown() = host.stop()

    private fun showHidden(vararg hidden: String, favorites: List<String> = emptyList(), searchSwipe: Boolean = false) {
        host.show {
            if (searchSwipe) setAction(ActionBinding.SWIPE_LEFT_TO_RIGHT, LauncherAction.Search)
            favorites.forEach { addFavorite(key(it)) }
            hidden.forEach { setHidden(key(it), true) }
        }
        host.openSettingsScreen("Hidden apps")
        compose.onNodeWithTag(HIDDEN_APPS_SCREEN_TAG).assertIsDisplayed()
    }

    private fun unhideButtons() = compose.onAllNodes(hasText("Unhide") and hasClickAction())

    @Test
    fun listsHiddenAppsWithUnhideAndKeepsThemOutOfListAndSearch() {
        showHidden("a")
        assertEquals(listOf("App a"), host.appLabels())
        assertEquals(1, unhideButtons().fetchSemanticsNodes().size)

        host.click("Back")
        host.click("Close")
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertEquals(listOf("App b", "App c"), host.appLabels())
        // The query filters: "c" matches "App c" only, so the other visible app "App b" is excluded.
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("c")
        host.settle()
        assertEquals(listOf("App c"), host.appLabels())
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextClearance()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("App a")
        host.settle()
        // The typed query sits in the field; no app row matches the hidden app.
        assertFalse(host.appLabels().contains("App a"))
    }

    @Test
    fun unhideReturnsAppToListAndSearchButNotToFavorites() {
        showHidden("a", favorites = listOf("a", "b"))
        // Hiding a favorite removed it from favorites already.
        assertEquals(listOf(key("b")), host.favorites())

        unhideButtons()[0].performClick()
        host.await { hiddenApps.first().isEmpty() }
        assertTrue(host.hidden().isEmpty())
        host.awaitUi { host.exists("No hidden apps.") }
        compose.onNodeWithText("No hidden apps.").assertIsDisplayed()
        assertEquals(listOf(key("b")), host.favorites())

        host.click("Back")
        host.click("Close")
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertTrue(host.appLabels().contains("App a"))
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("App a")
        host.settle()
        assertTrue(host.appLabels().contains("App a"))

        host.pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertEquals(listOf("App b"), host.appLabels())
    }

    @Test
    fun emptyStateWhenNothingIsHidden() {
        showHidden()
        compose.onNodeWithText("No hidden apps.").assertIsDisplayed()
        assertFalse(host.existsClickable("Unhide"))
    }

    @Test
    fun hiddenKeyWithoutAppShowsNotInstalledAndUnhides() {
        val gone = AppKey("com.gone.app/.Main", 0)
        host.show { setHidden(gone, true) }
        host.openSettingsScreen("Hidden apps")
        assertTrue(host.exists("com.gone.app (not installed)"))
        unhideButtons()[0].performClick()
        host.await { hiddenApps.first().isEmpty() }
        assertTrue(host.hidden().isEmpty())
        host.awaitUi { !host.exists("not installed") }
    }

    @Test
    fun backReturnsToSettingsList() {
        showHidden("a")
        host.click("Back")
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(HIDDEN_APPS_SCREEN_TAG))
    }

    private fun assertNoPagingText() {
        assertFalse(host.exists("Previous"))
        assertFalse(host.exists("Next"))
        assertFalse(host.exists(" / "))
    }

    /** Restarts the host with twelve hidden apps, enough for two or more pages. */
    private fun showManyHidden(extra: List<String> = ('a'..'l').map { it.toString() }) {
        host.stop()
        host = SettingsFlowHarness(compose, tmp.root, extra.map(::app))
        host.start()
        host.show { extra.forEach { setHidden(key(it), true) } }
        host.openSettingsScreen("Hidden apps")
    }

    @Test
    fun pagesBySwipeAndDotsWithoutPreviousNextOrIndicator() {
        showManyHidden()
        val (start, count) = host.position()
        assertEquals(0, start)
        assertTrue(count > 1)
        assertNoPagingText()
        val firstPage = host.appLabels()

        host.swipeUpOnPage()
        assertEquals(1 to count, host.position())
        assertFalse(host.exists(firstPage.first()))
        assertNoPagingText()
        host.swipeDownOnPage()
        assertEquals(0 to count, host.position())
        assertEquals(firstPage, host.appLabels())

        compose.onNodeWithTag("pageDot:1").performClick()
        host.settle()
        assertEquals(1 to count, host.position())
        assertFalse(host.exists(firstPage.first()))
        compose.onNodeWithTag("pageDot:0").performClick()
        host.settle()
        assertEquals(0 to count, host.position())

        host.swipeUpOnPage()
        host.click("Back")
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(HIDDEN_APPS_SCREEN_TAG))
    }

    @Test
    fun rightToLeftSwipeOpensTheList() {
        showHidden("a")
        host.swipeLeftOn(HIDDEN_APPS_SCREEN_TAG)
        host.awaitUi { host.tagExists(APP_LIST_SCREEN_TAG) }
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(HIDDEN_APPS_SCREEN_TAG))
    }

    @Test
    fun leftToRightSwipeOpensTheListWithSearch() {
        showHidden("a", searchSwipe = true)
        host.swipeRightOn(HIDDEN_APPS_SCREEN_TAG)
        host.awaitUi { host.tagExists(APP_LIST_SCREEN_TAG) }
        host.awaitUi {
            compose.onAllNodes(hasTestTag(SEARCH_FIELD_TAG)).fetchSemanticsNodes()
                .firstOrNull()?.config?.getOrNull(SemanticsProperties.Focused) == true
        }
    }

    @Test
    fun doubleTapRunsItsBinding() {
        host.show {
            setHidden(key("a"), true)
            setAction(ActionBinding.DOUBLE_TAP, LauncherAction.AppList)
        }
        host.openSettingsScreen("Hidden apps")
        compose.onNodeWithTag(HIDDEN_APPS_SCREEN_TAG).assertIsDisplayed()
        host.doubleTapOn(HIDDEN_APPS_SCREEN_TAG)
        host.awaitUi { host.tagExists(APP_LIST_SCREEN_TAG) }
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun unhidingTheOnlyItemOnLastPageClampsBackToPreviousPage() {
        val extra = ('a'..'l').map { it.toString() }
        showManyHidden(extra)
        assertTrue(host.position().second > 1)
        val firstPage = host.appLabels()
        // Page sizes are measured at runtime, so size the data to leave exactly one item on the last page.
        val perPage = firstPage.size
        val total = perPage + 1
        extra.drop(total).forEach { name -> runBlockingUnhide(name) }
        host.await { hiddenApps.first().size == total }
        host.awaitUi { host.position() == (0 to 2) }
        host.swipeUpOnPage()
        assertEquals(1 to 2, host.position())
        val last = host.appLabels().single()
        unhideButtons()[0].performClick()
        host.await { hiddenApps.first().size == perPage }
        host.awaitUi { host.position() == (0 to 1) && host.exists(firstPage.first()) }
        assertNoPagingText()
        assertEquals(firstPage, host.appLabels())
        assertFalse(host.appLabels().contains(last))
    }

    private fun runBlockingUnhide(name: String) {
        kotlinx.coroutines.runBlocking { host.repository.setHidden(key(name), false) }
        host.await { hiddenApps.first().none { it == key(name) } }
    }
}
