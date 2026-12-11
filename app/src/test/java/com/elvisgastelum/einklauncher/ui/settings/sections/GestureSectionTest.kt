package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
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

    @Test
    fun threeGestureRowsShowTheirDefaultActions() {
        listOf("Double tap" to "Refresh screen", "Swipe left to right" to "Tasks", "Swipe right to left" to "App list")
            .forEach { (name, action) ->
                reveal(name)
                assertTrue("missing row $name", exists(name))
                assertTrue(
                    "$name shows $action",
                    compose.onAllNodes(hasText(name) and hasText(action) and hasClickAction()).fetchSemanticsNodes().isNotEmpty(),
                )
            }
    }

    @Test
    fun longPressIsAGreyNoteRowAndTheHomeButtonRowIsOnlyTheHomeSectionOne() {
        val note = "Long-press \u00b7 Settings \u00b7 always"
        reveal(note)
        assertTrue(exists(note))
        assertEquals(divider, colorOf(note))
        assertFalse(compose.onAllNodes(hasText(note) and hasClickAction()).fetchSemanticsNodes().isNotEmpty())
        // With Tasks on home in the Home section, the note can fall on the page after Double tap.
        reveal("Double tap")
        assertEquals(content, colorOf("Double tap"))
        // The Gestures sub-screen has no home button row; it appears once, on the Home sub-screen.
        reveal("Home button")
        assertFalse(exists("Home button"))
        openRow("Back")
        openRow("Home")
        reveal("Home button")
        assertEquals(1, compose.onAllNodes(hasText("Home button")).fetchSemanticsNodes().size)
    }
}
