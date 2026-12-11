package com.elvisgastelum.einklauncher.ui.actions

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Every action sheet row stays on screen at 360x640 dp for each text size, message and rename included. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class ActionSheetFitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository

    private class FailingActions : AppSystemActions {
        override fun openAppInfo(key: AppKey) = false
        override fun uninstall(key: AppKey) = false
    }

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
    }

    private fun show(size: TextSize) {
        val target = AppEntry(AppKey("com.example.a/.Main", 10), label = "App A", isSystemApp = false, isHidden = false)
        compose.setContent {
            EInkTheme(textSize = size) {
                ActionSheet(target, false, repository, onDismiss = { }, systemActions = FailingActions())
            }
        }
        settle()
    }

    private fun assertInsideRoot(label: String, node: SemanticsNodeInteraction) {
        node.assertIsDisplayed()
        val root = compose.onRoot().getBoundsInRoot()
        val b = node.getBoundsInRoot()
        assertTrue("$label top ${b.top} < 0", b.top >= 0.dp)
        assertTrue("$label bottom ${b.bottom} > ${root.bottom}", b.bottom <= root.bottom)
    }

    private fun assertText(text: String) = assertInsideRoot(text, compose.onNodeWithText(text))

    private fun rowsFitWithMessage(size: TextSize) {
        show(size)
        compose.onNodeWithText("App info").performClick()
        settle()
        listOf(
            "App A", "Could not open app info.", "Add to favorites", "Rename", "Hide", "App info", "Uninstall", "Cancel",
        ).forEach { assertText(it) }
    }

    private fun renameFits(size: TextSize) {
        show(size)
        compose.onNodeWithText("Rename").performClick()
        settle()
        assertInsideRoot("field", compose.onNode(hasSetTextAction()))
        assertText("Rename App A")
        assertText("Leave empty to use the app's own name.")
        assertText("Cancel")
        assertText("Save")
    }

    @Test fun rowsFitAtS() = rowsFitWithMessage(TextSize.S)

    @Test fun rowsFitAtM() = rowsFitWithMessage(TextSize.M)

    @Test fun rowsFitAtL() = rowsFitWithMessage(TextSize.L)

    @Test fun rowsFitAtXL() = rowsFitWithMessage(TextSize.XL)

    @Test fun renameFitsAtS() = renameFits(TextSize.S)

    @Test fun renameFitsAtM() = renameFits(TextSize.M)

    @Test fun renameFitsAtL() = renameFits(TextSize.L)

    @Test fun renameFitsAtXL() = renameFits(TextSize.XL)
}
