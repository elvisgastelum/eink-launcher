package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.components.HeavyLine
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.components.underlineRowsBelow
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
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FooterNoteEditorTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private var job = Job()
    private lateinit var repository: SettingsRepository
    private var backs = 0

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

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    /** Shows the editor prefilled with [note], inside the theme and a pop-up host as in the settings pages. */
    private fun render(note: String = "") {
        compose.setContent {
            EInkTheme {
                // The screen paints its own background; the test paints it too so the pixels under the field are the background.
                Box(Modifier.fillMaxSize().background(EInkTheme.colors.background)) {
                    PopUpHost {
                        FooterNoteEditor(
                            repository = repository,
                            settings = LauncherSettings(footerNote = note),
                            onBack = { backs++ },
                        )
                    }
                }
            }
        }
        settle()
    }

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

    @Test
    fun saveIsMainAndClearIsPlain() {
        render()
        compose.onAllNodes(hasText("Save") and hasClickAction()).onFirst()
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        compose.onAllNodes(hasText("Clear") and hasClickAction()).onFirst()
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Plain))
    }

    @Test
    fun clearSitsLeftOfSaveInTheRightHalfOfTheScreen() {
        render()
        val clear = compose.onAllNodes(hasText("Clear") and hasClickAction()).onFirst().fetchSemanticsNode().boundsInRoot
        val save = compose.onAllNodes(hasText("Save") and hasClickAction()).onFirst().fetchSemanticsNode().boundsInRoot
        val half = compose.onRoot().fetchSemanticsNode().boundsInRoot.width / 2
        assertTrue("Clear should sit left of Save", clear.right <= save.left)
        assertTrue("Clear should be in the right half", clear.left >= half)
        assertTrue("Save should be in the right half", save.left >= half)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun heavyRuleIsDrawnUnderTheField() {
        render()
        val heavyPx = with(compose.density) { HeavyLine.roundToPx() }
        val field = compose.onNodeWithContentDescription("Footer note")
        assertEquals(heavyPx, field.underlineRowsBelow(compose.onRoot(), Color.White))
    }

    @Test
    fun imeDoneSavesTheTrimmedNoteAndGoesBack() {
        render()
        compose.onNode(hasContentDescription("Footer note")).performTextInput("  Stay inspired  ")
        settle()
        compose.onNode(hasContentDescription("Footer note")).performImeAction()
        settle()
        waitFor { stored().footerNote == "Stay inspired" }
        waitFor { backs == 1 }
    }

    @Test
    fun clearEmptiesTheFieldWithoutSaving() {
        runBlocking { repository.setFooterNote("Old note") }
        render(note = "Old note")
        assertTrue(compose.onAllNodes(hasText("Old note")).fetchSemanticsNodes().isNotEmpty())
        click("Clear")
        assertTrue(compose.onAllNodes(hasText("Old note")).fetchSemanticsNodes().isEmpty())
        assertEquals("Old note", stored().footerNote)
        assertEquals(0, backs)
    }
}
