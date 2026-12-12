package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.actions.ActionSheet
import com.elvisgastelum.einklauncher.ui.actions.AppSystemActions
import com.elvisgastelum.einklauncher.ui.tasks.TaskMenuItem
import com.elvisgastelum.einklauncher.ui.tasks.showConfirmation
import com.elvisgastelum.einklauncher.ui.tasks.showTaskMenu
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
import java.io.File

/** Menu rows keep 48 dp at S and M and grow with the text from L; the confirmation gap is the S gap. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class MenuRowSpacingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private val menuRowHeights = mapOf(TextSize.S to 48f, TextSize.M to 48f, TextSize.L to 55f, TextSize.XL to 69f)
    private val confirmationGaps = mapOf(TextSize.S to 7f, TextSize.M to 8f, TextSize.L to 9f, TextSize.XL to 11f)

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private val tolerance get() = 1f / compose.density.density

    private fun assertDp(message: String, expected: Float, actual: Float) =
        assertEquals(message, expected, actual, tolerance)

    private fun heightOf(node: SemanticsNodeInteraction) = node.getUnclippedBoundsInRoot().height.value

    private var textSize by mutableStateOf(TextSize.S)

    /** Hosts [content] once; each loop turn then switches [textSize] on the same composition. */
    private fun host(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { EInkTheme(textSize = textSize) { content() } }
    }

    private fun at(size: TextSize, action: () -> Unit) {
        compose.runOnIdle { textSize = size }
        compose.waitForIdle()
        action()
    }

    /** Hosts a pop-up host and returns its state; [show] it at each size. */
    private fun popUpHost(): PopUpState {
        val state = PopUpState()
        host { PopUpHost(Modifier.fillMaxSize(), state = state) { Text("Beneath") } }
        return state
    }

    private fun PopUpState.showAt(size: TextSize, show: PopUpState.() -> Unit) {
        at(size) {
            compose.runOnIdle { dismiss(); show() }
            compose.waitForIdle()
        }
    }

    private fun assertRowHeights(rule: String, size: TextSize, labels: List<String>, row: (String) -> SemanticsNodeInteraction) {
        labels.forEach { label ->
            val height = heightOf(row(label))
            assertDp("$rule '$label' at $size", menuRowHeights.getValue(size), height)
            assertTrue("$rule '$label' at $size is at least 48 dp: $height", height >= 48f - tolerance)
        }
    }

    @Test
    fun choicePopUpOptionRowsScaleWithText() {
        val state = popUpHost()
        TextSize.entries.forEach { size ->
            val labels = listOf("S", "M", "L", "XL")
            state.showAt(size) { showChoice("Text size", labels, current = 1, onChoose = {}) }
            val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
            val rows = compose.onAllNodes(radio).fetchSemanticsNodes()
            assertEquals(4, rows.size)
            labels.forEach { label ->
                assertRowHeights("Choice option", size, listOf(label)) { compose.onNode(radio and hasText(it)) }
            }
        }
    }

    @Test
    fun taskMenuRowsScaleWithText() {
        val state = popUpHost()
        TextSize.entries.forEach { size ->
            val labels = listOf("Edit", "Delete")
            state.showAt(size) { showTaskMenu("Buy milk", labels.map { TaskMenuItem(it) {} }) }
            assertRowHeights("Task menu", size, labels) { compose.onNode(hasText(it) and hasClickAction()) }
        }
    }

    @Test
    fun appMenuRowsScaleWithText() {
        val repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        val noActions = object : AppSystemActions {
            override fun openAppInfo(key: AppKey) = true
            override fun uninstall(key: AppKey) = true
        }
        val app = AppEntry(AppKey("com.example.a/.Main", 10), label = "App A", isSystemApp = false, isHidden = false)
        host { ActionSheet(app, isFavorite = false, repository = repository, onDismiss = {}, systemActions = noActions) }
        val labels = listOf("Add to favorites", "Rename", "Hide", "App info", "Uninstall")
        TextSize.entries.forEach { size ->
            at(size) { assertRowHeights("App menu", size, labels) { compose.onNode(hasText(it) and hasClickAction()) } }
        }
    }

    @Test
    fun confirmationButtonsAreOneSGapApart() {
        val state = popUpHost()
        TextSize.entries.forEach { size ->
            state.showAt(size) { showConfirmation("Delete this task?", "It is deleted.", "Delete") {} }
            val cancel = compose.onNode(hasText("Cancel") and hasClickAction()).getUnclippedBoundsInRoot()
            val action = compose.onNode(hasText("Delete") and hasClickAction()).getUnclippedBoundsInRoot()
            assertDp("Gap between Cancel and Delete at $size", confirmationGaps.getValue(size), action.left.value - cancel.right.value)
        }
    }
}
