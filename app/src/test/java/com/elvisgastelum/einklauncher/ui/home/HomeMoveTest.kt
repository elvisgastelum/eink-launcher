package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.actions.ACTION_SHEET_TAG
import com.elvisgastelum.einklauncher.ui.clock.HOME_CLOCK_TIME_TAG
import com.elvisgastelum.einklauncher.data.settings.TasksOnHome
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.shownPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDot
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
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

/** Screens 5b and 5a: Move in a favorite's menu on home, then moving it with Up, Down and Done. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class HomeMoveTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val names = ('a'..'l').map { it.toString() }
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

    private fun showHome(vararg favorites: String) {
        host.show {
            favorites.forEach { addFavorite(key(it)) }
            setFooterNote("Read 20 pages today")
        }
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
    }

    private fun longPress(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performTouchInput { longClick() }
        host.settle()
    }

    /** Long-press [label] on home, then Move in its menu. */
    private fun startMoving(label: String) {
        longPress(label)
        host.click("Move")
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
    }

    private fun control(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun isMoving() = host.exists("Moving ")

    private fun clockBounds() = compose.onNodeWithTag(HOME_CLOCK_TIME_TAG, useUnmergedTree = true).getBoundsInRoot()

    private fun shownLabels() = host.appLabels().filterNot { it.startsWith("Moving") }

    /**
     * Waits until the favorites on screen are a run of the saved order. The store answers before home recomposes, so
     * this is what tells the screen caught up with the last write.
     */
    private fun awaitScreenShowsSavedOrder() {
        host.awaitUi {
            val saved = host.favorites().mapNotNull { saved -> names.firstOrNull { key(it) == saved }?.let { "App $it" } }
            val shown = shownLabels()
            shown.isNotEmpty() && java.util.Collections.indexOfSubList(saved, shown) >= 0
        }
    }

    private fun selected(label: String) =
        compose.onAllNodes(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
            .fetchSemanticsNodes().isNotEmpty()

    @Test
    fun longPressAFavoriteOnHomeShowsMoveFirst() {
        showHome("a", "b", "c")
        longPress("App b")
        compose.onNodeWithTag(ACTION_SHEET_TAG).assertIsDisplayed()
        val move = control("Move").getBoundsInRoot().top
        val remove = control("Remove from favorites").getBoundsInRoot().top
        assertTrue("Move sits above Remove from favorites", move < remove)
    }

    @Test
    fun theAppListMenuHasNoMove() {
        showHome("a", "b", "c")
        host.openListFromHome()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        longPress("App b")
        compose.onNodeWithTag(ACTION_SHEET_TAG).assertIsDisplayed()
        assertTrue(host.existsClickable("Remove from favorites"))
        assertFalse(compose.onAllNodes(hasText("Move") and hasClickAction()).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun movingUnderlinesTheFavoriteNamesItAndHidesTheIconsAndFooter() {
        showHome("a", "b", "c")
        assertTrue(host.tagExists(HOME_FOOTER_TAG))
        assertTrue(host.tagExists(HOME_ACTION_BUTTON_TAG))
        assertTrue(host.tagExists(HOME_LAN_SHARING_TAG))
        assertTrue(host.tagExists(HOME_STATUS_DATE_TAG))

        startMoving("App b")
        assertFalse(host.tagExists(ACTION_SHEET_TAG))
        assertTrue(host.exists("Moving App b"))
        assertTrue("the moved favorite is underlined (selected)", selected("App b"))
        assertFalse(selected("App a"))
        assertFalse(host.tagExists(HOME_FOOTER_TAG))
        assertFalse(host.tagExists(HOME_ACTION_BUTTON_TAG))
        assertFalse("the top-right LAN sharing icon hides too", host.tagExists(HOME_LAN_SHARING_TAG))
        assertFalse(host.tagExists(HOME_STATUS_DATE_TAG))
        control("Up").assertIsEnabled().assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Plain))
        control("Down").assertIsEnabled().assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Plain))
        control("Done").assertIsEnabled().assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        // Up, Down and Done sit at the bottom, below every favorite.
        val lastRow = compose.onNode(hasText("App c") and hasClickAction()).getBoundsInRoot().bottom
        assertTrue(control("Done").getBoundsInRoot().top >= lastRow)
    }

    @Test
    fun upAndDownSaveEachStepAndGreyAtTheEnds() {
        showHome("a", "b", "c")
        startMoving("App b")

        control("Down").performClick()
        host.await { favorites.first() == listOf(key("a"), key("c"), key("b")) }
        awaitScreenShowsSavedOrder()
        assertEquals(listOf("App a", "App c", "App b"), shownLabels())
        control("Down").assertIsNotEnabled()
        assertTrue("still moving after a step", isMoving())

        control("Up").performClick()
        host.await { favorites.first() == listOf(key("a"), key("b"), key("c")) }
        awaitScreenShowsSavedOrder()
        control("Up").performClick()
        host.await { favorites.first() == listOf(key("b"), key("a"), key("c")) }
        awaitScreenShowsSavedOrder()
        assertEquals(listOf("App b", "App a", "App c"), shownLabels())
        control("Up").assertIsNotEnabled()
        assertTrue(selected("App b"))
    }

    @Test
    fun doneEndsTheMove() {
        showHome("a", "b", "c")
        startMoving("App b")
        host.click("Done")
        assertFalse(isMoving())
        assertFalse(host.existsClickable("Up"))
        assertFalse(selected("App b"))
        assertTrue(host.tagExists(HOME_FOOTER_TAG))
        assertTrue(host.tagExists(HOME_ACTION_BUTTON_TAG))
        assertTrue(host.tagExists(HOME_LAN_SHARING_TAG))
        assertTrue(host.tagExists(HOME_STATUS_DATE_TAG))
    }

    @Test
    fun theClockKeepsItsSizeWhenTheLanIconHides() {
        showHome("a", "b", "c")
        val before = clockBounds()
        startMoving("App b")
        assertEquals("the clock keeps its place and size", before, clockBounds())
    }

    @Test
    fun backEndsTheMoveAndStaysHome() {
        showHome("a", "b", "c")
        startMoving("App b")
        host.pressBack()
        assertFalse(isMoving())
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertTrue(host.tagExists(HOME_FOOTER_TAG))
    }

    @Test
    fun tappingAnotherAppEndsTheMoveWithoutLaunchingIt() {
        showHome("a", "b", "c")
        startMoving("App b")
        control("App a").performClick()
        host.settle()
        assertFalse(isMoving())
        assertTrue("no app launched", host.launched.isEmpty())
        // Once the move ended, a tap launches again.
        control("App a").performClick()
        host.settle()
        assertEquals(listOf(key("a")), host.launched.map { it.key })
    }

    @Test
    fun longPressDuringAMoveOpensNoMenu() {
        showHome("a", "b", "c")
        startMoving("App b")
        longPress("App a")
        assertFalse(host.tagExists(ACTION_SHEET_TAG))
        assertTrue(isMoving())
    }

    @Test
    fun upAndDownCrossPagesAndTheViewFollows() {
        showHome(*names.toTypedArray())
        assertTrue("12 favorites need a second page at 360x640", host.position().second > 1)
        startMoving("App a")
        assertEquals(0, host.position().first)

        // Down one place at a time until App a reaches the next page; the view follows it there.
        var guard = 0
        while (host.position().first == 0 && guard++ < names.size) {
            val before = host.favorites().indexOf(key("a"))
            control("Down").performClick()
            host.await { favorites.first().indexOf(key("a")) == before + 1 }
            awaitScreenShowsSavedOrder()
        }
        assertEquals(1, host.position().first)
        assertTrue(host.appLabels().contains("App a"))
        assertTrue(selected("App a"))
        assertTrue(isMoving())

        // One Up takes it back to the end of the first page, and the view follows again.
        val crossedAt = host.favorites().indexOf(key("a"))
        control("Up").performClick()
        host.await { favorites.first().indexOf(key("a")) == crossedAt - 1 }
        awaitScreenShowsSavedOrder()
        host.awaitUi { host.position().first == 0 }
        assertTrue(host.appLabels().contains("App a"))
        assertTrue(selected("App a"))
    }

    @Test
    fun swipesAndDotsKeepThePageDuringAMove() {
        showHome(*names.toTypedArray())
        startMoving("App a")
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeUp() }
        host.settle()
        assertEquals(0, host.position().first)
        compose.tapPageDots(host::settle)
        assertEquals(0, host.position().first)
        assertTrue(selected("App a"))
        assertTrue(isMoving())
    }

    @Test
    fun tappingAnyDotDuringAMoveKeepsThePage() {
        showHome(*names.toTypedArray())
        startMoving("App a")
        val count = compose.pageDotsPosition().second
        assertTrue(count > 1)
        for (target in 1 until count) {
            if (target !in compose.shownPageDots()) continue
            compose.tapPageDot(target, host::settle)
            assertEquals(0, host.position().first)
        }
        assertTrue(selected("App a"))
        assertTrue(isMoving())
    }

    @Test
    fun doneKeepsTheMovedFavoriteShownWhenTheMoveFitFewerRows() {
        // With no date or task count home has no status line, but a move always shows its "Moving" line: the move
        // fits fewer rows per page than home once it ends (largest text size, so one row is enough to tip it).
        host.show(TextSize.XL) {
            names.forEach { addFavorite(key(it)) }
            setShowDate(false)
            setTasksOnHome(TasksOnHome.OFF)
        }
        val firstPage = host.appLabels()
        val last = firstPage.last()
        startMoving(last)
        val movingRows = shownLabels()
        // Home's first page ends at the last favorite; the move's page holds fewer rows, so it starts further on.
        assertTrue("the move shows the moved favorite", movingRows.contains(last))
        assertFalse("the move's page is not home's first page", movingRows.contains(firstPage.first()))
        host.click("Done")
        assertFalse(isMoving())
        assertEquals(0, host.position().first)
        assertEquals(firstPage, host.appLabels())
    }

    @Test
    fun upPassesASavedFavoriteThatHomeDoesNotShow() {
        val gone = AppKey("com.gone.app/.Main", 0)
        host.show {
            addFavorite(key("a"))
            addFavorite(gone)
            addFavorite(key("b"))
        }
        assertEquals(listOf("App a", "App b"), host.appLabels())
        startMoving("App b")
        control("Up").performClick()
        host.await { favorites.first() == listOf(key("b"), key("a"), gone) }
        awaitScreenShowsSavedOrder()
        assertEquals(listOf("App b", "App a"), shownLabels())
        control("Up").assertIsNotEnabled()
    }

    @Test
    fun leavingHomeEndsTheMove() {
        showHome("a", "b", "c")
        startMoving("App b")
        host.openListFromHome()
        compose.onNodeWithTag(APP_LIST_SCREEN_TAG).assertIsDisplayed()
        host.pressBack()
        compose.onNodeWithTag(HOME_SCREEN_TAG).assertIsDisplayed()
        assertFalse(isMoving())
    }

    @Test
    fun aMoveOfAFavoriteRemovedElsewhereEnds() {
        showHome("a", "b", "c")
        startMoving("App b")
        kotlinx.coroutines.runBlocking { host.repository.removeFavorite(key("b")) }
        host.awaitUi { !isMoving() }
        assertTrue(host.tagExists(HOME_FOOTER_TAG))
    }
}
