package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.settings.StoredSettings
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.settings.settleUntilSettingsShow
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LayoutSectionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private val extraJob = Job()
    private lateinit var repository: SettingsRepository

    /** The settings the screen was last drawn with. */
    private var drawn: LauncherSettings? = null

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

    private fun show() {
        compose.setContent {
            BackHandler { }
            StoredSettings(repository) { settings ->
                drawn = settings
                EInkTheme(theme = settings.theme, typeface = settings.typeface, textSize = settings.textSize) {
                    PopUpHost {
                        SettingsNavigation(
                            repository = repository,
                            settings = settings,
                            apps = listOf(app("a"), app("b")),
                            onClose = { },
                            sections = defaultSettingsSections,
                        )
                    }
                }
            }
        }
        compose.settleUntilSettingsShow(::settle)
        reveal("Home")
        compose.onAllNodes(hasText("Home") and hasClickAction()).onFirst().performClick()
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

    /** Waits until [condition] holds for the stored settings and for the ones on screen. */
    private fun await(condition: (LauncherSettings) -> Boolean) =
        compose.settleUntil("the expected settings are stored and drawn", ::settle) {
            condition(current()) && drawn?.let(condition) == true
        }

    private fun row() = hasText("Layout") and hasClickAction()

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** Swipes back to the first page, then forward until a node with exactly [text] is on screen. */
    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    private fun option(label: String) =
        hasClickAction() and hasText(label) and hasAnyAncestor(hasTestTag(POP_UP_TAG))

    /** Opens the Layout pop-up, taps [label] and waits until [condition] holds. */
    private fun choose(label: String, condition: (LauncherSettings) -> Boolean) {
        reveal("Layout")
        compose.onNode(row()).performClick()
        settle()
        compose.onNode(option(label)).performClick()
        await(condition)
    }

    @Test
    fun defaultShowsLeftAndStoresIt() {
        show()
        reveal("Layout")
        compose.onNode(hasText("Layout") and hasText("Left")).assertIsDisplayed()
        assertEquals(AppRowLayout.LEFT, current().appRowLayout)
    }

    @Test
    fun popUpOffersTheCurrentLabelsAndChoosingUpdatesTheRowAtOnce() {
        show()
        reveal("Layout")
        compose.onNode(row()).performClick()
        settle()
        compose.onNodeWithTag(POP_UP_TAG).assertIsDisplayed()
        compose.onNode(option("Left")).assertIsDisplayed().assertIsSelected()
        compose.onNode(option("Centered")).assertIsDisplayed()
        compose.onNode(option("Centered")).performClick()
        await { it.appRowLayout == AppRowLayout.CENTERED }
        reveal("Layout")
        compose.onNode(hasText("Layout") and hasText("Centered")).assertIsDisplayed()
        assertEquals(AppRowLayout.CENTERED, current().appRowLayout)
        choose("Left") { it.appRowLayout == AppRowLayout.LEFT }
        compose.onNode(hasText("Layout") and hasText("Left")).assertIsDisplayed()
        assertEquals(AppRowLayout.LEFT, current().appRowLayout)
    }

    @Test
    fun centeredPersistsAcrossRepositoryRestart() {
        show()
        choose("Centered") { it.appRowLayout == AppRowLayout.CENTERED }
        runBlocking { job.cancelAndJoin() }
        val restarted = newRepository(extraJob)
        assertEquals(AppRowLayout.CENTERED, runBlocking { restarted.settings.first() }.appRowLayout)
    }
}
