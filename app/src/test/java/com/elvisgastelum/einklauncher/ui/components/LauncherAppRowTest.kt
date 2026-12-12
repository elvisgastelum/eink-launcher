package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** [LauncherAppRow] stays inside a 360x640 dp screen at every text size and layout, and keeps tap, long-press and badge semantics. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherAppRowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val longLabel = "Extraordinarily Long Application Name That Never Ends"
    private val density get() = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density

    private class Scene(val size: TextSize, val content: @Composable () -> Unit)

    private var scene by mutableStateOf<Scene?>(null)
    private var contentSet = false

    /** Shows [content]; may be called repeatedly in one test (the compose rule allows only one setContent). */
    private fun show(size: TextSize = TextSize.M, content: @Composable () -> Unit) {
        scene = Scene(size, content)
        if (!contentSet) {
            contentSet = true
            compose.setContent {
                val current = scene ?: return@setContent
                key(current) {
                    EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = current.size) {
                        current.content()
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun labelNode(label: String): SemanticsNode =
        compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and hasText(label),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().first()

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }

    @Test fun longLabelIsEllipsizedAndRowFitsAtEverySizeAndLayout() {
        for (size in TextSize.entries) for (layout in AppRowLayout.entries) {
            val failures = mutableListOf<String>()
            show(size) {
                LauncherAppRow(label = longLabel, layout = layout, onClick = {}, badgeDescription = "3 notifications")
            }
            val ctx = "$size/$layout"
            val row = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNode()
            val bounds = row.boundsInRoot
            if (bounds.left / density < -0.5f || bounds.right / density > 360.5f) failures += "ROW OUT $ctx: $bounds"
            // At least the row pitch of its 24, 28, 32 or 40 sp text: 1.3 x the size, never under the line height.
            val pitch = mapOf(TextSize.S to 32f, TextSize.M to 36.4f, TextSize.L to 41.6f, TextSize.XL to 52f)
            if (bounds.height / density < pitch.getValue(size) - 0.5f) failures += "ROW SHORT $ctx: ${bounds.height / density}dp"
            val result = layoutOf(labelNode(longLabel))
            if (!result.isLineEllipsized(0)) failures += "NOT ELLIPSIZED $ctx: lines=${result.lineCount}"
            if (result.lineCount != 1) failures += "WRAPPED $ctx: lines=${result.lineCount}"
            compose.onNodeWithTag(LAUNCHER_APP_ROW_BADGE_TAG, useUnmergedTree = true).assertIsDisplayed()
            val badge = compose.onNodeWithTag(LAUNCHER_APP_ROW_BADGE_TAG, useUnmergedTree = true).fetchSemanticsNode()
            if (badge.boundsInRoot.right / density > 360.5f) failures += "BADGE OUT $ctx: ${badge.boundsInRoot}"
            assertTrue(failures.joinToString("\n", prefix = "Row fit problems:\n"), failures.isEmpty())
        }
    }

    @Test fun sixShortRowsFitTheScreenHeightAtEverySizeAndLayout() {
        for (size in TextSize.entries) for (layout in AppRowLayout.entries) {
            show(size) {
                Column {
                    listOf("Asana", "Books", "Camera", "Dialer", "Email", "Files").forEach {
                        LauncherAppRow(label = it, layout = layout, onClick = {})
                    }
                }
            }
            val last = compose.onNodeWithText("Files", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("$size/$layout: bottom=${last.bottom / density}dp", last.bottom / density <= 640.5f)
        }
    }

    private fun rowBounds() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNode().boundsInRoot

    @Test fun leftDrawsOnlyTheLabelFromTheRowStart() {
        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.LEFT, onClick = {}) }
        val label = labelNode("Asana").boundsInRoot
        assertEquals("label starts where the row starts", rowBounds().left / density, label.left / density, 0.5f)
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString("") }
        assertEquals(listOf("Asana"), texts)
    }

    @Test fun centeredDrawsOnlyTheLabelInTheMiddle() {
        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.CENTERED, onClick = {}) }
        val row = rowBounds()
        val label = labelNode("Asana").boundsInRoot
        assertEquals((row.left + row.right) / 2 / density, (label.left + label.right) / 2 / density, 0.5f)
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString("") }
        assertEquals(listOf("Asana"), texts)
    }

    @Test fun tapCallsOnClickOnce() {
        var clicks = 0
        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.CENTERED, onClick = { clicks++ }) }
        compose.onNodeWithText("Asana").performClick()
        assertEquals(1, clicks)
    }

    @Test fun longPressCallsOnLongClickOnly() {
        var clicks = 0
        var longClicks = 0
        show {
            LauncherAppRow(
                label = "Asana",
                layout = AppRowLayout.LEFT,
                onClick = { clicks++ },
                onLongClick = { longClicks++ },
            )
        }
        compose.onNodeWithText("Asana").performTouchInput { longClick() }
        assertEquals(1, longClicks)
        assertEquals(0, clicks)
    }

    @Test fun longClickActionIsLabelledActionsOnlyWhenSet() {
        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.CENTERED, onClick = {}, onLongClick = {}) }
        val action = compose.onNodeWithText("Asana").fetchSemanticsNode().config.getOrNull(SemanticsActions.OnLongClick)
        assertNotNull(action)
        assertEquals("Actions", action?.label)

        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.CENTERED, onClick = {}) }
        assertNull(compose.onNodeWithText("Asana").fetchSemanticsNode().config.getOrNull(SemanticsActions.OnLongClick))
    }

    @Test fun badgeIsAnnouncedAsRowStateAlongsideTheName() {
        show {
            LauncherAppRow(
                label = "Asana",
                layout = AppRowLayout.CENTERED,
                onClick = {},
                badgeDescription = "3 notifications",
            )
        }
        val config = compose.onNodeWithText("Asana").fetchSemanticsNode().config
        assertEquals("Asana", config.getOrNull(SemanticsProperties.Text)?.joinToString(""))
        assertEquals("3 notifications", config.getOrNull(SemanticsProperties.StateDescription))
        assertNull(config.getOrNull(SemanticsProperties.ContentDescription))
        assertTrue(compose.onAllNodes(hasText("*"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        val badge = compose.onNodeWithTag(LAUNCHER_APP_ROW_BADGE_TAG, useUnmergedTree = true).fetchSemanticsNode().config
        assertNull(badge.getOrNull(SemanticsProperties.ContentDescription))
        assertNull(badge.getOrNull(SemanticsProperties.Text))
    }

    @Test fun theCallerPicksTheTextRoleAndRowsFollowItsPitch() {
        // The measured standard: a row every 1.3 x the text size, never shorter than its line height
        // (favorites 28, 32, 36 and 44 sp).
        val pitch = mapOf(TextSize.S to 36.4f, TextSize.M to 41.6f, TextSize.L to 46.8f, TextSize.XL to 57.2f)
        for (size in TextSize.entries) {
            var favorites: TextStyle? = null
            show(size) {
                favorites = EInkTheme.typography.favorites
                LauncherAppRow(
                    label = "Asana",
                    layout = AppRowLayout.LEFT,
                    onClick = {},
                    textStyle = EInkTheme.typography.favorites,
                )
            }
            assertEquals("$size", favorites!!.fontSize, layoutOf(labelNode("Asana")).layoutInput.style.fontSize)
            assertEquals("$size row height", pitch.getValue(size), rowBounds().height / density, 1f / density)
        }
    }

    @Test fun appListRowsFollowTheirPitchAndStayAtLeastTheirLineHeight() {
        // App list rows (24, 28, 32 and 40 sp): 1.3 x the size is under the 32 sp line height at S,
        // so the line height sets it there.
        val pitch = mapOf(TextSize.S to 32f, TextSize.M to 36.4f, TextSize.L to 41.6f, TextSize.XL to 52f)
        for (size in TextSize.entries) {
            show(size) { LauncherAppRow(label = "Asana", layout = AppRowLayout.LEFT, onClick = {}) }
            assertEquals("$size row height", pitch.getValue(size), rowBounds().height / density, 1f / density)
        }
    }

    @Test fun theAppListRoleIsTheDefault() {
        var appRow: TextStyle? = null
        show {
            appRow = EInkTheme.typography.appRow
            LauncherAppRow(label = "Asana", layout = AppRowLayout.LEFT, onClick = {})
        }
        assertEquals(appRow!!.fontSize, layoutOf(labelNode("Asana")).layoutInput.style.fontSize)
    }

    @Test fun noBadgeNodeWithoutDescription() {
        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.LEFT, onClick = {}) }
        assertTrue(
            compose.onAllNodesWithTag(LAUNCHER_APP_ROW_BADGE_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        val config = compose.onNodeWithText("Asana").fetchSemanticsNode().config
        assertFalse(config.contains(SemanticsProperties.ContentDescription))
        assertFalse(config.contains(SemanticsProperties.StateDescription))
    }
}
