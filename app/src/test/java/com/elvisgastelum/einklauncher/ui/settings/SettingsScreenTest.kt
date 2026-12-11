package com.elvisgastelum.einklauncher.ui.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.settings.about.ABOUT_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.favorites.FAVORITES_ORDER_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.hidden.HIDDEN_APPS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingRow
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSection
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSectionScope
import com.elvisgastelum.einklauncher.ui.settings.sections.defaultSettingsSections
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
import org.junit.Assert.assertNotEquals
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
class SettingsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private val extraJob = Job()
    private lateinit var repository: SettingsRepository
    private var background = Color.Unspecified
    private var content = Color.Unspecified
    private var closed = 0
    private var closedByHost = false

    private fun newRepository(scopeJob: Job) = SettingsRepository(
        SettingsDataStore.create(CoroutineScope(Dispatchers.IO + scopeJob), File(tmp.root, "settings.preferences_pb")),
    )

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = newRepository(job)
    }

    @After
    fun tearDown() {
        runBlocking {
            job.cancelAndJoin()
            extraJob.cancelAndJoin()
        }
    }

    private fun app(name: String) =
        AppEntry(AppKey("com.example.$name/.Main", 0), label = "App $name", isSystemApp = false, isHidden = false)

    private fun show(sections: List<SettingsSection> = defaultSettingsSections) {
        compose.setContent {
            // Mirrors LauncherNavHost: the host's handler is composed before settings, so it only
            // fires when SettingsNavigation leaves Back alone.
            BackHandler { closedByHost = true }
            val settings by repository.settings.collectAsState(LauncherSettings())
            EInkTheme(theme = settings.theme, typeface = settings.typeface, textSize = settings.textSize) {
                background = EInkTheme.colors.background
                content = EInkTheme.colors.content
                SettingsNavigation(
                    repository = repository,
                    settings = settings,
                    apps = listOf(app("a"), app("b")),
                    onClose = { closed++ },
                    sections = sections,
                )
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

    private fun current() = runBlocking { repository.settings.first() }

    private fun await(condition: (LauncherSettings) -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        while (!condition(current()) && System.currentTimeMillis() < deadline) Thread.sleep(20)
        settle()
        settle()
    }

    private fun clickable(text: String) = hasText(text, substring = true) and hasClickAction()

    private fun exists(text: String) =
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun existsClickable(text: String) =
        compose.onAllNodes(clickable(text)).fetchSemanticsNodes().isNotEmpty()

    /** Swipes back to the first page, then forward until a node containing [text] is on screen. */
    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    /** Taps the row whose text starts with [prefix] and waits until [condition] holds. */
    private fun tap(prefix: String, condition: (LauncherSettings) -> Boolean) {
        reveal(prefix)
        compose.onNode(clickable(prefix)).performClick()
        await(condition)
    }

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    @Test
    fun textSizeCyclesAndPersists() {
        show()
        reveal("Text size: M")
        compose.onNodeWithText("Text size: M").assertIsDisplayed()
        tap("Text size: M") { it.textSize == TextSize.L }
        assertEquals(TextSize.L, current().textSize)
        compose.onNodeWithText("Text size: L").assertIsDisplayed()
        tap("Text size: L") { it.textSize == TextSize.XL }
        tap("Text size: XL") { it.textSize == TextSize.S }
        tap("Text size: S") { it.textSize == TextSize.M }
        assertEquals(TextSize.M, current().textSize)
    }

    @Test
    fun themeCyclesAndRecolors() {
        show()
        val lightBackground = background
        val lightContent = content
        reveal("Theme: Light")
        compose.onNodeWithText("Theme: Light").assertIsDisplayed()
        tap("Theme: Light") { it.theme == ThemeMode.DARK }
        compose.onNodeWithText("Theme: Dark").assertIsDisplayed()
        assertNotEquals(lightBackground, background)
        assertNotEquals(lightContent, content)
        tap("Theme: Dark") { it.theme == ThemeMode.LIGHT }
        assertEquals(lightBackground, background)
    }

    @Test
    fun typefaceWalksAllFour() {
        show()
        compose.onNodeWithText("Typeface: Inter").assertIsDisplayed()
        tap("Typeface: Inter") { it.typeface == LauncherTypeface.PUBLIC_SANS }
        compose.onNodeWithText("Typeface: Public Sans").assertIsDisplayed()
        tap("Typeface: Public Sans") { it.typeface == LauncherTypeface.ATKINSON_HYPERLEGIBLE }
        compose.onNodeWithText("Typeface: Atkinson Hyperlegible").assertIsDisplayed()
        tap("Typeface: Atkinson") { it.typeface == LauncherTypeface.SYSTEM }
        compose.onNodeWithText("Typeface: System").assertIsDisplayed()
        tap("Typeface: System") { it.typeface == LauncherTypeface.INTER }
    }

    @Test
    fun clockWalksAutomaticTwelveTwentyFour() {
        show()
        reveal("Clock: Automatic")
        compose.onNodeWithText("Clock: Automatic").assertIsDisplayed()
        tap("Clock: Automatic") { it.clockFormat == ClockFormat.H12 }
        compose.onNodeWithText("Clock: 12 h").assertIsDisplayed()
        tap("Clock: 12 h") { it.clockFormat == ClockFormat.H24 }
        compose.onNodeWithText("Clock: 24 h").assertIsDisplayed()
        tap("Clock: 24 h") { it.clockFormat == ClockFormat.AUTOMATIC }
        assertEquals(ClockFormat.AUTOMATIC, current().clockFormat)
    }

    @Test
    fun dateTogglesAndPersists() {
        show()
        reveal("Date: On")
        compose.onNodeWithText("Date: On").assertIsDisplayed()
        tap("Date: On") { !it.showDate }
        compose.onNodeWithText("Date: Off").assertIsDisplayed()
        tap("Date: Off") { it.showDate }
    }

    @Test
    fun invertTapZonesRowIsGone() {
        show()
        // Walk every settings page forward from the first one; the row must be absent on each.
        var page = 0
        while (true) {
            assertEquals("Invert tap zones on settings page $page", false, exists("Invert tap zones"))
            val (index, count) = compose.pagePosition()
            if (index >= count - 1 || page++ > 20) break
            compose.swipeToNextPage(::settle)
        }
    }

    @Test
    fun refreshFlashTogglesAndPersists() {
        show()
        reveal("Refresh flash: Off")
        compose.onNodeWithText("Refresh flash: Off").assertIsDisplayed()
        tap("Refresh flash: Off") { it.refreshFlash }
        compose.onNodeWithText("Refresh flash: On").assertIsDisplayed()
        tap("Refresh flash: On") { !it.refreshFlash }
    }

    @Test
    fun textSizeSurvivesRestart() {
        show()
        tap("Text size: M") { it.textSize == TextSize.L }
        runBlocking { job.cancelAndJoin() }
        val restarted = newRepository(extraJob)
        assertEquals(TextSize.L, runBlocking { restarted.settings.first() }.textSize)
    }

    @Test
    fun stepperLowersFromThemeDefaultAndPersists() {
        show()
        reveal("Flash every N")
        compose.onNodeWithText("Flash every N: 10 (default)").assertIsDisplayed()
        compose.onNode(hasText("-") and hasClickAction()).performClick()
        await { it.flashEveryNFlipsOverride == 9 }
        assertEquals(9, current().flashEveryNFlips)
        compose.onNodeWithText("Flash every N: 9").assertIsDisplayed()
        compose.onNode(hasText("+") and hasClickAction()).performClick()
        await { it.flashEveryNFlipsOverride == 10 }
    }

    @Test
    fun stepperClampsAtOneAndAtOneHundred() {
        runBlocking { repository.setFlashEveryNFlips(1) }
        show()
        await { it.flashEveryNFlipsOverride == 1 }
        reveal("Flash every N")
        compose.onNodeWithText("Flash every N: 1").assertIsDisplayed()
        compose.onNode(hasText("-") and hasClickAction()).performClick()
        settle()
        // "+" lands on 2 only if the "-" write ran and clamped (setFlashEveryNFlips(0) would throw).
        compose.onNode(hasText("+") and hasClickAction()).performClick()
        await { it.flashEveryNFlipsOverride == 2 }
        assertEquals(2, current().flashEveryNFlipsOverride)

        runBlocking { repository.setFlashEveryNFlips(100) }
        await { it.flashEveryNFlipsOverride == 100 }
        compose.onNode(hasText("+") and hasClickAction()).performClick()
        settle()
        compose.onNode(hasText("-") and hasClickAction()).performClick()
        await { it.flashEveryNFlipsOverride == 99 }
        assertEquals(99, current().flashEveryNFlipsOverride)
    }

    @Test
    fun subScreenRowsNavigateAndBackReturns() {
        show()
        listOf(
            "Favorites order" to FAVORITES_ORDER_SCREEN_TAG,
            "Hidden apps" to HIDDEN_APPS_SCREEN_TAG,
            "About & licences" to ABOUT_SCREEN_TAG,
        ).forEach { (row, tag) ->
            reveal(row)
            compose.onNode(clickable(row)).performClick()
            settle()
            compose.onNodeWithTag(tag).assertIsDisplayed()
            pressBack()
            compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()

            reveal(row)
            compose.onNode(clickable(row)).performClick()
            settle()
            compose.onNodeWithTag(tag).assertIsDisplayed()
            compose.onNodeWithText("Back").performClick()
            settle()
            compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        }
    }

    @Test
    fun returningFromSubScreenKeepsThePage() {
        show()
        reveal("About & licences")
        compose.onNode(clickable("About & licences")).performClick()
        settle()
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("About & licences").assertIsDisplayed()
    }

    @Test
    fun backOnMainIsLeftToTheHostAndOnSubScreenReturnsToMain() {
        show()
        reveal("Hidden apps")
        compose.onNode(clickable("Hidden apps")).performClick()
        settle()
        compose.onNodeWithTag(HIDDEN_APPS_SCREEN_TAG).assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertEquals(false, closedByHost)

        pressBack()
        assertEquals(true, closedByHost)
    }

    @Test
    fun closeRowCallsOnClose() {
        show()
        compose.onNodeWithText("Close").performClick()
        settle()
        assertEquals(1, closed)
    }

    private fun assertNoPagingText(context: String) {
        assertFalse("Previous on $context", exists("Previous"))
        assertFalse("Next on $context", exists("Next"))
        assertFalse("n / N indicator on $context", exists(" / "))
    }

    @Test
    fun pagesBySwipeAndDotsWithoutPreviousNextOrIndicator() {
        show()
        val count = compose.pagePosition().second
        assertTrue("the settings need several pages at the default size", count > 1)
        assertEquals(0 to count, compose.pagePosition())

        // Swipe up walks forward through every page, swipe down walks back; no page shows paging text.
        for (page in 0 until count) {
            assertEquals(page to count, compose.pagePosition())
            assertNoPagingText("settings page $page")
            if (page < count - 1) compose.swipeToNextPage(::settle)
        }
        for (page in count - 1 downTo 0) {
            assertEquals(page to count, compose.pagePosition())
            if (page > 0) compose.swipeToPreviousPage(::settle)
        }

        // A dot jumps straight to its page.
        compose.onNodeWithTag("pageDot:1").performClick()
        settle()
        assertEquals(1 to count, compose.pagePosition())
        assertNoPagingText("settings page 1 after a dot tap")
        compose.onNodeWithTag("pageDot:0").performClick()
        settle()
        assertEquals(0 to count, compose.pagePosition())

        compose.onNodeWithText("Close").performClick()
        settle()
        assertEquals(1, closed)
    }

    @Test
    fun rowsAreAtLeastFortyEightDp() {
        show()
        compose.onNodeWithText("Close").assertHeightIsAtLeast(48.dp)
        compose.onNode(clickable("Theme:")).assertHeightIsAtLeast(48.dp)
        compose.onNode(clickable("Text size:")).assertHeightIsAtLeast(48.dp)
        reveal("Flash every N")
        compose.onNode(hasText("-") and hasClickAction()).assertHeightIsAtLeast(48.dp)
        reveal("Hidden apps")
        compose.onNode(clickable("Hidden apps")).assertHeightIsAtLeast(48.dp)
    }

    private val fakeSection = SettingsSection(
        id = "fake",
        rows = { listOf(SettingRow.Item("Fake row") { openSubPage("page") }) },
        subPages = mapOf(
            "page" to {
                Column(modifier) {
                    Text("Fake sub-page")
                    Text("Back", Modifier.clickable { onBack() })
                }
            },
        ),
    )

    @Test
    fun fakeSectionAddsRowsAndOpensItsOwnSubPage() {
        show(defaultSettingsSections + fakeSection)
        reveal("Fake row")
        compose.onNodeWithText("Fake row").assertIsDisplayed()

        compose.onNode(clickable("Fake row")).performClick()
        settle()
        compose.onNodeWithText("Fake sub-page").assertIsDisplayed()
        assertEquals(false, exists("Settings"))
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertDoesNotExist()

        compose.onNodeWithText("Back").performClick()
        settle()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        reveal("Fake row")
        compose.onNodeWithText("Fake row").assertIsDisplayed()

        compose.onNode(clickable("Fake row")).performClick()
        settle()
        compose.onNodeWithText("Fake sub-page").assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertEquals(false, closedByHost)
    }

    @Test
    fun defaultSectionsKeepRowOrder() {
        val labels = mutableListOf<String>()
        compose.setContent {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val sectionScope = SettingsSectionScope(repository, LauncherSettings(), scope) { }
            defaultSettingsSections.forEach { section ->
                section.rows(sectionScope).forEach {
                    labels += when (it) {
                        is SettingRow.Item -> it.label
                        is SettingRow.Stepper -> it.label
                    }
                }
            }
        }
        compose.waitForIdle()
        val expected = listOf(
            "Text size", "Theme", "Typeface", "Clock", "Date", "Refresh flash", "Flash every N", "Layout", "Home button", "Footer note",
            "Double tap", "Swipe left to right", "Swipe right to left",
            "Notification access", "Notification count", "Notification badges",
            "Favorites order", "Hidden apps", "About & licences",
        )
        assertEquals(expected.size, labels.size)
        expected.zip(labels).forEach { (prefix, label) -> assertEquals(true, label.startsWith(prefix)) }
    }
}
