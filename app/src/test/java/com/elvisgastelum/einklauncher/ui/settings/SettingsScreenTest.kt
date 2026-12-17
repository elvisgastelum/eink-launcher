package com.elvisgastelum.einklauncher.ui.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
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
import com.elvisgastelum.einklauncher.ui.paging.shownPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDot
import com.elvisgastelum.einklauncher.ui.settings.about.ABOUT_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.favorites.FAVORITES_ORDER_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.hidden.HIDDEN_APPS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingRow
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSection
import com.elvisgastelum.einklauncher.ui.settings.sections.SettingsSectionScope
import com.elvisgastelum.einklauncher.ui.settings.sections.defaultSettingsSections
import com.elvisgastelum.einklauncher.ui.settleUntil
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
import java.util.concurrent.atomic.AtomicInteger

/** The Gestures section's read-only lines, in order. */
private val GESTURE_LINES = listOf(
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

    /** The settings the screen was last drawn with. */
    private var drawn: LauncherSettings? = null
    private var closed = 0
    private var closedByHost = false

    /** How many writes the store has finished, those that left the value as it was included. */
    private val writes = AtomicInteger()

    private fun newRepository(scopeJob: Job): SettingsRepository {
        val store =
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + scopeJob), File(tmp.root, "settings.preferences_pb"))
        return SettingsRepository(
            object : DataStore<Preferences> by store {
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                    store.updateData(transform).also { writes.incrementAndGet() }
            },
        )
    }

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

    /** Shows settings over [sections]; through [restoration] when given, so a test can recreate it from saved state. */
    private fun show(sections: List<SettingsSection> = defaultSettingsSections, restoration: StateRestorationTester? = null) {
        val content: @Composable () -> Unit = {
            // Mirrors LauncherNavHost: the host's handler is composed before settings, so it only
            // fires when SettingsNavigation leaves Back alone.
            BackHandler { closedByHost = true }
            StoredSettings(repository) { settings ->
                drawn = settings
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
        }
        if (restoration != null) restoration.setContent(content) else compose.setContent(content)
        compose.settleUntilSettingsShow(::settle)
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

    /** Waits until [condition] holds for the stored settings and for the ones on screen. */
    private fun await(condition: (LauncherSettings) -> Boolean) =
        compose.settleUntil("the expected settings are stored and drawn", ::settle) {
            condition(current()) && drawn?.let(condition) == true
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

    /** A row named [name] in the rows area, which leaves out the screen's title. */
    private fun rowInArea(name: String) = hasText(name) and hasAnyAncestor(hasTestTag(SETTINGS_ROWS_TAG))

    /** The main list's sections in order, each with exactly the rows its sub-screen lists, in order. */
    private val sectionRows = linkedMapOf(
        "Display" to listOf("Text size", "Theme", "Typeface", "Clock", "Date", "Refresh flash", "Flash every"),
        "Home" to listOf("Layout", "Home button \u00b7 App list", "Footer note", "Tasks on home"),
        "Gestures" to GESTURE_LINES,
        "Notifications" to listOf("Notification access", "Count on home", "Badges on favorites"),
        "LAN sharing" to listOf("LAN sharing", "Name", "All files access"),
        "More" to listOf("Favorites order", "Hidden apps", "About & licences"),
    )

    /** Every section and row name. */
    private val allNames = (sectionRows.keys + sectionRows.values.flatten()).toSet()

    /** Which of [names] the current screen's rows area shows, over all its pages, top to bottom. */
    private fun rowsInOrder(names: Collection<String> = allNames): List<String> {
        val found = mutableListOf<Triple<Int, Float, String>>()
        forEachPage { page ->
            names.forEach { name ->
                compose.onAllNodes(rowInArea(name)).fetchSemanticsNodes().forEach {
                    found += Triple(page, it.boundsInRoot.top, name)
                }
            }
        }
        return found.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
    }

    /** The sub-screen of [section] is shown, titled [section], with Back and no Close. */
    private fun assertOnSection(section: String) {
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertDoesNotExist()
        compose.onNode(hasText(section) and !hasAnyAncestor(hasTestTag(SETTINGS_ROWS_TAG))).assertIsDisplayed()
        compose.onNode(hasText("Back") and hasClickAction()).assertIsDisplayed()
        assertFalse("Close on the $section sub-screen", exists("Close"))
    }

    /** The main list is shown. */
    private fun assertOnMain() {
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertDoesNotExist()
    }

    /** On the main list, taps the row of [section] and checks its sub-screen is shown. */
    private fun openSection(section: String) {
        assertOnMain()
        reveal(section)
        compose.onNode(row(section)).performClick()
        settle()
        assertOnSection(section)
    }

    /** Shows settings and opens the sub-screen of [section]. */
    private fun showSection(section: String) {
        show()
        openSection(section)
    }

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
        showSection("Display")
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
        showSection("Display")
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
        showSection("Display")
        openPopUp("Text size")
        compose.onNode(popUpOption("Cancel")).performClick()
        settle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertEquals(TextSize.M, current().textSize)
        assertRowShows("Text size", "M")
    }

    @Test
    fun backClosesThePopUpWithoutChangeAndKeepsSettingsOpen() {
        showSection("Display")
        openPopUp("Text size")
        pressBack()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertOnSection("Display")
        assertEquals(false, closedByHost)
        assertEquals(TextSize.M, current().textSize)
    }

    @Test
    fun themeChoiceSavesAndRecolors() {
        showSection("Display")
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
        showSection("Display")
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
        showSection("Display")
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
        showSection("Display")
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
        sectionRows.keys.forEach { section ->
            openSection(section)
            forEachPage { page ->
                assertEquals("Invert tap zones on $section page $page", false, exists("Invert tap zones"))
            }
            pressBack()
        }
    }

    @Test
    fun refreshFlashSwitchesWithOneTapAndOpensNoPopUp() {
        showSection("Display")
        assertRowShows("Refresh flash", "Off")
        tap("Refresh flash") { it.refreshFlash }
        assertEquals(false, popUpOpen())
        assertRowShows("Refresh flash", "On")
        tap("Refresh flash") { !it.refreshFlash }
    }

    @Test
    fun textSizeSurvivesRestart() {
        showSection("Display")
        choose("Text size", "L") { it.textSize == TextSize.L }
        runBlocking { job.cancelAndJoin() }
        val restarted = newRepository(extraJob)
        assertEquals(TextSize.L, runBlocking { restarted.settings.first() }.textSize)
    }

    private fun minus() = compose.onNode(hasText("\u2212") and hasClickAction())

    private fun plus() = compose.onNode(hasText("+") and hasClickAction())

    /** Taps [button] and waits until its write is done, also when the write leaves the value, and the screen, as they were. */
    private fun tapAndAwaitWrite(button: SemanticsNodeInteraction) {
        val before = writes.get()
        button.performClick()
        compose.settleUntil("the tap's write is done", ::settle) { writes.get() > before }
    }

    @Test
    fun stepperLowersFromThemeDefaultAndPersists() {
        showSection("Display")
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
        showSection("Display")
        await { it.flashEveryNFlipsOverride == 1 }
        reveal("Flash every")
        compose.onNodeWithText("1 page turn").assertIsDisplayed()
    }

    @Test
    fun stepperClampsAtOneAndAtOneHundred() {
        runBlocking { repository.setFlashEveryNFlips(1) }
        showSection("Display")
        await { it.flashEveryNFlipsOverride == 1 }
        reveal("Flash every")
        tapAndAwaitWrite(minus())
        // "+" lands on 2 only if the minus write ran and clamped (setFlashEveryNFlips(0) would throw).
        plus().performClick()
        await { it.flashEveryNFlipsOverride == 2 }
        assertEquals(2, current().flashEveryNFlipsOverride)

        runBlocking { repository.setFlashEveryNFlips(100) }
        await { it.flashEveryNFlipsOverride == 100 }
        tapAndAwaitWrite(plus())
        minus().performClick()
        await { it.flashEveryNFlipsOverride == 99 }
        assertEquals(99, current().flashEveryNFlipsOverride)
    }

    @Test
    fun stepperButtonsSitOnOneLineAroundTheValueAndAreAsWideAsTheirText() {
        showSection("Display")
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
    fun mainListShowsTheSixSectionsInOrderAndNoSettingRowOrHeader() {
        show()
        compose.onNodeWithText("Settings").assertIsDisplayed()
        compose.onNode(hasText("Close") and hasClickAction()).assertIsDisplayed()
        assertEquals(sectionRows.keys.toList(), rowsInOrder())
        forEachPage { page ->
            sectionRows.keys.forEach { assertFalse("${it.uppercase()} header on page $page", exists(it.uppercase())) }
        }
    }

    @Test
    fun eachSectionOpensASubScreenWithExactlyItsRows() {
        show()
        sectionRows.forEach { (section, rows) ->
            openSection(section)
            assertEquals("rows of $section", rows, rowsInOrder())
            forEachPage { page ->
                sectionRows.keys.forEach { assertFalse("${it.uppercase()} header on $section page $page", exists(it.uppercase())) }
            }
            pressBack()
        }
    }

    @Test
    fun backFromASubScreenReturnsToTheMainList() {
        show()
        openSection("Display")
        pressBack()
        assertOnMain()
        assertEquals(false, closedByHost)

        openSection("Gestures")
        compose.onNode(hasText("Back") and hasClickAction()).performClick()
        settle()
        assertOnMain()
        assertEquals(0, closed)
        assertEquals(false, closedByHost)
    }

    @Test
    fun aReadOnlyLineIsGreyAndANormalRowIsInTheContentColour() {
        show()
        openSection("Gestures")
        reveal("Home \u00b7 Bottom-right button \u00b7 App list")
        assertEquals(divider, colorOf("Home \u00b7 Bottom-right button \u00b7 App list"))
        pressBack()
        assertOnMain()

        openSection("Home")
        reveal("Layout")
        assertEquals(content, colorOf("Layout"))
    }

    @Test
    fun oneSettingPerSectionStillSavesThroughItsSubScreen() {
        showSection("Display")
        tap("Date") { !it.showDate }
        assertRowShows("Date", "Off")
        pressBack()

        openSection("Home")
        choose("Layout", "Centered") { it.appRowLayout == AppRowLayout.CENTERED }
        assertRowShows("Layout", "Centered")
        pressBack()

        openSection("Notifications")
        tap("Count on home") { !it.showNotificationCount }
        assertRowShows("Count on home", "Off")
    }

    @Test
    fun subScreenRowsNavigateAndBackReturnsToTheirSection() {
        showSection("More")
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
            assertOnSection("More")

            reveal(name)
            compose.onNode(row(name)).performClick()
            settle()
            compose.onNodeWithTag(tag).assertIsDisplayed()
            compose.onNodeWithText("Back").performClick()
            settle()
            assertOnSection("More")
        }
        assertEquals(false, closedByHost)
    }

    @Test
    fun returningFromSubScreenKeepsThePage() {
        showSection("More")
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
        showSection("More")
        reveal("Hidden apps")
        compose.onNode(row("Hidden apps")).performClick()
        settle()
        compose.onNodeWithTag(HIDDEN_APPS_SCREEN_TAG).assertIsDisplayed()
        pressBack()
        assertOnSection("More")
        assertEquals(false, closedByHost)

        pressBack()
        assertOnMain()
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

    /** A section of 30 rows, so its sub-screen needs several pages; its last row opens a sub-page. */
    private val longSection = SettingsSection(
        id = "long",
        header = "Long",
        rows = {
            List(29) { SettingRow.Item("Long row $it") { } } + SettingRow.Item("Long row 29") { openSubPage("page") }
        },
        subPages = mapOf("page" to { Text("Long sub-page", modifier) }),
    )

    @Test
    fun pagesBySwipeAndDotsWithoutPreviousNextOrIndicator() {
        show(defaultSettingsSections + longSection)
        openSection("Long")
        val count = compose.pagePosition().second
        assertTrue("the long section needs several pages", count > 1)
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

        // Tapping a dot opens that dot's page.
        assertEquals((0 until count).toList(), compose.shownPageDots())
        for (page in (count - 1) downTo 0) {
            compose.tapPageDot(page, ::settle)
            assertEquals(page to count, compose.pagePosition())
            assertNoPagingText("settings page $page after a dot tap")
        }

        compose.onNode(hasText("Back") and hasClickAction()).performClick()
        settle()
        assertOnMain()
        assertEquals(0, closed)
    }

    @Test
    fun aSubScreenKeepsItsPageAcrossASubPageAndStartsOnItsFirstPageWhenOpened() {
        show(defaultSettingsSections + longSection)
        openSection("Long")
        reveal("Long row 29")
        val (lastPage, count) = compose.pagePosition()
        assertTrue("the last row is past the first page", lastPage > 0)
        compose.onNode(row("Long row 29")).performClick()
        settle()
        compose.onNodeWithText("Long sub-page").assertIsDisplayed()

        pressBack()
        assertOnSection("Long")
        assertEquals(lastPage to count, compose.pagePosition())

        pressBack()
        openSection("Long")
        assertEquals(0 to count, compose.pagePosition())
    }

    /**
     * Disposes the settings and composes them again from their saved state. The clock runs on its own meanwhile, so the
     * disposal gets a frame of its own before the content comes back.
     */
    private fun recreate(restoration: StateRestorationTester) {
        drawn = null
        compose.mainClock.autoAdvance = true
        restoration.emulateSavedInstanceStateRestore()
        compose.mainClock.autoAdvance = false
        compose.settleUntil("the restored settings are drawn", ::settle) { drawn != null }
    }

    @Test
    fun theOpenSectionSubPageAndPageSurviveRecreation() {
        val restoration = StateRestorationTester(compose)
        show(defaultSettingsSections + longSection, restoration)
        openSection("Long")
        reveal("Long row 29")
        val lastPage = compose.pagePosition()
        assertTrue("the last row is past the first page", lastPage.first > 0)
        compose.onNode(row("Long row 29")).performClick()
        settle()

        recreate(restoration)
        compose.onNodeWithText("Long sub-page").assertIsDisplayed()
        pressBack()
        assertOnSection("Long")
        assertEquals(lastPage, compose.pagePosition())

        recreate(restoration)
        assertOnSection("Long")
        assertEquals(lastPage, compose.pagePosition())
        pressBack()
        assertOnMain()
        assertEquals(false, closedByHost)
    }

    @Test
    fun theMainListKeepsItsPageAcrossASection() {
        // Enough header-less rows to push a last section onto a later page of the main list.
        val filler = SettingsSection(id = "filler", rows = { List(30) { SettingRow.Item("Filler row $it") { } } })
        val late = SettingsSection(id = "late", header = "Late", rows = { listOf(SettingRow.Item("Late row") { }) })
        show(defaultSettingsSections + filler + late)
        reveal("Late")
        val latePage = compose.pagePosition()
        assertTrue("Late is past the first page", latePage.first > 0)
        compose.onNode(row("Late")).performClick()
        settle()
        assertOnSection("Late")

        pressBack()
        assertOnMain()
        assertEquals(latePage, compose.pagePosition())
    }

    @Test
    fun touchTargetsAreAtLeastFortyEightDpAndSectionRowsTheirPitch() {
        show()
        compose.onNodeWithText("Close").assertHeightIsAtLeast(48.dp)
        // Section rows hold only a name: 1.3 x its 24 sp size is under its 32 sp line height at M,
        // which sets their height.
        sectionRows.keys.forEach { section ->
            reveal(section)
            compose.onNode(row(section)).assertHeightIsAtLeast(32.dp)
        }
        openSection("Display")
        compose.onNode(hasText("Back") and hasClickAction()).assertHeightIsAtLeast(48.dp)
        compose.onNode(row("Theme")).assertHeightIsAtLeast(48.dp)
        compose.onNode(row("Text size")).assertHeightIsAtLeast(48.dp)
        reveal("Flash every")
        minus().assertHeightIsAtLeast(48.dp)
        plus().assertHeightIsAtLeast(48.dp)
        pressBack()
        openSection("More")
        reveal("Hidden apps")
        // A row with only its name, like the sections: its 32 sp line height at M sets it.
        compose.onNode(row("Hidden apps")).assertHeightIsAtLeast(32.dp)
    }

    @Test
    fun notificationRowsAreRenamed() {
        showSection("Notifications")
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
    fun aSectionSharingAHeaderAddsItsRowsToThatSubScreenAndItsSubPageReturnsThere() {
        val extra = SettingsSection(
            id = "extra",
            header = "More",
            rows = { listOf(SettingRow.Item("Extra row") { openSubPage("page") }) },
            subPages = mapOf("page" to { Text("Extra sub-page", modifier) }),
        )
        show(defaultSettingsSections + extra)
        assertEquals("no second More row", sectionRows.keys.toList(), rowsInOrder(allNames + "Extra row"))
        openSection("More")
        assertEquals(sectionRows.getValue("More") + "Extra row", rowsInOrder(allNames + "Extra row"))

        reveal("Extra row")
        compose.onNode(row("Extra row")).performClick()
        settle()
        compose.onNodeWithText("Extra sub-page").assertIsDisplayed()
        pressBack()
        assertOnSection("More")
    }

    // A section without a header puts its rows on the main list itself.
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
            "Text size", "Theme", "Typeface", "Clock", "Date", "Refresh flash", "Flash every", "Layout", "Home button \u00b7 App list", "Footer note",
            "Tasks on home", "Haptic feedback", *GESTURE_LINES.toTypedArray(),
            "Notification access", "Count on home", "Badges on favorites",
            "LAN sharing", "Name", "All files access",
            "Favorites order", "Hidden apps", "About & licences",
        )
        assertEquals(expected, names)
        listOf("Text size", "Theme", "Typeface", "Clock", "Layout", "Haptic feedback").forEach { name ->
            assertTrue("$name is a choice", rows[names.indexOf(name)] is SettingRow.Choice)
        }
        assertTrue(rows[names.indexOf("Flash every")] is SettingRow.Stepper)
        GESTURE_LINES.forEach { line -> assertTrue("$line is a note", rows[names.indexOf(line)] is SettingRow.Note) }
        assertTrue(rows[names.indexOf("Home button \u00b7 App list")] is SettingRow.Note)
        assertEquals(
            listOf("Display", "Home", "Home", "Gestures", "Notifications", "LAN sharing", "More"),
            defaultSettingsSections.map { it.header },
        )
    }
}
