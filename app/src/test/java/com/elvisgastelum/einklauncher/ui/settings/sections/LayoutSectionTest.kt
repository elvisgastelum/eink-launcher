package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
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
            val settings by repository.settings.collectAsState(LauncherSettings())
            EInkTheme(theme = settings.theme, typeface = settings.typeface, textSize = settings.textSize) {
                SettingsNavigation(
                    repository = repository,
                    settings = settings,
                    apps = listOf(app("a"), app("b")),
                    onClose = { },
                    sections = defaultSettingsSections,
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

    /** Pages back to the first page, then forward until a node containing [text] is on screen. */
    private fun reveal(text: String) {
        while (existsClickable("Previous")) {
            compose.onNode(clickable("Previous")).performClick()
            settle()
        }
        var guard = 0
        while (!exists(text) && existsClickable("Next") && guard++ < 10) {
            compose.onNode(clickable("Next")).performClick()
            settle()
        }
    }

    /** Taps the row whose text starts with [prefix] and waits until [condition] holds. */
    private fun tap(prefix: String, condition: (LauncherSettings) -> Boolean) {
        reveal(prefix)
        compose.onNode(clickable(prefix)).performClick()
        await(condition)
    }

    @Test
    fun defaultShowsLeftWithCirclesAndStoresIt() {
        show()
        reveal("Layout: Left with circles")
        compose.onNodeWithText("Layout: Left with circles").assertIsDisplayed()
        assertEquals(AppRowLayout.LEFT_WITH_CIRCLES, current().appRowLayout)
    }

    @Test
    fun tapCyclesBetweenLayoutsAndUpdatesRowAtOnce() {
        show()
        tap("Layout: Left with circles") { it.appRowLayout == AppRowLayout.CENTERED }
        compose.onNodeWithText("Layout: Centered").assertIsDisplayed()
        assertEquals(AppRowLayout.CENTERED, current().appRowLayout)
        tap("Layout: Centered") { it.appRowLayout == AppRowLayout.LEFT_WITH_CIRCLES }
        compose.onNodeWithText("Layout: Left with circles").assertIsDisplayed()
        assertEquals(AppRowLayout.LEFT_WITH_CIRCLES, current().appRowLayout)
    }

    @Test
    fun centeredPersistsAcrossRepositoryRestart() {
        show()
        tap("Layout: Left with circles") { it.appRowLayout == AppRowLayout.CENTERED }
        runBlocking { job.cancelAndJoin() }
        val restarted = newRepository(extraJob)
        assertEquals(AppRowLayout.CENTERED, runBlocking { restarted.settings.first() }.appRowLayout)
    }
}
