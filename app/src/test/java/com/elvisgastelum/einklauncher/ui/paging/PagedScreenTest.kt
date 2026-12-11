package com.elvisgastelum.einklauncher.ui.paging

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class PagedScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableIntStateOf(0)
    private val changes = mutableListOf<Int>()
    private var downOnFirst = 0
    private var rowClicks = 0

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    private fun settle() {
        // Two rounds: a state change made by a click needs a second frame to reach the semantics tree.
        repeat(2) {
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
    }

    private fun px(dp: Int): Float = with(compose.density) { dp.dp.toPx() }

    private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }

    private fun show(
        pageCount: Int,
        startPage: Int = 0,
        withHandler: Boolean = false,
        content: @Composable BoxScope.(page: Int) -> Unit = { Box(Modifier.fillMaxSize().testTag(CONTENT)) },
    ) {
        page = startPage
        compose.setContent {
            EInkTheme {
                val onChange: (Int) -> Unit = {
                    changes += it
                    page = it
                }
                val handler: (() -> Unit)? = if (withHandler) ({ downOnFirst++ }) else null
                PagedScreen(
                    pageCount = pageCount,
                    currentPage = page,
                    onPageChange = onChange,
                    onSwipeDownOnFirstPage = handler,
                    content = content,
                )
            }
        }
        settle()
    }

    private fun swipeContent(dyDp: Int) {
        compose.onNodeWithTag(CONTENT).performTouchInput {
            val start = Offset(px(100), px(300))
            swipe(start, start + Offset(0f, px(dyDp)), durationMillis = 200)
        }
        settle()
    }

    private fun visibleDots(count: Int): List<Int> = (0 until count).filter {
        compose.onAllNodesWithTag("pageDot:$it").fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `a single page shows no dots`() {
        show(1)
        assertTrue(compose.onAllNodesWithTag("pageDot:0").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithTag("pageDots").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `three pages show three 48 dp tall dots as wide as the right margin with the first selected`() {
        show(3)
        compose.onNodeWithTag("pageDot:0").assertIsSelected()
        compose.onNodeWithTag("pageDot:1").assertIsNotSelected()
        compose.onNodeWithTag("pageDot:2").assertIsNotSelected()
        compose.onNodeWithTag("pageDot:1").assertContentDescriptionEquals("Page 2 of 3")
        (0..2).forEach {
            compose.onNodeWithTag("pageDot:$it").assertHeightIsEqualTo(48.dp).assertWidthIsEqualTo(MARGIN)
        }
        assertEquals(3, visibleDots(3).size)
    }

    @Test
    fun `one page keeps the content at the full width`() {
        show(1)
        val screen = compose.onNodeWithTag("pagedScreen").getUnclippedBoundsInRoot()
        val content = compose.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot()
        assertEquals(screen.left.value, content.left.value, 0.5f)
        assertEquals(screen.right.value, content.right.value, 0.5f)
        assertEquals(360f, (content.right - content.left).value, 0.5f)
    }

    @Test
    fun `two pages keep the content at the full width and draw the dots in the right margin`() {
        show(2) {
            Box(Modifier.fillMaxSize().testTag(CONTENT)) {
                Box(Modifier.fillMaxSize().padding(end = MARGIN).testTag(PADDED))
            }
        }
        val screen = compose.onNodeWithTag("pagedScreen").getUnclippedBoundsInRoot()
        val content = compose.onNodeWithTag(CONTENT).getUnclippedBoundsInRoot()
        val padded = compose.onNodeWithTag(PADDED).getUnclippedBoundsInRoot()
        assertEquals(screen.left.value, content.left.value, 0.5f)
        assertEquals(screen.right.value, content.right.value, 0.5f)
        assertEquals(360f, (content.right - content.left).value, 0.5f)
        (0..1).forEach {
            val dot = compose.onNodeWithTag("pageDot:$it").getUnclippedBoundsInRoot()
            assertEquals(screen.right.value, dot.right.value, 0.5f)
            assertEquals((screen.right - MARGIN).value, dot.left.value, 0.5f)
            assertEquals(48f, (dot.bottom - dot.top).value, 0.5f)
            assertTrue("padded ${padded.right} ends inside the margin at ${dot.left}", padded.right.value <= dot.left.value + 0.5f)
        }
    }

    @Test
    fun `each dot is drawn with its centre 14 dp from the right edge, as the design draws it`() {
        // The design draws every page dot's centre 20.5 px from the edge of its 600 px wide sketch of the 720 px
        // phone: 24.6 px there, 14 dp at 276 dpi. The tap target stays in the 16 dp margin.
        show(3)
        val screen = compose.onNodeWithTag("pagedScreen").getUnclippedBoundsInRoot()
        (0..2).forEach {
            val mark = compose.onNodeWithTag("pageDotMark:$it", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val target = compose.onNodeWithTag("pageDot:$it").getUnclippedBoundsInRoot()
            assertEquals("dot $it centre", (screen.right - 14.dp).value, ((mark.left + mark.right) / 2).value, 0.5f)
            assertEquals("dot $it size", 8f, (mark.right - mark.left).value, 0.5f)
            assertEquals((target.top + target.bottom).value / 2, ((mark.top + mark.bottom) / 2).value, 0.5f)
            assertEquals(screen.right.value, target.right.value, 0.5f)
            assertEquals((screen.right - MARGIN).value, target.left.value, 0.5f)
        }
    }

    @Test
    fun `tapping row text next to a dot opens the row and tapping the dot turns the page`() {
        show(2) {
            Box(Modifier.fillMaxSize().padding(end = MARGIN)) {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .height(96.dp)
                        .testTag(ROW)
                        .noMotionClickable { rowClicks++ },
                )
            }
        }
        val row = compose.onNodeWithTag(ROW).getUnclippedBoundsInRoot()
        val dot0 = compose.onNodeWithTag("pageDot:0").getUnclippedBoundsInRoot()
        val dot1 = compose.onNodeWithTag("pageDot:1").getUnclippedBoundsInRoot()

        compose.onRoot().performTouchInput {
            click(Offset(px(row.right - 2.dp), px((dot0.top + dot0.bottom) / 2)))
        }
        settle()
        assertEquals(1, rowClicks)
        assertEquals(emptyList<Int>(), changes)

        compose.onRoot().performTouchInput {
            click(Offset(px(dot1.left + 2.dp), px((dot1.top + dot1.bottom) / 2)))
        }
        settle()
        assertEquals(listOf(1), changes)
        assertEquals(1, rowClicks)

        compose.onNodeWithTag("pageDot:0").performClick()
        settle()
        assertEquals(listOf(1, 0), changes)
        assertEquals(1, rowClicks)
    }

    @Test
    fun `tapping a dot jumps once and tapping the current dot does nothing`() {
        show(3)
        compose.onNodeWithTag("pageDot:2").performClick()
        settle()
        assertEquals(listOf(2), changes)
        
        compose.onNodeWithTag("pageDot:2").assertIsSelected()
        compose.onNodeWithTag("pageDot:2").performClick()
        settle()
        assertEquals(listOf(2), changes)
    }

    @Test
    fun `30 pages stay reachable through a window of dots`() {
        show(30)
        val initial = visibleDots(30)
        assertTrue(initial.size < 30)
        val reached = mutableSetOf(0)
        val seenDots = mutableSetOf<Int>().apply { addAll(initial) }
        var taps = 0
        while (page != 29 && taps < 30) {
            val target = visibleDots(30).max()
            compose.onNodeWithTag("pageDot:$target").performClick()
            settle()
            reached += page
            seenDots += visibleDots(30)
            taps++
        }
        assertEquals(29, page)
        assertTrue(taps <= 30)
        // Every page is reachable: from the last page, tap each visible dot downwards too.
        while (page != 0 && taps < 60) {
            val target = visibleDots(30).min()
            compose.onNodeWithTag("pageDot:$target").performClick()
            settle()
            reached += page
            seenDots += visibleDots(30)
            taps++
        }
        assertEquals(0, page)
        assertTrue(reached.contains(29) && reached.contains(0))
        assertTrue(taps <= 60)
        assertEquals((0..29).toSet(), seenDots)
        val screen = compose.onNodeWithTag("pagedScreen").getBoundsInRoot()
        assertTrue((visibleDots(30).size * 48).dp <= screen.bottom - screen.top)
    }

    @Test
    fun `swipes turn pages through the arbiter and stop at the ends`() {
        show(3)
        swipeContent(-80)
        assertEquals(listOf(1), changes)
        swipeContent(80)
        assertEquals(listOf(1, 0), changes)
        swipeContent(80)
        assertEquals(listOf(1, 0), changes)
        page = 2
        settle()
        swipeContent(-80)
        assertEquals(listOf(1, 0), changes)
    }

    @Test
    fun `swipe down on the first page calls the optional handler only`() {
        show(3, withHandler = true)
        swipeContent(80)
        assertEquals(1, downOnFirst)
        assertEquals(emptyList<Int>(), changes)
    }

    @Test
    fun `dots ignore system gesture insets and sit at the right edge`() {
        show(30)
        compose.activityRule.scenario.onActivity { WindowCompat.setDecorFitsSystemWindows(it.window, false) }
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemGestures(), Insets.of(51, 60, 51, 55))
                .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
        }
        settle()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val dot = compose.onNodeWithTag("pageDot:0").getUnclippedBoundsInRoot()
        val density = compose.density
        val gap = with(density) { (root.right - dot.right).roundToPx() }
        assertTrue("dot right edge is $gap px inside the root", abs(gap) <= 1)
    }

    private companion object {
        const val CONTENT = "content"
        const val PADDED = "padded"
        const val ROW = "row"

        /** The screen edge margin, EInkTheme.spacing.M, which the page dots occupy. */
        val MARGIN = 16.dp
    }
}
