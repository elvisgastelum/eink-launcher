package com.elvisgastelum.einklauncher.ui.firstrun

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.launcheractions.LauncherActionRunner
import com.elvisgastelum.einklauncher.ui.launcheractions.firstRunGestureActions
import com.elvisgastelum.einklauncher.ui.paging.PAGE_DOTS_TAG
import com.elvisgastelum.einklauncher.ui.paging.assertPageDotsShow
import com.elvisgastelum.einklauncher.ui.paging.assertTextClearsPageDots
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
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
import org.robolectric.annotation.GraphicsMode
import java.io.File

private class FakeHomeRole(var held: Boolean, var intent: Intent?) : HomeRoleAccess {
    override fun isHeld() = held
    override fun requestIntent() = intent
}

/** Records every launched intent; answers with [resultCode] or throws for actions in [missing]. */
private class TestRegistry : ActivityResultRegistry() {
    val launched = mutableListOf<Intent>()
    val missing = mutableSetOf<String>()
    var resultCode = Activity.RESULT_CANCELED
    var onResult: () -> Unit = {}

    override fun <I : Any?, O : Any?> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        val intent = input as Intent
        launched += intent
        if (intent.action in missing) throw ActivityNotFoundException(intent.action)
        onResult()
        dispatchResult(requestCode, resultCode, null)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class FirstRunTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository
    private val registry = TestRegistry()
    private val role = FakeHomeRole(held = false, intent = Intent("test.REQUEST_ROLE"))
    private var done = 0

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)

    private fun app(name: String) = AppEntry(key(name), label = "App $name", isSystemApp = false, isHidden = false)

    private fun show(apps: List<AppEntry> = listOf(app("a"), app("b"), app("c")), content: (@androidx.compose.runtime.Composable (@androidx.compose.runtime.Composable () -> Unit) -> Unit)? = null) {
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                EInkTheme {
                    val screen = @androidx.compose.runtime.Composable {
                        FirstRunScreen(repository, apps, onDone = { done++ }, homeRole = role)
                    }
                    if (content == null) screen() else content(screen)
                }
            }
        }
        settle()
    }

    private fun settle() {
        // The measured area height feeds back into composition, which needs a few frames to converge.
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        settle()
    }

    private fun swipeUpOnPages() {
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(center, center + androidx.compose.ui.geometry.Offset(0f, -80.dp.toPx()), durationMillis = 200)
        }
        settle()
    }

    private fun swipeDownOnPages() {
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            swipe(center, center + androidx.compose.ui.geometry.Offset(0f, 80.dp.toPx()), durationMillis = 200)
        }
        settle()
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun existsTag(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun favorites() = runBlocking { repository.favorites.first() }

    /** Advances frames while polling: tap coroutines resume on the UI dispatcher, which only runs on frames. */
    private fun awaitFavorites(count: Int) {
        val deadline = System.currentTimeMillis() + 5000
        while (favorites().size != count && System.currentTimeMillis() < deadline) {
            settle()
            Thread.sleep(20)
        }
        settle()
        settle()
    }

    /** Waits for an asynchronous UI result that changes no stored value (for example the limit message), which awaitFavorites cannot detect. */
    private fun awaitText(text: String) {
        val deadline = System.currentTimeMillis() + 5000
        while (compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() && System.currentTimeMillis() < deadline) {
            settle()
            Thread.sleep(20)
        }
        settle()
    }

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun rowWithState(label: String) =
        hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)

    private fun assertRowState(label: String, state: ToggleableState) {
        compose.onNode(rowWithState(label))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, state))
    }

    private fun boundsOf(matcher: SemanticsMatcher) = compose.onNode(matcher).fetchSemanticsNode().boundsInRoot

    private fun rootBounds() = compose.onNodeWithTag(FIRST_RUN_SCREEN_TAG).fetchSemanticsNode().boundsInRoot

    private fun action(label: String) = hasText(label) and hasClickAction()

    /** The group is centred on the root, sits within 17 dp above its bottom edge, and [first] is left of [second]. */
    private fun assertBottomCentreGroup(first: String, second: String?) {
        val dp = compose.density.density
        val root = rootBounds()
        val left = boundsOf(action(first))
        val right = if (second == null) left else boundsOf(action(second))
        listOf(left, right).forEach {
            assertTrue("bottom ${it.bottom} within 17dp of ${root.bottom}", it.bottom <= root.bottom && it.bottom >= root.bottom - 17 * dp)
        }
        if (second != null) assertTrue("$first ${left.right} left of $second ${right.left}", left.right <= right.left)
        val centre = (left.left + right.right) / 2f
        assertEquals("group centre", (root.left + root.right) / 2f, centre, 1 * dp)
    }

    @Test
    fun homeRoleControlsSitAtTheBottomCentre() {
        show()
        assertBottomCentreGroup("Skip", "Set as default home")
        compose.onNode(action("Set as default home")).performClick()
        settle()
        compose.onNodeWithText("Not set as default home.").assertIsDisplayed()
        assertBottomCentreGroup("Skip", "Open home settings")
        role.held = true
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
        assertBottomCentreGroup("Continue", null)
    }

    @Test
    fun favoritesStepIsPickFavoritesWithBackAndDoneAtTheBottomCentre() {
        show()
        click("Skip")
        compose.onNodeWithText("Pick favorites").assertIsDisplayed()
        assertBottomCentreGroup("Back", "Done")
    }

    @Test
    fun tickingAnAppKeepsItsNameInPlace() {
        show()
        click("Skip")
        val dp = compose.density.density
        assertRowState("App a", ToggleableState.Off)
        val before = boundsOf(hasText("App a")).left
        click("App a")
        awaitFavorites(1)
        assertRowState("App a", ToggleableState.On)
        val after = boundsOf(hasText("App a")).left
        assertEquals("name x before and after ticking", before, after, 0.5f * dp)
    }

    private fun assertFavoritesStep() {
        compose.onNodeWithText("Pick favorites").assertIsDisplayed()
    }

    @Test
    fun requestLaunchesRoleIntentAndHeldResultShowsFavorites() {
        registry.resultCode = Activity.RESULT_OK
        registry.onResult = { role.held = true }
        show()
        compose.onAllNodesWithTextCount("Set as default home", 2)
        compose.onNodeWithText("Not set as default home.").assertDoesNotExist()
        compose.onNode(hasText("Set as default home") and androidx.compose.ui.test.hasClickAction()).performClick()
        settle()
        assertEquals(listOf("test.REQUEST_ROLE"), registry.launched.map { it.action })
        assertFavoritesStep()
        assertEquals(0, done)
    }

    @Test
    fun deniedRoleShowsStatusOffersSettingsAndSkip() {
        show()
        compose.onNode(hasText("Set as default home") and androidx.compose.ui.test.hasClickAction()).performClick()
        settle()
        compose.onNodeWithText("Not set as default home.").assertIsDisplayed()
        click("Open home settings")
        assertEquals(listOf("test.REQUEST_ROLE", Settings.ACTION_HOME_SETTINGS), registry.launched.map { it.action })
        compose.onNodeWithText("Not set as default home.").assertIsDisplayed()
        click("Skip")
        assertFavoritesStep()
        assertEquals(0, done)
    }

    private fun assertStyle(text: String, style: TextActionStyle) {
        compose.onNode(hasText(text) and androidx.compose.ui.test.hasClickAction())
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, style))
    }

    @Test
    fun stepActionsUseMainForTheForwardActionAndPlainForTheOther() {
        show()
        assertStyle("Set as default home", TextActionStyle.Main)
        assertStyle("Skip", TextActionStyle.Plain)
        click("Skip")
        assertStyle("Done", TextActionStyle.Main)
        assertStyle("Back", TextActionStyle.Plain)
    }

    @Test
    fun nullRequestIntentLaunchesHomeSettings() {
        role.intent = null
        show()
        compose.onNode(hasText("Set as default home") and androidx.compose.ui.test.hasClickAction()).performClick()
        settle()
        assertEquals(listOf(Settings.ACTION_HOME_SETTINGS), registry.launched.map { it.action })
    }

    @Test
    fun missingActivitiesShowMessageAndSkipStillWorks() {
        registry.missing += listOf("test.REQUEST_ROLE", Settings.ACTION_HOME_SETTINGS)
        show()
        compose.onNode(hasText("Set as default home") and androidx.compose.ui.test.hasClickAction()).performClick()
        settle()
        assertEquals(listOf("test.REQUEST_ROLE", Settings.ACTION_HOME_SETTINGS), registry.launched.map { it.action })
        compose.onNodeWithText("Could not open home settings. You can change it later in system settings.").assertIsDisplayed()
        click("Skip")
        assertFavoritesStep()
        assertEquals(0, done)
    }

    @Test
    fun alreadyHeldShowsStatusAndContinueReachesFavorites() {
        role.held = true
        show()
        compose.onNodeWithText("This launcher is your default home.").assertIsDisplayed()
        compose.onNodeWithText("Skip").assertDoesNotExist()
        compose.onNodeWithText("Next").assertDoesNotExist()
        click("Continue")
        assertFavoritesStep()
        assertTrue(registry.launched.isEmpty())
    }

    @Test
    fun tappingAppsTogglesFavoriteAndLabelMark() {
        show()
        click("Skip")
        compose.onNodeWithText("0 of 24 selected").assertIsDisplayed()
        click("App a")
        awaitFavorites(1)
        assertEquals(listOf(key("a")), favorites())
        assertRowState("App a", ToggleableState.On)
        compose.onNodeWithText("✓ App a").assertDoesNotExist()
        compose.onNodeWithText("1 of 24 selected").assertIsDisplayed()
        click("App a")
        awaitFavorites(0)
        assertEquals(emptyList<AppKey>(), favorites())
        compose.onNodeWithText("App a").assertIsDisplayed()
        assertRowState("App a", ToggleableState.Off)
        compose.onNodeWithText("✓ App a").assertDoesNotExist()
    }

    @Test
    fun twentyFifthFavoriteIsRejectedWithLimitMessage() {
        val apps = (1..25).map { app("n%02d".format(it)) }
        show(apps) { screen -> Box(Modifier.requiredSize(width = 360.dp, height = 3600.dp)) { screen() } }
        click("Skip")
        apps.take(24).forEachIndexed { i, a ->
            click(a.label)
            awaitFavorites(i + 1)
        }
        click("App n25")
        awaitText("You can pick up to 24 favorites.")
        assertEquals((1..24).map { key("n%02d".format(it)) }, favorites())
        compose.onNodeWithText("You can pick up to 24 favorites.").assertExists()
        compose.onNodeWithText("App n25").assertExists()
    }

    @Test
    fun manyAppsShowDotsAndNoTextPagingControls() {
        val apps = (1..60).map { app("n%02d".format(it)) }
        show(apps)
        click("Skip")
        assertTrue(compose.hasPageDots())
        assertEquals(0, compose.pageDotsPosition().first)
        compose.onNodeWithText("Previous").assertDoesNotExist()
        compose.onNodeWithText("Next").assertDoesNotExist()
        assertFalse(exists(" / "))
        // Every app is reachable by swiping up through the pages.
        val seen = mutableSetOf<String>()
        repeat(60) {
            apps.filter { exists(it.label) }.forEach { seen += it.label }
            swipeUpOnPages()
        }
        apps.filter { exists(it.label) }.forEach { seen += it.label }
        assertEquals(apps.map { it.label }.toSet(), seen)
    }

    @Test
    fun twentyFourFavoritesCanBePickedAcrossPagesAndTheTwentyFifthIsRefused() {
        val apps = (1..30).map { app("n%02d".format(it)) }
        show(apps)
        click("Skip")
        var picked = 0
        var guard = 0
        while (picked < 24 && guard++ < 60) {
            apps.filter { exists(it.label) }.forEach {
                if (picked < 24) {
                    click(it.label)
                    picked++
                    awaitFavorites(picked)
                }
            }
            if (picked < 24) swipeUpOnPages()
        }
        assertEquals(24, favorites().size)
        // Turn pages until a not yet picked app is shown, then try it.
        // The label no longer carries the mark, so tell picked from not picked through the saved favorites.
        guard = 0
        fun notPickedShown() = apps.filter { exists(it.label) && it.key !in favorites() }
        while (notPickedShown().isEmpty() && guard++ < 60) swipeUpOnPages()
        val next = notPickedShown().first()
        click(next.label)
        awaitText("You can pick up to 24 favorites.")
        assertEquals(24, favorites().size)
        compose.onNodeWithText("You can pick up to 24 favorites.").assertExists()
    }

    @Test
    fun backActionOnFavoritesReturnsToRoleStepWithoutDone() {
        show()
        click("Skip")
        assertFavoritesStep()
        click("Back")
        compose.onNodeWithText("Pick favorites").assertDoesNotExist()
        compose.onNode(hasText("Set as default home") and androidx.compose.ui.test.hasClickAction()).assertIsDisplayed()
        assertEquals(0, done)
    }

    @Test
    fun firstTimeSetupGesturesRefreshOnDoubleTapAndIgnoreSideSwipes() {
        val ran = mutableListOf<LauncherAction>()
        val runner = LauncherActionRunner { ran += it }
        val apps = (1..60).map { app("n%02d".format(it)) }
        show(apps) { screen ->
            ProvideLauncherGestures(firstRunGestureActions(runner)) {
                Box(Modifier.fillMaxSize().launcherGestures()) { screen() }
            }
        }
        click("Skip")
        assertFavoritesStep()
        assertEquals(0, compose.pageDotsPosition().first)
        // Empty space: the right edge of the title row (rows now start right below the title and status).
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            doubleClick(androidx.compose.ui.geometry.Offset(width * 0.95f, 30.dp.toPx()))
        }
        settle()
        assertEquals(listOf<LauncherAction>(LauncherAction.RefreshScreen), ran)
        compose.onNodeWithTag("pagedScreen").performTouchInput { swipeRight() }
        settle()
        compose.onNodeWithTag("pagedScreen").performTouchInput { swipeLeft() }
        settle()
        assertEquals(listOf<LauncherAction>(LauncherAction.RefreshScreen), ran)
        assertFavoritesStep()
        assertEquals(0, compose.pageDotsPosition().first)
    }

    @Test
    fun everyTextSizeKeepsDoneBackAndSkipDisplayed() {
        val apps = (1..20).map { app("n%02d".format(it)) }
        var size by mutableStateOf(TextSize.S)
        compose.setContent {
            EInkTheme(textSize = size) {
                key(size) { FirstRunScreen(repository, apps, onDone = { done++ }, homeRole = role) }
            }
        }
        settle()
        TextSize.entries.forEach {
            size = it
            settle()
            compose.onNodeWithText("Skip").assertIsDisplayed()
            click("Skip")
            compose.onNodeWithText("Done").assertIsDisplayed()
            compose.onNodeWithText("Back").assertIsDisplayed()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun favoritesPickerTextEndsClearOfThePageDotsOnEveryPageAtEveryTextSize() {
        val apps = (1..40).map { app("n%02d".format(it) + "W".repeat(60)) }
        var size by mutableStateOf(TextSize.S)
        compose.setContent {
            EInkTheme(textSize = size) {
                key(size) { FirstRunScreen(repository, apps, onDone = { done++ }, homeRole = role) }
            }
        }
        settle()
        TextSize.entries.forEach {
            size = it
            settle()
            click("Skip")
            assertFavoritesStep()
            assertTrue("$it: the picker shows page dots", compose.hasPageDots())
            val pages = compose.pageDotsPosition().second
            assertTrue("$it: at least two pages, not $pages", pages >= 2)
            repeat(pages) {
                compose.assertTextClearsPageDots()
                compose.tapPageDots(::settle)
            }
        }
    }

    /** Asserts every label is laid out whole (no ellipsis, no clipped lines) and inside the root bounds. */
    private fun assertActionsFit(vararg labels: String) {
        labels.forEach { label ->
            compose.waitUntil(5000) { compose.onAllNodes(hasText(label) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasClickAction()), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val node = compose.onAllNodes(hasText(label) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasClickAction()), useUnmergedTree = true).fetchSemanticsNodes().first()
            val getter = node.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)
            // Every action exposes its text layout, so each is checked for cut-off text and bounds.
            assertTrue("$label must expose its text layout", getter != null)
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            assertTrue("$label exposes a text layout", getter!!.action?.invoke(results) == true)
            val layout = results.first()
            // hasVisualOverflow is true for every node under Robolectric, so judge by the real signals.
            val ellipsized = (0 until layout.lineCount).any { layout.isLineEllipsized(it) }
            val tooWide = (0 until layout.lineCount).any { layout.getLineRight(it) > layout.size.width + 0.5f }
            val tooShort = layout.size.height < layout.multiParagraph.height
            assertFalse("$label is cut: ellipsized=$ellipsized tooWide=$tooWide tooShort=$tooShort exceedMax=${layout.multiParagraph.didExceedMaxLines}", ellipsized || tooWide || tooShort || layout.multiParagraph.didExceedMaxLines)
            val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
            val bounds = node.boundsInRoot
            assertTrue("$label $bounds lies within $root", bounds.left >= root.left && bounds.top >= root.top && bounds.right <= root.right && bounds.bottom <= root.bottom)
        }
    }

    @Test
    fun everyTextSizeFitsEveryActionLabelWithoutCuttingOff() {
        val apps = (1..20).map { app("n%02d".format(it)) }
        var size by mutableStateOf(TextSize.S)
        registry.resultCode = Activity.RESULT_CANCELED
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
            }) {
                EInkTheme(textSize = size) {
                    key(size) { FirstRunScreen(repository, apps, onDone = { done++ }, homeRole = role) }
                }
            }
        }
        settle()
        TextSize.entries.forEach {
            role.held = false
            size = it
            settle()
            // Default outcome.
            assertActionsFit("Set as default home", "Skip")
            // Denied outcome.
            compose.onNode(hasText("Set as default home") and androidx.compose.ui.test.hasClickAction()).performClick()
            settle()
            assertActionsFit("Open home settings", "Skip")
            // Favorites step.
            click("Skip")
            assertActionsFit("Back", "Done")
            click("Back")
            // Held outcome.
            role.held = true
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            settle()
            assertActionsFit("Continue")
        }
    }

    @Test
    fun quickSecondTapOnAnAppTogglesItBackOff() {
        show()
        click("Skip")
        // Two taps before the first write recomposes the row: the second must act on the saved state.
        compose.onNodeWithText("App a").performClick()
        compose.onNodeWithText("App a").performClick()
        val deadline = System.currentTimeMillis() + 5000
        var seenAdd = false
        while (System.currentTimeMillis() < deadline) {
            settle()
            val now = favorites()
            if (now.isNotEmpty()) seenAdd = true
            if (seenAdd && now.isEmpty()) break
            Thread.sleep(20)
        }
        settle()
        assertEquals(emptyList<AppKey>(), favorites())
        compose.onNodeWithText("App a").assertExists()
        // Toggling still works after the race (lock released, row recomposed).
        click("App a")
        awaitFavorites(1)
        assertEquals(listOf(key("a")), favorites())
        assertRowState("App a", ToggleableState.On)
        compose.onNodeWithText("\u2713 App a").assertDoesNotExist()
    }

    @Test
    fun smallBoxPagesWithoutScrolling() {
        val apps = (1..20).map { app("n%02d".format(it)) }
        show(apps) { screen -> Box(Modifier.size(width = 360.dp, height = 300.dp)) { screen() } }
        click("Skip")
        compose.onNodeWithText("App n01").assertIsDisplayed()
        compose.onNodeWithText("App n20").assertDoesNotExist()
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes().isEmpty())
        swipeUpOnPages()
        compose.onNodeWithText("App n01").assertDoesNotExist()
        swipeDownOnPages()
        compose.onNodeWithText("App n01").assertIsDisplayed()
        compose.tapPageDots(::settle)
        compose.onNodeWithText("App n01").assertDoesNotExist()
    }

    @Test
    fun emptyAppsShowsMessageAndDoneCallsOnDone() {
        show(emptyList())
        click("Skip")
        compose.onNodeWithText("No apps to pick.").assertIsDisplayed()
        click("Done")
        assertEquals(1, done)
    }

    @Test
    fun skipThenDoneCallsOnDoneOnce() {
        show()
        click("Skip")
        click("Done")
        assertEquals(1, done)
    }

    @Test
    fun backOnFavoritesReturnsToRoleStepWithoutDone() {
        show()
        click("Skip")
        assertFavoritesStep()
        pressBack()
        compose.onNodeWithText("Pick favorites").assertDoesNotExist()
        compose.onNode(hasText("Set as default home") and androidx.compose.ui.test.hasClickAction()).assertIsDisplayed()
        assertEquals(0, done)
    }

    @Test
    fun smallScreenKeepsDoneReachableOnFavoritesStep() {
        val apps = (1..20).map { app("n%02d".format(it)) }
        show(apps) { screen -> Box(Modifier.requiredSize(width = 360.dp, height = 200.dp)) { screen() } }
        click("Skip")
        compose.onNodeWithText("Done").assertIsDisplayed()
        // No row fits, so there is nothing to page through.
        assertFalse(existsTag(PAGE_DOTS_TAG))
        compose.onNodeWithText("Previous").assertDoesNotExist()
        compose.onNodeWithText("Next").assertDoesNotExist()
        click("Done")
        assertEquals(1, done)
    }

    @Test
    fun smallScreenKeepsSkipReachableOnHomeRoleStep() {
        show { screen -> Box(Modifier.requiredSize(width = 360.dp, height = 200.dp)) { screen() } }
        compose.onNodeWithText("Skip").assertIsDisplayed()
    }

    @Test
    fun lastPageIsNotBlankWhenRowsDivideAppCount() {
        val apps = (1..20).map { app("n%02d".format(it)) }
        show(apps) { screen -> Box(Modifier.requiredSize(width = 360.dp, height = 300.dp)) { screen() } }
        click("Skip")
        // 300dp fits 2 rows, so 20 apps fill 10 pages exactly; the last page must not be blank.
        val firstPage = apps.count { compose.onAllNodes(hasText(it.label)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("rows must divide the app count for this test", 0, 20 % firstPage)
        val pages = (20 + firstPage - 1) / firstPage
        val lastStart = (pages - 1) * firstPage
        repeat(pages - 1) { swipeUpOnPages() }
        compose.onNodeWithText(apps[19].label).assertIsDisplayed()
        compose.onNodeWithText(apps[lastStart].label).assertIsDisplayed()
        compose.assertPageDotsShow(pages - 1, pages)
    }

    @Test
    fun roleHeldWhileAwayIsPickedUpOnResume() {
        show()
        click("Skip")
        pressBack()
        compose.onNodeWithText("Make this launcher the screen you see on Home.").assertIsDisplayed()
        // Simulate a denied outcome then a change made in system settings.
        compose.onNode(hasText("Set as default home") and androidx.compose.ui.test.hasClickAction()).performClick()
        settle()
        compose.onNodeWithText("Not set as default home.").assertIsDisplayed()
        role.held = true
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
        compose.onNodeWithText("This launcher is your default home.").assertIsDisplayed()
        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("Next").assertDoesNotExist()
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithTextCount(text: String, count: Int) {
        assertEquals(count, onAllNodes(hasText(text)).fetchSemanticsNodes().size)
    }
}
