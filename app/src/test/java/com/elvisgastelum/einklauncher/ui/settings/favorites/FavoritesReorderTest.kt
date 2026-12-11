package com.elvisgastelum.einklauncher.ui.settings.favorites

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
import kotlinx.coroutines.flow.first
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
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

// Tall enough that three favorites (a name and three button lines each) share one page.
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h1000dp")
class FavoritesReorderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val names = ('a'..'h').map { it.toString() }
    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)
    private fun app(name: String) = AppEntry(key(name), label = "App $name", isSystemApp = false, isHidden = false)

    private lateinit var host: SettingsFlowHarness

    @Before
    fun setUp() {
        host = SettingsFlowHarness(compose, tmp.root, names.map(::app))
        host.start()
    }

    @After
    fun tearDown() = host.stop()

    private fun showFavorites(vararg favorites: String, searchSwipe: Boolean = false) {
        host.show {
            if (searchSwipe) setAction(ActionBinding.SWIPE_LEFT_TO_RIGHT, LauncherAction.Search)
            favorites.forEach { addFavorite(key(it)) }
        }
        host.openSettingsScreen("Favorites order")
        compose.onNodeWithTag(FAVORITES_ORDER_SCREEN_TAG).assertIsDisplayed()
    }

    private fun clickableCount(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().size

    @Test
    fun listsFavoritesInStoredOrderWithMoveButtons() {
        showFavorites("c", "a", "b")
        assertEquals(listOf("App c", "App a", "App b"), host.appLabels())
        // The first item has no Move up and the last no Move down (empty slots, no inert text); Remove is always live.
        assertEquals(2, clickableCount("Move up"))
        assertEquals(2, clickableCount("Move down"))
        assertEquals(3, clickableCount("Remove"))
        assertEquals(2, compose.onAllNodes(hasText("Move up")).fetchSemanticsNodes().size)
        assertEquals(2, compose.onAllNodes(hasText("Move down")).fetchSemanticsNodes().size)
    }

    @Test
    fun moveDownPersistsAndShowsOnScreenAndHome() {
        showFavorites("a", "b", "c")
        compose.onAllNodes(hasText("Move down") and hasClickAction())[0].performClickAndSettle()
        host.await { favorites.first() == listOf(key("b"), key("a"), key("c")) }
        assertEquals(listOf(key("b"), key("a"), key("c")), host.favorites())
        assertEquals(listOf("App b", "App a", "App c"), host.appLabels())

        host.backToHome()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertEquals(listOf("App b", "App a", "App c"), host.appLabels())
    }

    @Test
    fun moveUpPersistsAndShowsOnScreenAndHome() {
        showFavorites("a", "b", "c")
        compose.onAllNodes(hasText("Move up") and hasClickAction())[1].performClickAndSettle()
        host.await { favorites.first() == listOf(key("a"), key("c"), key("b")) }
        assertEquals(listOf(key("a"), key("c"), key("b")), host.favorites())
        assertEquals(listOf("App a", "App c", "App b"), host.appLabels())

        host.backToHome()
        assertEquals(listOf("App a", "App c", "App b"), host.appLabels())
    }

    @Test
    fun removeDropsFavoriteButKeepsAppInList() {
        showFavorites("a", "b", "c")
        compose.onAllNodes(hasText("Remove") and hasClickAction())[1].performClickAndSettle()
        host.await { favorites.first() == listOf(key("a"), key("c")) }
        assertEquals(listOf(key("a"), key("c")), host.favorites())
        assertEquals(listOf("App a", "App c"), host.appLabels())

        host.backToHome()
        assertEquals(listOf("App a", "App c"), host.appLabels())

        host.openListFromHome()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertTrue(host.exists("App b"))
    }

    @Test
    fun favoriteWhoseAppIsGoneShowsNotInstalledAndCanBeRemoved() {
        val gone = AppKey("com.gone.app/.Main", 0)
        host.show {
            addFavorite(key("a"))
            addFavorite(gone)
        }
        host.openSettingsScreen("Favorites order")
        assertTrue(host.exists("com.gone.app (not installed)"))
        compose.onAllNodes(hasText("Remove") and hasClickAction())[1].performClickAndSettle()
        host.await { favorites.first() == listOf(key("a")) }
        assertFalse(host.exists("not installed"))
        assertEquals(listOf(key("a")), host.favorites())
    }

    @Test
    fun emptyStateWhenNoFavorites() {
        showFavorites()
        compose.onNodeWithText("No favorites yet. Long-press an app in the list to add one.").assertIsDisplayed()
        assertFalse(host.existsClickable("Remove"))
    }

    private fun assertNoPagingText() {
        assertFalse(host.exists("Previous"))
        assertFalse(host.exists("Next"))
        assertFalse(host.exists(" / "))
    }

    @Test
    fun firstItemHasNoMoveUpAndLastHasNoMoveDown() {
        showFavorites("a", "b")
        assertEquals(1, compose.onAllNodes(hasText("Move up")).fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodes(hasText("Move down")).fetchSemanticsNodes().size)
    }

    @Test
    fun pagingBySwipeAndDotsMovesDownFollowsTheItem() {
        showFavorites(*names.toTypedArray())
        // Eight four-line items cannot fit one screen: page dots appear, never Previous, Next or "n / N".
        val (start, count) = host.position()
        assertEquals(0, start)
        assertTrue(count > 1)
        assertNoPagingText()
        val firstPage = host.appLabels()
        assertTrue(firstPage.size < names.size)
        assertEquals(names.take(firstPage.size).map { "App $it" }, firstPage)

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
        assertEquals(firstPage, host.appLabels())

        // Move the last item of page 1 down: it lands on page 2 and the view follows it.
        val last = firstPage.last()
        val downs = compose.onAllNodes(hasText("Move down") and hasClickAction())
        downs[downs.fetchSemanticsNodes().size - 1].performClickAndSettle()
        val moved = names[firstPage.size - 1]
        host.await { favorites.first()[firstPage.size] == key(moved) }
        host.awaitUi { host.position().first == 1 && host.exists(last) }
        compose.onNodeWithText(last).assertIsDisplayed()
        assertFalse(host.exists(firstPage.first()))
        assertNoPagingText()
    }

    @Test
    fun backFromALaterPageReturnsToSettings() {
        showFavorites(*names.toTypedArray())
        host.swipeUpOnPage()
        assertEquals(1, host.position().first)
        host.click("Back")
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(FAVORITES_ORDER_SCREEN_TAG))
    }

    @Test
    fun rightToLeftSwipeOpensTheList() {
        showFavorites("a")
        host.swipeLeftOn(FAVORITES_ORDER_SCREEN_TAG)
        host.awaitUi { host.tagExists(APP_LIST_SCREEN_TAG) }
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(FAVORITES_ORDER_SCREEN_TAG))
    }

    @Test
    fun leftToRightSwipeOpensTheListWithSearch() {
        showFavorites("a", searchSwipe = true)
        host.swipeRightOn(FAVORITES_ORDER_SCREEN_TAG)
        host.awaitUi { host.tagExists(APP_LIST_SCREEN_TAG) }
        host.awaitUi {
            compose.onAllNodes(hasTestTag(SEARCH_FIELD_TAG)).fetchSemanticsNodes()
                .firstOrNull()?.config?.getOrNull(SemanticsProperties.Focused) == true
        }
    }

    @Test
    fun doubleTapRunsItsBinding() {
        host.show {
            addFavorite(key("a"))
            setAction(ActionBinding.DOUBLE_TAP, LauncherAction.AppList)
        }
        host.openSettingsScreen("Favorites order")
        compose.onNodeWithTag(FAVORITES_ORDER_SCREEN_TAG).assertIsDisplayed()
        host.doubleTapOn(FAVORITES_ORDER_SCREEN_TAG)
        host.awaitUi { host.tagExists(APP_LIST_SCREEN_TAG) }
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun backReturnsToSettingsList() {
        showFavorites("a")
        host.click("Back")
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(FAVORITES_ORDER_SCREEN_TAG))
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performClickAndSettle() {
        performClick()
        host.settle()
    }
}
