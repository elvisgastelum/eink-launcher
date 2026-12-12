package com.elvisgastelum.einklauncher.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Rows with only a name are 1.3 × the name's size, never under its 32 sp-at-M line height, so the line height sets
 * them at S and M (28 and 32 dp) and they grow with the text from L; rows with a value pad by the S gap.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class SettingsRowSpacingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private var textSize by mutableStateOf(TextSize.S)
    private val sectionRowHeights =
        mapOf(TextSize.S to 28f, TextSize.M to 32f, TextSize.L to 36.4f, TextSize.XL to 46.8f)
    private val sectionLineHeights = mapOf(TextSize.S to 28f, TextSize.M to 32f, TextSize.L to 36f, TextSize.XL to 44f)
    private val sGaps = mapOf(TextSize.S to 7f, TextSize.M to 8f, TextSize.L to 9f, TextSize.XL to 11f)

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private val tolerance get() = 1f / compose.density.density

    private fun assertDp(message: String, expected: Float, actual: Dp) =
        assertEquals(message, expected, actual.value, tolerance)

    /** Shows the Settings screen once; [at] then switches its text size. */
    private fun showSettings() {
        val repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        compose.setContent {
            EInkTheme(textSize = textSize) {
                PopUpHost {
                    SettingsNavigation(
                        repository = repository,
                        settings = LauncherSettings(),
                        apps = emptyList(),
                        onClose = {},
                    )
                }
            }
        }
        settle()
    }

    private fun settle() {
        repeat(4) { compose.waitForIdle() }
    }

    private fun at(size: TextSize, action: () -> Unit) {
        compose.runOnIdle { textSize = size }
        settle()
        action()
    }

    @Test
    // Real font metrics: at S and M the line height, not 1.3 x the size, sets the row.
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun sectionRowsScaleWithText() {
        showSettings()
        TextSize.entries.forEach { size ->
            at(size) {
                val row = compose.onNode(hasText("Display") and hasClickAction()).getUnclippedBoundsInRoot()
                assertDp("Section row at $size", sectionRowHeights.getValue(size), row.height)
                assertTrue(
                    "Section row at $size is at least its line height",
                    row.height.value >= sectionLineHeights.getValue(size) - tolerance,
                )
            }
        }
    }

    @Test
    fun settingRowPaddingIsTheSGap() {
        showSettings()
        compose.onNodeWithText("Display").performClick()
        settle()
        TextSize.entries.forEach { size ->
            at(size) {
                val row = compose.onNode(hasText("Text size") and hasClickAction()).getUnclippedBoundsInRoot()
                val texts = compose.onAllNodes(
                    hasAnyAncestor(hasClickAction() and hasAnyDescendant(hasText("Text size"))) and
                        SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
                    useUnmergedTree = true,
                ).fetchSemanticsNodes()
                assertEquals("name and value texts at $size", 2, texts.size)
                val (name, value) = texts.sortedBy { it.boundsInRoot.top }
                val density = compose.density.density
                assertEquals("Row top to name top at $size", sGaps.getValue(size), name.boundsInRoot.top / density - row.top.value, tolerance)
                assertEquals("Value bottom to row bottom at $size", sGaps.getValue(size), row.bottom.value - value.boundsInRoot.bottom / density, tolerance)
                assertTrue("Setting row at $size is at least 48 dp", row.height.value >= 48f - tolerance)
            }
        }
    }
}
