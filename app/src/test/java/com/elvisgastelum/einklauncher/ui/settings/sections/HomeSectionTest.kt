package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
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
                PopUpHost {
                    SettingsNavigation(repository = repository, settings = settings, apps = emptyList(), onClose = { })
                }
            }
        }
        settle()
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
    fun homeButtonRowShowsItsDefaultAndNothingHidesIt() {
        reveal("Home button")
        assertTrue(compose.onAllNodes(hasText("Home button") and hasText("App list") and hasClickAction()).fetchSemanticsNodes().isNotEmpty())
        click("Home button")
        reveal("Nothing")
        click("Nothing")
        waitFor { stored().action(ActionBinding.HOME_BUTTON) == LauncherAction.DoNothing }
        waitFor { reveal("Home button"); shows("Home button", "Nothing") }
    }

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
            repository.setAction(ActionBinding.HOME_BUTTON, LauncherAction.DoNothing)
            job.cancelAndJoin()
        }
        job = Job()
        val reopened = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        val settings = runBlocking { reopened.settings.first() }
        assertEquals("Stay inspired", settings.footerNote)
        assertEquals(LauncherAction.DoNothing, settings.action(ActionBinding.HOME_BUTTON))
    }
}
