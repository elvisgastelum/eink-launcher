package com.elvisgastelum.einklauncher.ui.settings.favorites

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.flow.first
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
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

    private fun showFavorites(vararg favorites: String) {
        host.show { favorites.forEach { addFavorite(key(it)) } }
        host.openSettingsScreen("Favorites order")
        compose.onNodeWithTag(FAVORITES_ORDER_SCREEN_TAG).assertIsDisplayed()
    }

    private fun clickableCount(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().size

    @Test
    fun listsFavoritesInStoredOrderWithMoveButtons() {
        showFavorites("c", "a", "b")
        assertEquals(listOf("App c", "App a", "App b"), host.appLabels())
        // Move up is inert on the first item, Move down on the last; Remove is always live.
        assertEquals(2, clickableCount("Move up"))
        assertEquals(2, clickableCount("Move down"))
        assertEquals(3, clickableCount("Remove"))
        assertEquals(3, compose.onAllNodes(hasText("Move up")).fetchSemanticsNodes().size)
        assertEquals(3, compose.onAllNodes(hasText("Move down")).fetchSemanticsNodes().size)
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

    @Test
    fun pagingNextShowsLaterItemsAndMoveDownFollowsTheItem() {
        showFavorites(*names.toTypedArray())
        // Eight four-line items cannot fit one screen: paging controls and an indicator appear.
        assertTrue(host.existsClickable("Next"))
        assertTrue(host.exists("1 / "))
        val firstPage = host.appLabels()
        assertTrue(firstPage.size < names.size)
        assertEquals(names.take(firstPage.size).map { "App $it" }, firstPage)

        host.click("Next")
        assertTrue(host.exists("2 / "))
        assertFalse(host.exists(firstPage.first()))
        host.click("Previous")
        assertEquals(firstPage, host.appLabels())

        // Move the last item of page 1 down: it lands on page 2 and the view follows it.
        val last = firstPage.last()
        val downs = compose.onAllNodes(hasText("Move down") and hasClickAction())
        downs[downs.fetchSemanticsNodes().size - 1].performClickAndSettle()
        val moved = names[firstPage.size - 1]
        host.await { favorites.first()[firstPage.size] == key(moved) }
        assertTrue(host.exists("2 / "))
        compose.onNodeWithText(last).assertIsDisplayed()
        assertFalse(host.exists(firstPage.first()))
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
