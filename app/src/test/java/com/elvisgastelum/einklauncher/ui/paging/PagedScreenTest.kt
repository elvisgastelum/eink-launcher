package com.elvisgastelum.einklauncher.ui.paging

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class PagedScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableIntStateOf(0)
    private var pages by mutableIntStateOf(1)
    private var textSize by mutableStateOf(TextSize.M)
    private val changes = mutableListOf<Int>()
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

    private fun px(dp: Float): Float = with(compose.density) { dp.dp.toPx() }

    private fun show(
        pageCount: Int,
        startPage: Int = 0,
        direction: LayoutDirection = LayoutDirection.Ltr,
        content: @Composable BoxScope.(page: Int) -> Unit = { Box(Modifier.fillMaxSize().testTag(CONTENT)) },
    ) {
        page = startPage
        pages = pageCount
        compose.setContent {
            EInkTheme(textSize = textSize) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(Modifier.fillMaxSize().background(EInkTheme.colors.background)) {
                        PagedScreen(
                            pageCount = pages,
                            currentPage = page,
                            onPageChange = {
                                changes += it
                                page = it
                            },
                            content = content,
                        )
                    }
                }
            }
        }
        settle()
    }

    private fun bounds(tag: String): Rect = with(compose.density) {
        val b = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        Rect(b.left.toPx(), b.top.toPx(), b.right.toPx(), b.bottom.toPx())
    }

    private fun screen(): Rect = bounds("pagedScreen")

    private fun strip(): Rect = bounds(PAGE_DOTS_TAG)

    private fun dot(page: Int): Rect = bounds(pageDotTag(page))

    private fun swipeContent(dy: Float) {
        compose.onNodeWithTag(CONTENT).performTouchInput {
            val start = Offset(px(100f), px(300f))
            swipe(start, start + Offset(0f, px(dy)), durationMillis = 200)
        }
        settle()
    }

    @Test
    fun `a single page draws no dots`() {
        show(1)
        assertFalse(compose.hasPageDots())
        assertEquals(emptyList<Int>(), compose.shownPageDots())
    }

    @Test
    fun `the dot measures follow the favorites text size as the design README sets them`() {
        // Side 0.375 x, corner 1/3 of the side, outline 0.2 x the side, centre to centre 1.8 x the side in whole dp.
        val expected = mapOf(
            28f to listOf(10.5f, 3.5f, 2.1f, 19f),
            32f to listOf(12f, 4f, 2.4f, 22f),
            36f to listOf(13.5f, 4.5f, 2.7f, 24f),
            44f to listOf(16.5f, 5.5f, 3.3f, 30f),
        )
        expected.forEach { (size, values) ->
            val style = pageDotStyle(size)
            val actual = listOf(style.side, style.corner, style.outline, style.pitch).map { it.value }
            values.zip(actual).forEach { (want, got) -> assertEquals("text size $size sp", want, got, 0.01f) }
        }
    }

    @Test
    fun `at S M L and XL the dots are rounded squares of the README size and pitch 16 dp in from the right edge`() {
        show(3)
        DOTS.forEach { (size, side, pitch) ->
            textSize = size
            settle()
            val screen = screen()
            (0..2).forEach { index ->
                val dot = dot(index)
                assertEquals("$size dot $index width", px(side), dot.width, 1f)
                assertEquals("$size dot $index height", px(side), dot.height, 1f)
                assertEquals("$size dot $index right edge", screen.right - px(16f), dot.right, 1f)
            }
            assertEquals("$size centre to centre", px(pitch), dot(1).center.y - dot(0).center.y, 1f)
            assertEquals("$size centre to centre", px(pitch), dot(2).center.y - dot(1).center.y, 1f)
            assertEquals("$size group centred on the paged area", screen.center.y, dot(1).center.y, 1f)
        }
    }

    @Test
    fun `the strip is one 48 dp wide target at the right edge as tall as the group and at least 48 dp`() {
        show(2)
        DOTS.forEach { (size, side, pitch) ->
            textSize = size
            settle()
            val screen = screen()
            val strip = strip()
            assertEquals("$size strip right", screen.right, strip.right, 0.5f)
            assertEquals("$size strip width", px(48f), strip.width, 0.5f)
            // Two dots are shorter than the touch minimum at every size.
            assertTrue("$size two dots ${pitch + side} dp", pitch + side < 48f)
            assertEquals("$size strip height", px(48f), strip.height, 1f)
            assertEquals("$size strip centred", screen.center.y, strip.center.y, 1f)
        }
    }

    @Test
    fun `with many dots the strip is as tall as the group`() {
        show(6)
        DOTS.forEach { (size, side, pitch) ->
            textSize = size
            settle()
            val strip = strip()
            val group = dot(5).bottom - dot(0).top
            assertEquals("$size group", px(5 * pitch + side), group, 1.5f)
            assertEquals("$size strip height", group, strip.height, 1.5f)
            assertTrue("$size dots inside the strip", dot(0).top >= strip.top - 0.5f && dot(5).bottom <= strip.bottom + 0.5f)
        }
    }

    @Test
    fun `tapping a dot opens that dot's page`() {
        show(5)
        listOf(3, 1, 4, 0).forEach { target ->
            compose.tapPageDot(target, ::settle)
            assertEquals(target, page)
        }
        assertEquals(listOf(3, 1, 4, 0), changes)
        compose.assertPageDotsShow(0, 5)
    }

    @Test
    fun `tapping the current page's dot does nothing`() {
        show(3, startPage = 1)
        compose.tapPageDot(1, ::settle)
        assertEquals(emptyList<Int>(), changes)
        assertEquals(1, page)
    }

    @Test
    fun `the strip has one band per dot reaching halfway to the next dot and the first and last reach its ends`() {
        show(3, startPage = 1)
        val strip = strip()
        val x = strip.left + px(2f)
        val mid01 = (dot(0).center.y + dot(1).center.y) / 2
        val mid12 = (dot(1).center.y + dot(2).center.y) / 2
        listOf(
            strip.top + px(1f),
            mid01 + px(2f),
            mid12 + px(2f),
            mid12 - px(2f),
            mid01 - px(2f),
            strip.bottom - px(1f),
        ).forEach { y ->
            compose.onRoot().performTouchInput { click(Offset(x, y)) }
            settle()
        }
        assertEquals(listOf(0, 1, 2, 1, 0, 2), changes)
    }

    @Test
    fun `with two dots the first and last bands reach the ends of a 48 dp strip`() {
        show(2, startPage = 1)
        val strip = strip()
        assertEquals(px(48f), strip.height, 0.5f)
        assertTrue("strip is taller than the dots", strip.height > dot(1).bottom - dot(0).top)
        val x = strip.left + px(2f)
        compose.onRoot().performTouchInput { click(Offset(x, strip.top + px(1f))) }
        settle()
        assertEquals(0, page)
        compose.onRoot().performTouchInput { click(Offset(x, strip.bottom - px(1f))) }
        settle()
        assertEquals(1, page)
        assertEquals(listOf(0, 1), changes)
    }

    @Test
    fun `TalkBack reads and activates each dot as Page n of N and the strip says the open page`() {
        show(3)
        compose.onNodeWithTag(PAGE_DOTS_TAG).assertContentDescriptionEquals("Page 1 of 3")
        for (k in 1..3) {
            compose.onNode(hasContentDescription("Page $k of 3") and hasClickAction())
                .assertExists()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }
        compose.onNode(hasContentDescription("Page 3 of 3") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals(listOf(2), changes)
        compose.onNodeWithTag(PAGE_DOTS_TAG).assertContentDescriptionEquals("Page 3 of 3")

        compose.onNode(hasContentDescription("Page 3 of 3") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals(listOf(2), changes)
    }

    @Test
    @Config(qualifiers = "+xxhdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the current page is filled and the others outlined as rounded squares of the same size at M`() {
        // At 3 px per dp the M dot is 36 px, its corner 12 px and its outline 7.2 px.
        show(3)
        val strip = strip()
        val image = compose.onNodeWithTag(PAGE_DOTS_TAG).captureToImage().toPixelMap()
        fun dark(mark: Rect, x: Int, y: Int): Boolean {
            val color = image[(mark.left - strip.left).toInt() + x, (mark.top - strip.top).toInt() + y]
            return color.alpha > 0.5f && color.red < 0.5f
        }
        val filled = dot(0)
        val outlined = dot(1)
        assertEquals(36f, filled.width, 0.5f)
        assertEquals(filled.width, outlined.width, 0.5f)

        assertTrue("filled centre", dark(filled, 18, 18))
        assertTrue("filled near the corner, inside a 12 px radius", dark(filled, 5, 3))
        assertFalse("filled corner is rounded", dark(filled, 2, 2))

        assertFalse("outlined centre is empty", dark(outlined, 18, 18))
        assertFalse("outlined corner is rounded", dark(outlined, 2, 2))
        assertTrue("outline near the corner, inside a 12 px radius", dark(outlined, 5, 3))
        val outline = (0 until 18).takeWhile { dark(outlined, it, 18) }.size
        assertTrue("outline is $outline px, 2.4 dp is 7.2 px", outline in 7..8)
    }

    @Test
    fun `paged text ends where the strip begins and at least 15 dp before the dots at every text size`() {
        show(4) {
            Column(Modifier.fillMaxSize().padding(MARGIN.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth().pagedText()) {
                    Text(LONG_TEXT, Modifier.fillMaxSize().testTag(TEXT))
                }
            }
        }
        DOTS.forEach { (size, side, _) ->
            textSize = size
            settle()
            val text = bounds(TEXT)
            assertEquals("$size text end", screen().right - px(48f), text.right, 0.5f)
            assertEquals("$size strip begins where the text ends", text.right, strip().left, 0.5f)
            assertTrue("$size gap to the dots", dot(0).left - text.right >= px(15f) - 0.5f)
            assertEquals("$size gap to the dots", px(48f - 16f - side), dot(0).left - text.right, 1f)
            assertEquals("$size texts level with the dots", 1, compose.assertTextClearsPageDots())
        }
    }

    @Test
    fun `the dots stay level with the paged text so a window keeps them below a header`() {
        show(60) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(200.dp).testTag(HEADER))
                Box(Modifier.weight(1f).fillMaxWidth().pagedText())
            }
        }
        DOTS.forEach { (size, side, pitch) ->
            textSize = size
            settle()
            val screen = screen()
            val strip = strip()
            assertEquals("$size strip centred on the paged area", screen.center.y, strip.center.y, 1f)
            assertTrue("$size strip top ${strip.top} under the header", strip.top >= bounds(HEADER).bottom - 0.5f)
            // Centred at 320 dp and level with the text from 200 dp: 240 dp of height for the dots.
            val fitting = ((240f - side) / pitch).toInt() + 1
            assertEquals("$size dots shown", fitting, compose.shownPageDots().size)
        }
    }

    @Test
    fun `paged text ends 48 dp from the edge with one page as with several so pages never reflow`() {
        show(1) {
            Column(Modifier.fillMaxSize().padding(MARGIN.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth().pagedText().testTag(TEXT))
            }
        }
        assertFalse(compose.hasPageDots())
        assertEquals(screen().right - px(48f), bounds(TEXT).right, 0.5f)
        pages = 2
        settle()
        assertTrue(compose.hasPageDots())
        assertEquals(screen().right - px(48f), bounds(TEXT).right, 0.5f)
    }

    @Test
    fun `in a right-to-left language the strip and the dots sit at the left edge and the text ends before them`() {
        show(3, direction = LayoutDirection.Rtl) {
            Column(Modifier.fillMaxSize().padding(MARGIN.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth().pagedText()) {
                    Text(LONG_TEXT, Modifier.fillMaxSize().testTag(TEXT))
                }
            }
        }
        val screen = screen()
        val strip = strip()
        assertEquals(screen.left, strip.left, 0.5f)
        assertEquals(px(48f), strip.width, 0.5f)
        (0..2).forEach { assertEquals("dot $it left edge", screen.left + px(16f), dot(it).left, 1f) }
        assertEquals(strip.right, bounds(TEXT).left, 0.5f)
        compose.tapPageDots(::settle)
        assertEquals(listOf(1), changes)
    }

    @Test
    fun `a short paged text area still gets a whole 48 dp strip that turns the page`() {
        show(5) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(100.dp))
                // Ends at 140 dp, above the 320 dp centre the dots are drawn on.
                Box(Modifier.fillMaxWidth().height(40.dp).pagedText())
            }
        }
        val strip = strip()
        assertEquals(px(48f), strip.width, 0.5f)
        assertTrue("strip ${strip.height} px tall", strip.height >= px(48f) - 0.5f)
        compose.tapPageDots(::settle)
        assertEquals(listOf(1), changes)
    }

    @Test
    fun `tapping row text beside the dots opens the row and tapping the strip beside a dot opens its page`() {
        show(2) {
            Box(Modifier.fillMaxSize().padding(end = MARGIN.dp)) {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .pagedText()
                        .height(96.dp)
                        .testTag(ROW)
                        .noMotionClickable { rowClicks++ },
                )
            }
        }
        val row = bounds(ROW)
        val strip = strip()
        assertEquals(strip.left, row.right, 0.5f)

        compose.onRoot().performTouchInput { click(Offset(row.right - px(2f), strip.center.y)) }
        settle()
        assertEquals(1, rowClicks)
        assertEquals(emptyList<Int>(), changes)

        compose.onRoot().performTouchInput { click(Offset(strip.left + px(2f), dot(1).center.y)) }
        settle()
        assertEquals(listOf(1), changes)
        assertEquals(1, rowClicks)
    }

    @Test
    fun `30 pages show a window of dots that fits the height and a tapped dot opens its own page`() {
        show(30)
        val initial = compose.shownPageDots()
        // 640 dp holds (640 - 12) / 22 + 1 = 29 dots of the M size.
        assertEquals(29, initial.size)
        assertEquals(0, initial.first())
        val seen = initial.toMutableSet()
        repeat(29) {
            compose.tapPageDots(::settle)
            seen += compose.shownPageDots()
        }
        assertEquals(29, page)
        assertEquals((0..29).toSet(), seen)
        assertEquals((1..29).toList(), changes)
        assertEquals((1..29).toList(), compose.shownPageDots())
        compose.tapPageDot(1, ::settle)
        assertEquals(1, page)
        assertEquals((0..28).toList(), compose.shownPageDots())
        compose.tapPageDot(28, ::settle)
        assertEquals(28, page)
        assertTrue(strip().height <= screen().height)
    }

    @Test
    fun `swipes turn pages through the arbiter and stop at the ends`() {
        show(3)
        swipeContent(-80f)
        assertEquals(listOf(1), changes)
        swipeContent(80f)
        assertEquals(listOf(1, 0), changes)
        swipeContent(80f)
        assertEquals(listOf(1, 0), changes)
        page = 2
        settle()
        swipeContent(-80f)
        assertEquals(listOf(1, 0), changes)
    }

    @Test
    fun `swipe down on the first page does nothing`() {
        show(3)
        swipeContent(80f)
        assertEquals(0, page)
        assertEquals(emptyList<Int>(), changes)
    }

    @Test
    fun `the strip ignores system gesture insets and sits at the right edge`() {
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
        val gap = with(compose.density) { root.right.toPx() } - strip().right
        assertTrue("strip right edge is $gap px inside the root", abs(gap) <= 1f)
    }

    private data class Dots(val size: TextSize, val side: Float, val pitch: Float)

    private companion object {
        const val CONTENT = "content"
        const val HEADER = "header"
        const val ROW = "row"
        const val TEXT = "text"

        /** The screen's side margin, EInkTheme.spacing.M. */
        const val MARGIN = 16

        /** The README's dot side and centre-to-centre distance at each text size, in dp. */
        val DOTS = listOf(
            Dots(TextSize.S, 10.5f, 19f),
            Dots(TextSize.M, 12f, 22f),
            Dots(TextSize.L, 13.5f, 24f),
            Dots(TextSize.XL, 16.5f, 30f),
        )

        val LONG_TEXT = "Paged text runs to the end of its area on every line, ".repeat(12)
    }
}
