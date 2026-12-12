package com.elvisgastelum.einklauncher.ui.settings.favorites

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.paging.assertTextClearsPageDots
import com.elvisgastelum.einklauncher.ui.paging.goToPageWithDots
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import kotlinx.coroutines.flow.first
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SECTION_SCREEN_TAG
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
import org.robolectric.annotation.GraphicsMode

// A short screen: sixteen one-line favorites need more than one page.
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class FavoritesReorderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val names = ('a'..'p').map { it.toString() }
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

    private fun control(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun select(name: String) {
        compose.onNode(hasText("App $name") and hasClickAction()).performClickAndSettle()
    }

    private fun assertSelected(name: String, selected: Boolean) {
        compose.onNode(hasText("App $name") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, selected))
    }

    private fun assertEnabled(text: String, enabled: Boolean) {
        if (enabled) control(text).assertIsEnabled() else control(text).assertIsNotEnabled()
    }

    private fun assertStyle(text: String, style: TextActionStyle) {
        control(text).assert(SemanticsMatcher.expectValue(TextActionStyleKey, style))
    }

    @Test
    fun listsFavoritesInStoredOrderWithDisabledControlsBeforeATap() {
        showFavorites("c", "a", "b")
        assertEquals(listOf("App c", "App a", "App b"), host.appLabels())
        assertTrue(host.exists("Tap a favorite, then move it."))
        listOf("Up", "Down", "Remove").forEach { assertEnabled(it, false) }
        assertStyle("Up", TextActionStyle.Plain)
        assertStyle("Down", TextActionStyle.Main)
        assertStyle("Remove", TextActionStyle.Plain)
        listOf("c", "a", "b").forEach { assertSelected(it, false) }
    }

    @Test
    fun tappingAFavoriteSelectsItAndEnablesTheControlsThatApply() {
        showFavorites("a", "b", "c")
        select("b")
        assertSelected("b", true)
        assertSelected("a", false)
        assertSelected("c", false)
        listOf("Up", "Down", "Remove").forEach { assertEnabled(it, true) }

        select("a")
        assertSelected("a", true)
        assertSelected("b", false)
        assertEnabled("Up", false)
        assertEnabled("Down", true)
        assertEnabled("Remove", true)

        select("c")
        assertSelected("c", true)
        assertEnabled("Up", true)
        assertEnabled("Down", false)
        assertEnabled("Remove", true)

        // Tapping the selected favorite again keeps it selected.
        select("c")
        assertSelected("c", true)
    }

    @Test
    fun downPersistsKeepsTheSelectionAndShowsOnScreenAndHome() {
        showFavorites("a", "b", "c")
        select("a")
        control("Down").performClickAndSettle()
        host.await { favorites.first() == listOf(key("b"), key("a"), key("c")) }
        assertEquals(listOf(key("b"), key("a"), key("c")), host.favorites())
        assertEquals(listOf("App b", "App a", "App c"), host.appLabels())
        assertSelected("a", true)

        host.backToHome()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertEquals(listOf("App b", "App a", "App c"), host.appLabels())
    }

    @Test
    fun upTwiceInARowPersistsEachStepAndKeepsTheSelection() {
        showFavorites("a", "b", "c")
        select("c")
        control("Up").performClickAndSettle()
        host.await { favorites.first() == listOf(key("a"), key("c"), key("b")) }
        assertSelected("c", true)
        control("Up").performClickAndSettle()
        host.await { favorites.first() == listOf(key("c"), key("a"), key("b")) }
        assertEquals(listOf(key("c"), key("a"), key("b")), host.favorites())
        assertEquals(listOf("App c", "App a", "App b"), host.appLabels())
        assertSelected("c", true)
        assertEnabled("Up", false)
    }

    @Test
    fun removeDropsTheSelectedFavoriteButKeepsAppInList() {
        showFavorites("a", "b", "c")
        select("b")
        control("Remove").performClickAndSettle()
        host.await { favorites.first() == listOf(key("a"), key("c")) }
        assertEquals(listOf(key("a"), key("c")), host.favorites())
        assertEquals(listOf("App a", "App c"), host.appLabels())
        // Nothing is selected afterwards.
        listOf("Up", "Down", "Remove").forEach { assertEnabled(it, false) }
        listOf("a", "c").forEach { assertSelected(it, false) }

        host.backToHome()
        assertEquals(listOf("App a", "App c"), host.appLabels())

        host.openListFromHome()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        assertTrue(host.exists("App b"))
    }

    @Test
    fun favoriteWhoseAppIsGoneShowsNotInstalledAndCanBeSelectedAndRemoved() {
        val gone = AppKey("com.gone.app/.Main", 0)
        host.show {
            addFavorite(key("a"))
            addFavorite(gone)
        }
        host.openSettingsScreen("Favorites order")
        assertTrue(host.exists("com.gone.app (not installed)"))
        compose.onNode(hasText("com.gone.app (not installed)") and hasClickAction()).performClickAndSettle()
        compose.onNode(hasText("com.gone.app (not installed)") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        control("Remove").performClickAndSettle()
        host.await { favorites.first() == listOf(key("a")) }
        assertFalse(host.exists("not installed"))
        assertEquals(listOf(key("a")), host.favorites())
    }

    @Test
    fun emptyStateWhenNoFavorites() {
        showFavorites()
        compose.onNodeWithText("No favorites yet. Long-press an app in the list to add one.").assertIsDisplayed()
        assertFalse(host.exists("Tap a favorite"))
        assertFalse(host.existsClickable("Up"))
        assertFalse(host.existsClickable("Down"))
        assertFalse(host.existsClickable("Remove"))
    }

    private fun assertNoPagingText() {
        assertFalse(host.exists("Previous"))
        assertFalse(host.exists("Next"))
        assertFalse(host.exists(" / "))
    }

    @Test
    fun pagingBySwipeAndDotsMovingDownFollowsTheItem() {
        showFavorites(*names.toTypedArray())
        // Sixteen rows cannot fit one screen: page dots appear, never Previous, Next or "n / N".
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

        compose.tapPageDots(host::settle)
        assertEquals(1 to count, host.position())
        assertFalse(host.exists(firstPage.first()))
        compose.goToPageWithDots(0, host::settle)
        assertEquals(0 to count, host.position())
        assertEquals(firstPage, host.appLabels())

        // Move the last item of page 1 down: it lands on page 2 and the view follows it, still selected.
        val last = firstPage.last()
        val moved = names[firstPage.size - 1]
        select(moved)
        control("Down").performClickAndSettle()
        host.await { favorites.first()[firstPage.size] == key(moved) }
        host.awaitUi { host.position().first == 1 && host.exists(last) }
        compose.onNodeWithText(last).assertIsDisplayed()
        assertSelected(moved, true)
        assertFalse(host.exists(firstPage.first()))
        assertNoPagingText()
    }

    private fun assertFavoritesClearTheDots(size: TextSize) {
        // Long names fill each row to the end of its text area, where it must still clear the dots.
        host.stop()
        host = SettingsFlowHarness(compose, tmp.root, names.map { app(it).copy(label = "W".repeat(20)) })
        host.start()
        host.show(size) { names.forEach { addFavorite(key(it)) } }
        host.openSettingsScreen("Favorites order")
        compose.onNodeWithTag(FAVORITES_ORDER_SCREEN_TAG).assertIsDisplayed()
        assertTrue("$size: the list shows page dots", compose.hasPageDots())
        val pages = compose.pageDotsPosition().second
        assertTrue("$size: at least two pages, not $pages", pages >= 2)
        repeat(pages) {
            compose.assertTextClearsPageDots()
            compose.tapPageDots(host::settle)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun favoritesOrderTextEndsClearOfThePageDotsAtSizeS() = assertFavoritesClearTheDots(TextSize.S)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun favoritesOrderTextEndsClearOfThePageDotsAtSizeM() = assertFavoritesClearTheDots(TextSize.M)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun favoritesOrderTextEndsClearOfThePageDotsAtSizeL() = assertFavoritesClearTheDots(TextSize.L)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun favoritesOrderTextEndsClearOfThePageDotsAtSizeXL() = assertFavoritesClearTheDots(TextSize.XL)

    @Test
    fun backFromALaterPageReturnsToSettings() {
        showFavorites(*names.toTypedArray())
        host.swipeUpOnPage()
        assertEquals(1, host.position().first)
        host.click("Back")
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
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
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
        assertFalse(host.tagExists(FAVORITES_ORDER_SCREEN_TAG))
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performClickAndSettle() {
        performClick()
        host.settle()
    }
}
