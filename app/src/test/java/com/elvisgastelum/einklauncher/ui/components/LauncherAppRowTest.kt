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
            if (bounds.height / density < 47.5f) failures += "ROW SHORT $ctx: ${bounds.height / density}dp"
            val result = layoutOf(labelNode(longLabel))
            if (!result.isLineEllipsized(0)) failures += "NOT ELLIPSIZED $ctx: lines=${result.lineCount}"
            if (result.lineCount != 1) failures += "WRAPPED $ctx: lines=${result.lineCount}"
            compose.onNodeWithTag(LAUNCHER_APP_ROW_BADGE_TAG, useUnmergedTree = true).assertIsDisplayed()
            val badge = compose.onNodeWithTag(LAUNCHER_APP_ROW_BADGE_TAG, useUnmergedTree = true).fetchSemanticsNode()
            if (badge.boundsInRoot.right / density > 360.5f) failures += "BADGE OUT $ctx: ${badge.boundsInRoot}"
            if (layout == AppRowLayout.LEFT_WITH_CIRCLES) {
                compose.onNodeWithTag(LAUNCHER_APP_ROW_MONOGRAM_TAG, useUnmergedTree = true).assertIsDisplayed()
                val m = compose.onNodeWithTag(LAUNCHER_APP_ROW_MONOGRAM_TAG, useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                if (m.left < bounds.left || m.right > bounds.right || m.top < bounds.top || m.bottom > bounds.bottom) {
                    failures += "MONOGRAM OUTSIDE ROW $ctx: $m vs $bounds"
                }
            }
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

    @Test fun monogramShownOnlyInLeftWithCircles() {
        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.LEFT_WITH_CIRCLES, onClick = {}) }
        compose.onNode(hasText("As") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .assertIsDisplayed()
        compose.onNodeWithTag(LAUNCHER_APP_ROW_MONOGRAM_TAG, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun centeredHasNoMonogram() {
        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.CENTERED, onClick = {}) }
        assertTrue(
            compose.onAllNodesWithTag(LAUNCHER_APP_ROW_MONOGRAM_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        assertTrue(compose.onAllNodes(hasText("As"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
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
                layout = AppRowLayout.LEFT_WITH_CIRCLES,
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

    @Test fun monogramTextFitsInsideItsCircleAtEverySize() {
        for (size in TextSize.entries) for ((label, mono) in listOf("Wmmm" to "Wm", "Wide Mode" to "WM")) {
            show(size) { LauncherAppRow(label = label, layout = AppRowLayout.LEFT_WITH_CIRCLES, onClick = {}) }
            val circle = compose.onNodeWithTag(LAUNCHER_APP_ROW_MONOGRAM_TAG, useUnmergedTree = true)
                .fetchSemanticsNode().size
            val text = layoutOf(labelNode(mono)).size
            val inner = circle.width - 2 * 2 * density
            val innerH = circle.height - 2 * 2 * density
            assertTrue("$size/$label: text=${text.width}x${text.height} circle=${circle.width}x${circle.height}px",
                text.width <= inner && text.height <= innerH)
        }
    }

    @Test fun noBadgeNodeWithoutDescription() {
        show { LauncherAppRow(label = "Asana", layout = AppRowLayout.LEFT_WITH_CIRCLES, onClick = {}) }
        assertTrue(
            compose.onAllNodesWithTag(LAUNCHER_APP_ROW_BADGE_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        val config = compose.onNodeWithText("Asana").fetchSemanticsNode().config
        assertFalse(config.contains(SemanticsProperties.ContentDescription))
        assertFalse(config.contains(SemanticsProperties.StateDescription))
    }
}
