package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.data.settings.TasksOnHome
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
class HomeSectionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private var job = Job()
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
                dividerColor = EInkTheme.colors.divider
                PopUpHost {
                    SettingsNavigation(repository = repository, settings = settings, apps = emptyList(), onClose = { })
                }
            }
        }
        settle()
        reveal("Home")
        click("Home")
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

    private var dividerColor = Color.Unspecified

    /** The colour [text] is drawn in, read from its text layout. */
    private fun lineColor(text: String): Color {
        val node = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().first()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first().layoutInput.style.color
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** Whether a setting row shows [name] with [value] below it. */
    private fun shows(name: String, value: String) =
        compose.onAllNodes(hasText(name) and hasText(value)).fetchSemanticsNodes().isNotEmpty()

    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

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

    private fun openFooterEditor() {
        reveal("Footer note")
        click("Footer note")
        assertTrue(compose.onAllNodes(hasContentDescription("Footer note")).fetchSemanticsNodes().isNotEmpty())
    }

    private fun type(text: String) {
        compose.onNode(hasContentDescription("Footer note")).performTextInput(text)
        settle()
    }

    @Test
    fun homeButtonIsAReadOnlyLineSayingItOpensTheAppList() {
        val line = "Home button \u00b7 App list"
        reveal(line)
        assertTrue(exists(line))
        val node = compose.onAllNodes(hasText(line)).onFirst()
        node.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        node.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
        compose.onAllNodes(hasText(line) and hasAnyAncestor(hasClickAction())).assertCountEquals(0)
        assertEquals(dividerColor, lineColor(line))
        assertTrue(compose.onAllNodes(hasText("Home button", substring = false)).fetchSemanticsNodes().isEmpty())
    }

    // Pins the existing caller's behaviour, which the new optional NoMotionTextField parameter must not change.
    @Test
    fun footerNoteFieldKeepsTheCursorWhereItIsTodayForTheSavedNote() {
        runBlocking { repository.setFooterNote("Old note") }
        openFooterEditor()
        type("x")
        assertEquals("xOld note", fieldText())
    }

    private fun fieldText() = compose.onNode(hasContentDescription("Footer note")).fetchSemanticsNode()
        .config[SemanticsProperties.EditableText].text

    @Test
    fun footerNoteSavesTypedText() {
        reveal("Footer note")
        assertTrue(shows("Footer note", "Off"))
        openFooterEditor()
        type("Stay inspired")
        click("Save")
        waitFor { stored().footerNote == "Stay inspired" }
        waitFor { reveal("Footer note"); shows("Footer note", "Stay inspired") }
    }

    @Test
    fun footerEditorSaveIsMainAndClearIsPlain() {
        openFooterEditor()
        compose.onAllNodes(hasText("Save") and hasClickAction()).onFirst()
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        compose.onAllNodes(hasText("Clear") and hasClickAction()).onFirst()
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Plain))
    }

    @Test
    fun imeDoneSavesTheTrimmedNote() {
        openFooterEditor()
        type("  Stay inspired  ")
        compose.onNode(hasContentDescription("Footer note")).performImeAction()
        settle()
        waitFor { stored().footerNote == "Stay inspired" }
    }

    @Test
    fun backWithoutSaveStoresNothing() {
        openFooterEditor()
        type("Draft")
        click("Back")
        reveal("Footer note")
        assertTrue(shows("Footer note", "Off"))
        assertEquals("", stored().footerNote)
    }

    @Test
    fun clearThenSaveRemovesTheNote() {
        runBlocking { repository.setFooterNote("Old note") }
        reveal("Footer note")
        click("Footer note")
        click("Clear")
        click("Save")
        waitFor { stored().footerNote == "" }
        waitFor { reveal("Footer note"); shows("Footer note", "Off") }
    }

    @Test
    fun savedValuesSurviveReopeningTheStore() {
        runBlocking {
            repository.setFooterNote("Stay inspired")
            job.cancelAndJoin()
        }
        job = Job()
        val reopened = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        val settings = runBlocking { reopened.settings.first() }
        assertEquals("Stay inspired", settings.footerNote)
    }

    private fun popUpOption(label: String) =
        hasClickAction() and hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    private fun openTasksOnHomePopUp() {
        reveal("Tasks on home")
        click("Tasks on home")
        compose.onNodeWithTag(POP_UP_TAG).assertIsDisplayed()
    }

    @Test
    fun tasksOnHomeRowShowsThisWeekByDefault() {
        reveal("Tasks on home")
        assertTrue(shows("Tasks on home", "This week"))
        assertEquals(TasksOnHome.THIS_WEEK, stored().tasksOnHome)
    }

    @Test
    fun tasksOnHomePopUpListsTheSixChoicesInOrderWithTheCurrentOneSelected() {
        openTasksOnHomePopUp()
        val labels = listOf("Off", "All", "Today", "This week", "This sprint (2 weeks)", "This month")
        val tops = labels.map { compose.onNode(popUpOption(it)).assertIsDisplayed().getBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        assertEquals(labels.size, tops.toSet().size)
        compose.onNode(popUpOption("This week")).assertIsSelected()
    }

    @Test
    fun choosingThisMonthStoresItClosesThePopUpAndUpdatesTheRow() {
        openTasksOnHomePopUp()
        compose.onNode(popUpOption("This month")).performClick()
        settle()
        waitFor { stored().tasksOnHome == TasksOnHome.THIS_MONTH }
        waitFor { compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isEmpty() }
        waitFor { reveal("Tasks on home"); shows("Tasks on home", "This month") }
    }

    @Test
    fun choosingOffStoresItClosesThePopUpAndUpdatesTheRow() {
        openTasksOnHomePopUp()
        compose.onNode(popUpOption("Off")).performClick()
        settle()
        waitFor { stored().tasksOnHome == TasksOnHome.OFF }
        waitFor { compose.onAllNodes(hasTestTag(POP_UP_TAG)).fetchSemanticsNodes().isEmpty() }
        waitFor { reveal("Tasks on home"); shows("Tasks on home", "Off") }
    }
}
