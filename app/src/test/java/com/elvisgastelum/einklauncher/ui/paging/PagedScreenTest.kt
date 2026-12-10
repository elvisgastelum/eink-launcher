package com.elvisgastelum.einklauncher.ui.paging

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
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

    private fun show(
        pageCount: Int,
        startPage: Int = 0,
        withHandler: Boolean = false,
        insets: WindowInsets? = null,
    ) {
        page = startPage
        compose.setContent {
            EInkTheme {
                val onChange: (Int) -> Unit = {
                    changes += it
                    page = it
                }
                val handler: (() -> Unit)? = if (withHandler) ({ downOnFirst++ }) else null
                if (insets != null) {
                    PagedScreen(
                        pageCount = pageCount,
                        currentPage = page,
                        onPageChange = onChange,
                        onSwipeDownOnFirstPage = handler,
                        gestureInsets = insets,
                    ) { Box(Modifier.fillMaxSize().testTag(CONTENT)) }
                } else {
                    PagedScreen(
                        pageCount = pageCount,
                        currentPage = page,
                        onPageChange = onChange,
                        onSwipeDownOnFirstPage = handler,
                    ) { Box(Modifier.fillMaxSize().testTag(CONTENT)) }
                }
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
    fun `three pages show three 48 dp dots with the first selected`() {
        show(3)
        compose.onNodeWithTag("pageDot:0").assertIsSelected()
        compose.onNodeWithTag("pageDot:1").assertIsNotSelected()
        compose.onNodeWithTag("pageDot:2").assertIsNotSelected()
        compose.onNodeWithTag("pageDot:1").assertContentDescriptionEquals("Page 2 of 3")
        (0..2).forEach {
            compose.onNodeWithTag("pageDot:$it").assertHeightIsEqualTo(48.dp).assertWidthIsEqualTo(48.dp)
        }
        assertEquals(3, visibleDots(3).size)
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
    fun `dots stay inside the gesture insets`() {
        show(30, insets = WindowInsets(left = 0.dp, top = 32.dp, right = 40.dp, bottom = 32.dp))
        val root = compose.onNodeWithTag("pagedScreen").getBoundsInRoot()
        val visible = visibleDots(30)
        visible.forEach {
            val bounds = compose.onNodeWithTag("pageDot:$it").getBoundsInRoot()
            assertTrue(bounds.right <= root.right - 40.dp)
        }
        assertTrue(compose.onNodeWithTag("pageDot:${visible.min()}").getBoundsInRoot().top >= 32.dp)
        assertTrue(compose.onNodeWithTag("pageDot:${visible.max()}").getBoundsInRoot().bottom <= root.bottom - 32.dp)
    }

    private companion object {
        const val CONTENT = "content"
    }
}
