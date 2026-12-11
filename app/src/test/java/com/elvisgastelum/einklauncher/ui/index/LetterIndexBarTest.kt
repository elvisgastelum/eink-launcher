package com.elvisgastelum.einklauncher.ui.index

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    private fun slot(letter: Char) = compose.onNode(jump(letter)).fetchSemanticsNode().boundsInRoot

    private fun letterStyle(letter: Char): TextStyle {
        val node = compose.onNode(
            hasText(letter.toString()) and hasAnyAncestor(jump(letter)) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first().layoutInput.style
    }

    private fun assertNear(message: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$message: expected $expected (+/- $tolerance) but was $actual", abs(expected - actual) <= tolerance)
    }

    private fun showTopEnd(letters: List<Char>, firstRowHeight: Dp = 0.dp) {
        compose.setContent {
            EInkTheme {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                    LetterIndexBar(letters, null, { selected += it }, firstRowHeight = firstRowHeight)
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
    fun lettersAreBoldAndTheCurrentLetterIsBlackAndLarger() {
        show(listOf('A', 'C', '#'), current = 'C')
        listOf('A', '#').forEach { letter ->
            val style = letterStyle(letter)
            assertEquals("$letter weight: expected Bold but was ${style.fontWeight}", FontWeight.Bold, style.fontWeight)
            assertEquals("$letter size: expected 16.sp but was ${style.fontSize}", 16.sp, style.fontSize)
        }
        val current = letterStyle('C')
        assertEquals("C weight: expected Black but was ${current.fontWeight}", FontWeight.Black, current.fontWeight)
        assertEquals("C size: expected 24.sp but was ${current.fontSize}", 24.sp, current.fontSize)
    }

    @Test
    fun lettersFormATightColumnFromTheTop() {
        showTopEnd(listOf('A', 'C', '#'))
        val rootTop = compose.onRoot().fetchSemanticsNode().boundsInRoot.top
        val slotPx = with(compose.density) { 24.dp.toPx() }
        val a = slot('A')
        val c = slot('C')
        val hash = slot('#')
        listOf('A' to a, 'C' to c, '#' to hash).forEach { (letter, bounds) ->
            assertNear("$letter slot height", slotPx, bounds.height, 1f)
        }
        assertNear("A top vs root top", rootTop, a.top, 1f)
        assertNear("C top vs A bottom", a.bottom, c.top, 1f)
        assertNear("# top vs C bottom", c.bottom, hash.top, 1f)
    }

    @Test
    fun firstLetterIsCentredOnTheFirstRow() {
        showTopEnd(listOf('A', 'C', '#'), firstRowHeight = 52.dp)
        val rootTop = compose.onRoot().fetchSemanticsNode().boundsInRoot.top
        val a = slot('A')
        val density = compose.density
        assertNear("A slot centre below root top", rootTop + with(density) { 26.dp.toPx() }, a.center.y, 1f)
        assertNear("A slot height", with(density) { 24.dp.toPx() }, a.height, 1f)
    }

    @Test
    fun aTouchAboveTheFirstLetterSelectsIt() {
        showTopEnd(listOf('A', 'C', '#'), firstRowHeight = 52.dp)
        val x = slot('A').center.x
        val y = with(compose.density) { 2.dp.toPx() }
        compose.onRoot().performTouchInput { click(Offset(x, y)) }
        compose.waitForIdle()
        assertEquals(listOf('A'), selected)
    }

    @Test
    fun aSwipeBelowTheColumnReachesTheParent() {
        var next = 0
        var prev = 0
        compose.setContent {
            EInkTheme {
                Box(
                    Modifier.fillMaxSize().launcherGestures(onNextPage = { next++ }, onPreviousPage = { prev++ }),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    LetterIndexBar(listOf('A', 'C', '#'), null, { selected += it })
                }
            }
        }
        compose.waitForIdle()
        val x = slot('A').center.x
        val bottom = compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val density = compose.density
        val from = Offset(x, bottom - with(density) { 60.dp.toPx() })
        val to = Offset(x, bottom - with(density) { 360.dp.toPx() })
        compose.onRoot().performTouchInput { swipe(from, to, durationMillis = 200) }
        compose.waitForIdle()
        assertEquals("next page calls", 1, next)
        assertEquals("previous page calls", 0, prev)
        assertTrue("no letter selected, got $selected", selected.isEmpty())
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
            val textNode = compose.onNode(hasText(letter.toString()) and hasAnyAncestor(jump(letter)), useUnmergedTree = true)
                .fetchSemanticsNode()
            val text = textNode.boundsInRoot
            val results = mutableListOf<TextLayoutResult>()
            textNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val layout = results.first()
            if (slot.left < root.left || slot.top < root.top - 0.5f || slot.right > root.right || slot.bottom > root.bottom + 0.5f) {
                failures += "OUTSIDE ROOT $letter: $slot vs $root"
            }
            if (slot.width < minWidth - 0.5f) failures += "NARROW $letter: ${slot.width}"
            // A letter keeps the font's own height (the current one may reach past its slot by the font's padding), so it
            // must be laid out whole, as wide as its slot at most, and centred on it.
            if (layout.size.height < layout.multiParagraph.height || layout.multiParagraph.didExceedMaxLines) {
                failures += "CUT $letter: ${layout.size} vs paragraph height ${layout.multiParagraph.height}"
            }
            if (text.left < slot.left - 0.5f || text.right > slot.right + 0.5f) failures += "WIDER THAN SLOT $letter: $text vs $slot"
            if (abs(text.center.y - slot.center.y) > 1f) failures += "OFF CENTRE $letter: $text vs $slot"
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
        val letters = ('A'..'L').toList()
        compose.setContent {
            EInkTheme {
                Box(Modifier.fillMaxSize().launcherGestures(onNextPage = { next++ }, onPreviousPage = { prev++ })) {
                    LetterIndexBar(letters, null, { selected += it }, Modifier.align(Alignment.CenterEnd))
                }
            }
        }
        compose.waitForIdle()
        val a = compose.onNodeWithContentDescription("Jump to letter A").fetchSemanticsNode().boundsInRoot.center
        val hash = compose.onNodeWithContentDescription("Jump to letter L").fetchSemanticsNode().boundsInRoot.center
        assertTrue(hash.y - a.y > 200f)
        compose.onRoot().performTouchInput { down(a); moveTo(hash); up() }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { down(hash); moveTo(a); up() }
        compose.waitForIdle()
        assertEquals(listOf('A', 'L', 'L', 'A'), selected)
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
