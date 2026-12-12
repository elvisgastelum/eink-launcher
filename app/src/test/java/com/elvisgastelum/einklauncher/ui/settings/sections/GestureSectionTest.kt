package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.HapticFeedback
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class GestureSectionTest {
    private var divider = Color.Unspecified
    private var content = Color.Unspecified

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        compose.setContent {
            BackHandler { }
            val settings by repository.settings.collectAsState(LauncherSettings())
            EInkTheme {
                divider = EInkTheme.colors.divider
                content = EInkTheme.colors.content
                PopUpHost {
                    SettingsNavigation(repository = repository, settings = settings, apps = emptyList(), onClose = { })
                }
            }
        }
        settle()
        openRow("Gestures")
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** The colour [text] is drawn in, read from its text layout. */
    private fun colorOf(text: String): Color {
        val node = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().first()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first().layoutInput.style.color
    }

    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    private fun openRow(text: String) {
        reveal(text)
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()
        settle()
    }

    private fun assertReadOnlyGrey(text: String) {
        val node = compose.onAllNodes(hasText(text)).onFirst()
        node.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        node.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
        compose.onAllNodes(hasText(text) and hasAnyAncestor(hasClickAction())).assertCountEquals(0)
        assertEquals("$text is grey", divider, colorOf(text))
    }

    @Test
    fun gesturesListsTheFixedMapAsReadOnlyRows() {
        FIXED_MAP_ROWS.forEach { text ->
            reveal(text)
            assertTrue("missing row $text", exists(text))
            assertReadOnlyGrey(text)
        }
    }

    @Test
    fun onlyHapticFeedbackIsTappableAndNoHomeButtonRow() {
        reveal("Haptic feedback")
        compose.onAllNodes(hasText("Haptic feedback") and hasClickAction()).assertCountEquals(1)
        // Check every page as it is reached, so a stray row on any page fails.
        FIXED_MAP_ROWS.forEach { row ->
            reveal(row)
            assertNoChoiceRows()
        }
    }

    @Test
    fun hapticFeedbackRowShowsLightByDefaultAboveTheMap() {
        reveal("Haptic feedback")
        assertTrue(shows("Haptic feedback", "Light"))
        compose.onNode(hasText("Haptic feedback")).assertIsDisplayed()
        compose.onNode(hasText(FIXED_MAP_ROWS.first())).assertIsDisplayed()
        val rowTop = compose.onNode(hasText("Haptic feedback")).getBoundsInRoot().top
        val firstMapTop = compose.onNode(hasText(FIXED_MAP_ROWS.first())).getBoundsInRoot().top
        assertTrue("Haptic feedback is not above the map", rowTop < firstMapTop)
    }

    @Test
    fun hapticFeedbackOpensAPopUpWithOffLightStrong() {
        openHapticPopUp()
        val labels = listOf("Off", "Light", "Strong")
        val tops = labels.map { compose.onNode(popUpOption(it)).assertIsDisplayed().getBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        assertEquals(labels.size, tops.toSet().size)
        compose.onNode(popUpOption("Light")).assertIsSelected()
    }

    @Test
    fun choosingStrongStoresItClosesThePopUpAndUpdatesTheRow() {
        openHapticPopUp()
        compose.onNode(popUpOption("Strong")).performClick()
        settle()
        waitFor { stored().hapticFeedback == HapticFeedback.STRONG }
        waitFor { compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isEmpty() }
        waitFor { reveal("Haptic feedback"); shows("Haptic feedback", "Strong") }
    }

    @Test
    fun choosingOffStoresIt() {
        openHapticPopUp()
        compose.onNode(popUpOption("Off")).performClick()
        settle()
        waitFor { stored().hapticFeedback == HapticFeedback.OFF }
        waitFor { compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isEmpty() }
        waitFor { reveal("Haptic feedback"); shows("Haptic feedback", "Off") }
    }

    @Test
    fun aStoredChoiceShowsOnTheRow() {
        runBlocking { repository.setHapticFeedback(HapticFeedback.OFF) }
        waitFor { reveal("Haptic feedback"); shows("Haptic feedback", "Off") }
    }

    private fun popUpOption(label: String) =
        hasClickAction() and hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun openHapticPopUp() {
        reveal("Haptic feedback")
        click("Haptic feedback")
        compose.onNodeWithTag(POP_UP_TAG).assertIsDisplayed()
    }

    private fun shows(name: String, value: String) =
        compose.onAllNodes(hasText(name) and hasText(value)).fetchSemanticsNodes().isNotEmpty()

    private fun click(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()
        settle()
    }

    private fun waitFor(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
            settle()
        }
        assertTrue("expected state not reached within 5s", condition())
    }

    private fun stored() = runBlocking { repository.settings.first() }

    private fun assertNoChoiceRows() {
        listOf("Double tap", "Swipe left to right", "Swipe right to left", "Home button", "Long-press \u00b7 Settings \u00b7 always")
            .forEach { text ->
                assertFalse("unexpected row $text", compose.onAllNodes(hasText(text, substring = false)).fetchSemanticsNodes().isNotEmpty())
            }
        FIXED_MAP_ROWS.forEach { text ->
            assertFalse("$text is clickable", compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty())
        }
    }
}

private val FIXED_MAP_ROWS = listOf(
    "Home \u00b7 Swipe up / down \u00b7 Next / previous favorites page",
    "Home \u00b7 Swipe right to left \u00b7 App list",
    "Home \u00b7 Swipe left to right \u00b7 Tasks",
    "Home \u00b7 Double tap \u00b7 Refresh the screen",
    "Home \u00b7 Long-press \u00b7 Settings",
    "Home \u00b7 Bottom-right button \u00b7 App list",
    "App list \u00b7 Swipe up / down \u00b7 Pages (A-Z index on the side)",
    "App list \u00b7 Swipe down on page 1 \u00b7 Search, keyboard up",
    "App list \u00b7 Swipe left to right \u00b7 Home",
    "App list \u00b7 Double tap \u00b7 Refresh the screen",
    "App list \u00b7 Long-press \u00b7 Settings",
    "Tasks and Completed \u00b7 Swipe up / down \u00b7 Pages",
    "Tasks and Completed \u00b7 Swipe right to left \u00b7 Home",
    "Tasks and Completed \u00b7 Double tap \u00b7 Refresh the screen",
    "Tasks and Completed \u00b7 Long-press \u00b7 Settings",
    "Tasks and Completed \u00b7 Swipe left to right \u00b7 Back",
    "Tasks \u00b7 Swipe down on page 1 \u00b7 Add a task, keyboard up",
    "Settings, LAN, About and other pages \u00b7 Swipe up / down \u00b7 Pages",
    "Settings, LAN, About and other pages \u00b7 Back \u00b7 Android's Back",
    "Settings, LAN, About and other pages \u00b7 Swipe left to right \u00b7 Back",
    "Settings, LAN, About and other pages \u00b7 Double tap \u00b7 Refresh the screen",
    "Settings, LAN, About and other pages \u00b7 Long-press \u00b7 Settings",
    "Long-press means on empty space; favorites, apps and tasks keep their own menus.",
    "Long-press on a Settings page opens the Settings section list.",
)
