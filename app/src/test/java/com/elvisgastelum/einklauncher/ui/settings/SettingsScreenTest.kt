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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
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
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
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
import org.junit.Assert.assertThrows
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
    private var divider = Color.Unspecified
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
                divider = EInkTheme.colors.divider
                PopUpHost {
                    SettingsNavigation(
                        repository = repository,
                        settings = settings,
                        apps = listOf(app("a"), app("b")),
                        onClose = { closed++ },
                        sections = sections,
                    )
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

    private fun current() = runBlocking { repository.settings.first() }

    private fun await(condition: (LauncherSettings) -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        while (!condition(current()) && System.currentTimeMillis() < deadline) Thread.sleep(20)
        settle()
        settle()
    }

    /** A setting row (name and value in one node) that can be tapped. */
    /** The colour [text] is drawn in, read from its text layout. */
    private fun colorOf(text: String): Color {
        val node = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().first()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first().layoutInput.style.color
    }

    private fun row(name: String) = hasText(name) and hasClickAction()

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** Swipes back to the first page, then forward until a node with exactly [text] is on screen. */
    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    private fun inPopUp(label: String) = hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun popUpOption(label: String) = hasClickAction() and inPopUp(label)

    private fun popUpOpen() = compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun assertRowShows(name: String, value: String) {
        reveal(name)
        compose.onNode(hasText(name) and hasText(value)).assertIsDisplayed()
    }

    private fun openPopUp(name: String) {
        reveal(name)
        compose.onNode(row(name)).performClick()
        settle()
        compose.onNodeWithTag(POP_UP_TAG).assertIsDisplayed()
    }

    /** Opens the pop-up of [name], taps [option] and waits until [condition] holds. */
    private fun choose(name: String, option: String, condition: (LauncherSettings) -> Boolean) {
        openPopUp(name)
        compose.onNode(popUpOption(option)).performClick()
        await(condition)
    }

    /** Taps the switch row [name] once and waits until [condition] holds. */
    private fun tap(name: String, condition: (LauncherSettings) -> Boolean) {
        reveal(name)
        compose.onNode(row(name)).performClick()
        await(condition)
    }

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    /** Runs [onPage] on every page from the first to the last. */
    private fun forEachPage(onPage: (Int) -> Unit) {
        compose.toFirstPage(::settle)
        var page = 0
        while (true) {
            onPage(page)
            val (index, count) = compose.pagePosition()
            if (index >= count - 1 || page++ > 20) break
            compose.swipeToNextPage(::settle)
        }
    }

    // Pins the existing caller's behaviour, which the new optional ChoicePopUp parameters must not change.
    @Test
    fun choicePopUpOptionsAreAllDrawnInTheContentColour() {
        show()
        openPopUp("Text size")
        listOf("S", "M", "L", "XL").forEach { option ->
            val node = compose.onNode(inPopUp(option), useUnmergedTree = true).fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            assertEquals(option, content, results.single().layoutInput.style.color)
        }
        compose.onNode(popUpOption("M")).assertIsSelected()
    }

    @Test
    fun textSizeRowOpensAPopUpAndChoosingSavesAndCloses() {
        show()
        assertRowShows("Text size", "M")
        openPopUp("Text size")
        compose.onNode(inPopUp("TEXT SIZE")).assertIsDisplayed()
        listOf("S", "M", "L", "XL").forEach { compose.onNode(popUpOption(it)).assertIsDisplayed() }
        compose.onNode(popUpOption("M")).assertIsSelected()
        compose.onNode(popUpOption("L")).performClick()
        await { it.textSize == TextSize.L }
        assertEquals(TextSize.L, current().textSize)
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertRowShows("Text size", "L")
    }

    @Test
    fun cancelClosesThePopUpWithoutChange() {
        show()
        openPopUp("Text size")
        compose.onNode(popUpOption("Cancel")).performClick()
        settle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertEquals(TextSize.M, current().textSize)
        assertRowShows("Text size", "M")
    }

    @Test
    fun backClosesThePopUpWithoutChangeAndKeepsSettingsOpen() {
        show()
        openPopUp("Text size")
        pressBack()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertEquals(false, closedByHost)
        assertEquals(TextSize.M, current().textSize)
    }

    @Test
    fun themeChoiceSavesAndRecolors() {
        show()
        val lightBackground = background
        val lightContent = content
        assertRowShows("Theme", "Light")
        openPopUp("Theme")
        listOf("Light", "Dark").forEach { compose.onNode(popUpOption(it)).assertIsDisplayed() }
        compose.onNode(popUpOption("Light")).assertIsSelected()
        compose.onNode(popUpOption("Dark")).performClick()
        await { it.theme == ThemeMode.DARK }
        assertRowShows("Theme", "Dark")
        assertNotEquals(lightBackground, background)
        assertNotEquals(lightContent, content)
        choose("Theme", "Light") { it.theme == ThemeMode.LIGHT }
        assertEquals(lightBackground, background)
    }

    @Test
    fun typefaceChoiceListsAllFourAndSaves() {
        show()
        assertRowShows("Typeface", "Inter")
        openPopUp("Typeface")
        listOf("Inter", "Public Sans", "Atkinson Hyperlegible", "System").forEach {
            compose.onNode(popUpOption(it)).assertIsDisplayed()
        }
        compose.onNode(popUpOption("Public Sans")).performClick()
        await { it.typeface == LauncherTypeface.PUBLIC_SANS }
        assertRowShows("Typeface", "Public Sans")
        choose("Typeface", "Atkinson Hyperlegible") { it.typeface == LauncherTypeface.ATKINSON_HYPERLEGIBLE }
        choose("Typeface", "System") { it.typeface == LauncherTypeface.SYSTEM }
        assertRowShows("Typeface", "System")
    }

    @Test
    fun clockChoiceListsThreeAndSaves() {
        show()
        assertRowShows("Clock", "Automatic")
        openPopUp("Clock")
        listOf("Automatic", "12 h", "24 h").forEach { compose.onNode(popUpOption(it)).assertIsDisplayed() }
        compose.onNode(popUpOption("12 h")).performClick()
        await { it.clockFormat == ClockFormat.H12 }
        assertRowShows("Clock", "12 h")
        choose("Clock", "24 h") { it.clockFormat == ClockFormat.H24 }
        choose("Clock", "Automatic") { it.clockFormat == ClockFormat.AUTOMATIC }
        assertEquals(ClockFormat.AUTOMATIC, current().clockFormat)
    }

    @Test
    fun dateSwitchesWithOneTapAndOpensNoPopUp() {
        show()
        assertRowShows("Date", "On")
        tap("Date") { !it.showDate }
        assertEquals(false, popUpOpen())
        assertRowShows("Date", "Off")
        tap("Date") { it.showDate }
    }

    @Test
    fun invertTapZonesRowIsGone() {
        show()
        forEachPage { page ->
            assertEquals("Invert tap zones on settings page $page", false, exists("Invert tap zones"))
        }
    }

    @Test
    fun refreshFlashSwitchesWithOneTapAndOpensNoPopUp() {
        show()
        assertRowShows("Refresh flash", "Off")
        tap("Refresh flash") { it.refreshFlash }
        assertEquals(false, popUpOpen())
        assertRowShows("Refresh flash", "On")
        tap("Refresh flash") { !it.refreshFlash }
    }

    @Test
    fun textSizeSurvivesRestart() {
        show()
        choose("Text size", "L") { it.textSize == TextSize.L }
        runBlocking { job.cancelAndJoin() }
        val restarted = newRepository(extraJob)
        assertEquals(TextSize.L, runBlocking { restarted.settings.first() }.textSize)
    }

    private fun minus() = compose.onNode(hasText("\u2212") and hasClickAction())

    private fun plus() = compose.onNode(hasText("+") and hasClickAction())

    @Test
    fun stepperLowersFromThemeDefaultAndPersists() {
        show()
        reveal("Flash every")
        compose.onNodeWithText("10 page turns (default)").assertIsDisplayed()
        minus().performClick()
        await { it.flashEveryNFlipsOverride == 9 }
        assertEquals(9, current().flashEveryNFlips)
        compose.onNodeWithText("9 page turns").assertIsDisplayed()
        plus().performClick()
        await { it.flashEveryNFlipsOverride == 10 }
        compose.onNodeWithText("10 page turns").assertIsDisplayed()
    }

    @Test
    fun stepperReadsOnePageTurnAtOne() {
        runBlocking { repository.setFlashEveryNFlips(1) }
        show()
        await { it.flashEveryNFlipsOverride == 1 }
        reveal("Flash every")
        compose.onNodeWithText("1 page turn").assertIsDisplayed()
    }

    @Test
    fun stepperClampsAtOneAndAtOneHundred() {
        runBlocking { repository.setFlashEveryNFlips(1) }
        show()
        await { it.flashEveryNFlipsOverride == 1 }
        reveal("Flash every")
        minus().performClick()
        settle()
        // "+" lands on 2 only if the minus write ran and clamped (setFlashEveryNFlips(0) would throw).
        plus().performClick()
        await { it.flashEveryNFlipsOverride == 2 }
        assertEquals(2, current().flashEveryNFlipsOverride)

        runBlocking { repository.setFlashEveryNFlips(100) }
        await { it.flashEveryNFlipsOverride == 100 }
        plus().performClick()
        settle()
        minus().performClick()
        await { it.flashEveryNFlipsOverride == 99 }
        assertEquals(99, current().flashEveryNFlipsOverride)
    }

    @Test
    fun stepperButtonsSitOnOneLineAroundTheValueAndAreAsWideAsTheirText() {
        show()
        reveal("Flash every")
        val minus = minus().fetchSemanticsNode().boundsInRoot
        val value = compose.onNodeWithText("10 page turns (default)").fetchSemanticsNode().boundsInRoot
        val plus = plus().fetchSemanticsNode().boundsInRoot
        assertTrue("minus, value, plus run left to right", minus.right <= value.left + 1f && value.right <= plus.left + 1f)
        listOf(value.center.y, plus.center.y).forEach {
            assertTrue("centres share a line: ${minus.center.y} vs $it", kotlin.math.abs(minus.center.y - it) <= 3f)
        }
        val density = compose.density.density
        listOf(minus, plus).forEach {
            assertTrue("button is at least 48 dp wide: ${it.width / density}", it.width / density >= 48f - 0.5f)
            assertTrue("button is narrower than 96 dp: ${it.width / density}", it.width / density < 96f)
        }
    }

    @Test
    fun subScreenRowsNavigateAndBackReturns() {
        show()
        listOf(
            "Favorites order" to FAVORITES_ORDER_SCREEN_TAG,
            "Hidden apps" to HIDDEN_APPS_SCREEN_TAG,
            "About & licences" to ABOUT_SCREEN_TAG,
        ).forEach { (name, tag) ->
            reveal(name)
            compose.onNode(row(name)).performClick()
            settle()
            compose.onNodeWithTag(tag).assertIsDisplayed()
            pressBack()
            compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()

            reveal(name)
            compose.onNode(row(name)).performClick()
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
        compose.onNode(row("About & licences")).performClick()
        settle()
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        // The screen's title is "About"; "About & licences" is only the settings row's name.
        compose.onNodeWithText("About").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("About & licences").assertIsDisplayed()
    }

    @Test
    fun backOnMainIsLeftToTheHostAndOnSubScreenReturnsToMain() {
        show()
        reveal("Hidden apps")
        compose.onNode(row("Hidden apps")).performClick()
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
        assertFalse("n / N indicator on $context", compose.onAllNodes(hasText(" / ", substring = true)).fetchSemanticsNodes().isNotEmpty())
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
        compose.onNode(row("Theme")).assertHeightIsAtLeast(48.dp)
        compose.onNode(row("Text size")).assertHeightIsAtLeast(48.dp)
        reveal("Flash every")
        minus().assertHeightIsAtLeast(48.dp)
        plus().assertHeightIsAtLeast(48.dp)
        reveal("Hidden apps")
        compose.onNode(row("Hidden apps")).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun longPressNoteIsGreyNotTappableAndAfterTheGestures() {
        show()
        val note = "Long-press \u00b7 Settings \u00b7 always"
        reveal(note)
        compose.onNodeWithText(note).assertIsDisplayed().assertHasNoClickAction()
        assertEquals(divider, colorOf(note))
        val notePage = compose.pagePosition().first
        reveal("Swipe right to left")
        val gesturePage = compose.pagePosition().first
        assertTrue("the note is on the last gesture's page or later", notePage >= gesturePage)
        if (notePage == gesturePage) {
            val gesture = compose.onNodeWithText("Swipe right to left").fetchSemanticsNode().boundsInRoot.top
            assertTrue(gesture < compose.onNodeWithText(note).fetchSemanticsNode().boundsInRoot.top)
        }
        reveal("Theme")
        assertEquals(content, colorOf("Light"))
    }

    @Test
    fun notificationRowsAreRenamed() {
        show()
        reveal("Count on home")
        assertTrue(exists("Count on home"))
        reveal("Badges on favorites")
        assertTrue(exists("Badges on favorites"))
        forEachPage { page ->
            assertFalse("Notification count on page $page", exists("Notification count"))
            assertFalse("Notification badges on page $page", exists("Notification badges"))
        }
    }

    @Test
    fun everyHeaderAppearsOnceAndItsFirstRowSharesItsPage() {
        show()
        val firstRows = mapOf(
            "DISPLAY" to "Text size",
            "HOME" to "Layout",
            "GESTURES" to "Double tap",
            "NOTIFICATIONS" to "Notification access",
            "LAN SHARING" to "LAN sharing",
            "MORE" to "Favorites order",
        )
        val seen = mutableMapOf<String, Int>()
        forEachPage { page ->
            firstRows.forEach { (header, first) ->
                if (exists(header)) {
                    seen[header] = (seen[header] ?: 0) + 1
                    assertTrue("$header on page $page is followed by $first", exists(first))
                }
            }
        }
        firstRows.keys.forEach { assertEquals("$it appears once", 1, seen[it]) }
    }

    @Test
    fun choiceRowRejectsBadOptionsAndCurrent() {
        assertThrows(IllegalArgumentException::class.java) { SettingRow.Choice("X", emptyList(), 0) { } }
        assertThrows(IllegalArgumentException::class.java) {
            SettingRow.Choice("X", List(7) { "o$it" }, 0) { }
        }
        assertThrows(IllegalArgumentException::class.java) { SettingRow.Choice("X", listOf("a", "b"), 2) { } }
        SettingRow.Choice("X", List(6) { "o$it" }, 5) { }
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

        compose.onNode(row("Fake row")).performClick()
        settle()
        compose.onNodeWithText("Fake sub-page").assertIsDisplayed()
        assertEquals(false, exists("Settings"))
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertDoesNotExist()

        compose.onNodeWithText("Back").performClick()
        settle()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        reveal("Fake row")
        compose.onNodeWithText("Fake row").assertIsDisplayed()

        compose.onNode(row("Fake row")).performClick()
        settle()
        compose.onNodeWithText("Fake sub-page").assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        assertEquals(false, closedByHost)
    }

    @Test
    fun defaultSectionsKeepRowOrder() {
        val names = mutableListOf<String>()
        val rows = mutableListOf<SettingRow>()
        compose.setContent {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val sectionScope = SettingsSectionScope(repository, LauncherSettings(), scope) { }
            defaultSettingsSections.forEach { section ->
                section.rows(sectionScope).forEach {
                    rows += it
                    names += when (it) {
                        is SettingRow.Item -> it.name
                        is SettingRow.Choice -> it.name
                        is SettingRow.Stepper -> it.name
                        is SettingRow.Note -> it.text
                    }
                }
            }
        }
        compose.waitForIdle()
        val expected = listOf(
            "Text size", "Theme", "Typeface", "Clock", "Date", "Refresh flash", "Flash every", "Layout", "Home button", "Footer note",
            "Tasks on home", "Double tap", "Swipe left to right", "Swipe right to left", "Long-press \u00b7 Settings \u00b7 always",
            "Notification access", "Count on home", "Badges on favorites",
            "LAN sharing", "Name", "All files access",
            "Favorites order", "Hidden apps", "About & licences",
        )
        assertEquals(expected, names)
        listOf("Text size", "Theme", "Typeface", "Clock", "Layout").forEach { name ->
            assertTrue("$name is a choice", rows[names.indexOf(name)] is SettingRow.Choice)
        }
        assertTrue(rows[names.indexOf("Flash every")] is SettingRow.Stepper)
        assertTrue(rows[names.indexOf("Long-press \u00b7 Settings \u00b7 always")] is SettingRow.Note)
        assertEquals(
            listOf("Display", "Home", "Home", "Gestures", "Notifications", "LAN sharing", "More"),
            defaultSettingsSections.map { it.header },
        )
    }
}
