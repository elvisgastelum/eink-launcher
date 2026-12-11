package com.elvisgastelum.einklauncher.ui.index

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LetterIndexBarTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val selected = mutableListOf<Char>()

    private fun jump(letter: Char) = hasContentDescription("Jump to letter $letter")

    private fun show(letters: List<Char>, current: Char? = null, content: @Composable (@Composable () -> Unit) -> Unit = { it() }) {
        compose.setContent {
            EInkTheme {
                content {
                    LetterIndexBar(letters, current, { selected += it })
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun showsOneNodePerLetter() {
        show(listOf('A', 'C', '#'))
        compose.onNodeWithContentDescription("Jump to letter A").assertExists()
        compose.onNodeWithContentDescription("Jump to letter C").assertExists()
        compose.onNodeWithContentDescription("Jump to letter #").assertExists()
        compose.onNodeWithContentDescription("Jump to letter B").assertDoesNotExist()
    }

    @Test
    fun tapSelectsOnce() {
        show(listOf('A', 'C', '#'))
        compose.onNodeWithContentDescription("Jump to letter C").performTouchInput { click(center) }
        compose.waitForIdle()
        assertEquals(listOf('C'), selected)
    }

    @Test
    fun slideSelectsLetterByLetter() {
        show(listOf('A', 'C', '#'))
        val bar = compose.onNodeWithContentDescription("Jump to letter A")
        val a = bar.fetchSemanticsNode().boundsInRoot.center
        val c = compose.onNodeWithContentDescription("Jump to letter C").fetchSemanticsNode().boundsInRoot.center
        val hash = compose.onNodeWithContentDescription("Jump to letter #").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            down(a)
            moveTo(c)
            moveTo(hash)
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf('A', 'C', '#'), selected)
    }

    @Test
    fun currentLetterIsLarger() {
        show(listOf('A', 'C', '#'), current = 'C')
        fun height(letter: Char) = compose.onNode(hasText(letter.toString()), useUnmergedTree = true)
            .fetchSemanticsNode().size.height
        assertTrue(height('C') > height('A'))
    }

    @Test
    fun everyLetterFitsAtLargestTextSize() {
        val letters = ('A'..'Z').toList() + '#'
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                    LetterIndexBar(letters, 'M', { selected += it })
                }
            }
        }
        compose.waitForIdle()
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val minWidth = with(compose.density) { 48.dp.toPx() }
        val failures = mutableListOf<String>()
        letters.forEach { letter ->
            val slotNode = compose.onNode(jump(letter))
            slotNode.assertIsDisplayed()
            val slot = slotNode.fetchSemanticsNode().boundsInRoot
            val text = compose.onNode(hasText(letter.toString()) and hasAnyAncestor(jump(letter)), useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            if (slot.left < root.left || slot.top < root.top - 0.5f || slot.right > root.right || slot.bottom > root.bottom + 0.5f) {
                failures += "OUTSIDE ROOT $letter: $slot vs $root"
            }
            if (slot.width < minWidth - 0.5f) failures += "NARROW $letter: ${slot.width}"
            if (text.top < slot.top - 0.5f || text.bottom > slot.bottom + 0.5f) failures += "CLIPPED $letter: $text vs $slot"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun accessibilityClickSelects() {
        show(listOf('A', 'C', '#'))
        compose.onNodeWithContentDescription("Jump to letter #").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf('#'), selected)
    }

    @Test
    fun slideDoesNotTriggerParentPaging() {
        var next = 0
        var prev = 0
        val letters = listOf('A', 'C', '#')
        compose.setContent {
            EInkTheme {
                Box(Modifier.fillMaxSize().launcherGestures(onNextPage = { next++ }, onPreviousPage = { prev++ })) {
                    LetterIndexBar(letters, null, { selected += it }, Modifier.align(Alignment.CenterEnd))
                }
            }
        }
        compose.waitForIdle()
        val a = compose.onNodeWithContentDescription("Jump to letter A").fetchSemanticsNode().boundsInRoot.center
        val hash = compose.onNodeWithContentDescription("Jump to letter #").fetchSemanticsNode().boundsInRoot.center
        assertTrue(hash.y - a.y > 200f)
        compose.onRoot().performTouchInput { down(a); moveTo(hash); up() }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { down(hash); moveTo(a); up() }
        compose.waitForIdle()
        assertEquals(listOf('A', '#', '#', 'A'), selected)
        assertEquals(0, next)
        assertEquals(0, prev)
    }

    @Test
    fun ignoresSystemGestureInsets() {
        val letters = ('A'..'Z').toList() + '#'
        compose.activityRule.scenario.onActivity { WindowCompat.setDecorFitsSystemWindows(it.window, false) }
        compose.setContent {
            EInkTheme {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                    LetterIndexBar(letters, null, { selected += it })
                }
            }
        }
        compose.waitForIdle()
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemGestures(), Insets.of(51, 60, 51, 55))
                .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
        }
        compose.waitForIdle()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val first = compose.onNode(jump('A')).getUnclippedBoundsInRoot()
        val last = compose.onNode(jump('#')).getUnclippedBoundsInRoot()
        val density = compose.density
        fun gap(a: Dp, b: Dp) = with(density) { abs(a.roundToPx() - b.roundToPx()) }
        assertTrue("first slot top is ${gap(root.top, first.top)} px off", gap(root.top, first.top) <= 1)
        assertTrue("first slot right is ${gap(root.right, first.right)} px off", gap(root.right, first.right) <= 1)
        assertTrue("last slot bottom is ${gap(root.bottom, last.bottom)} px off", gap(root.bottom, last.bottom) <= 1)
    }
}
