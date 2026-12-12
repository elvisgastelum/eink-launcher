package com.elvisgastelum.einklauncher.ui.haptics

import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.HapticFeedback
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDot
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val CONTENT = "pageTickContent"

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class PagedScreenPageTickTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableIntStateOf(0)
    private var pages by mutableIntStateOf(1)
    private var strength by mutableStateOf(HapticFeedback.LIGHT)
    private val haptics = RecordingHaptics()
    private val requests = mutableListOf<Int>()

    private val light = pageTickFeedback(HapticFeedback.LIGHT)
    private val strong = pageTickFeedback(HapticFeedback.STRONG)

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

    /** Shows a PagedScreen; [provideSetting] false leaves LocalHapticFeedbackSetting at its default. [accept] false refuses page changes. */
    private fun show(
        pageCount: Int,
        startPage: Int = 0,
        initial: HapticFeedback = HapticFeedback.LIGHT,
        provideSetting: Boolean = true,
        accept: Boolean = true,
    ) {
        page = startPage
        pages = pageCount
        strength = initial
        compose.setContent {
            EInkTheme {
                val providers = if (provideSetting) {
                    arrayOf(LocalHaptics provides haptics, LocalHapticFeedbackSetting provides strength)
                } else {
                    arrayOf(LocalHaptics provides haptics)
                }
                CompositionLocalProvider(*providers) {
                    PagedScreen(
                        pageCount = pages,
                        currentPage = page,
                        onPageChange = {
                            requests += it
                            if (accept) page = it
                        },
                    ) { Box(Modifier.fillMaxSize().testTag(CONTENT)) }
                }
            }
        }
        settle()
    }

    private fun swipeBy(dy: Float) {
        compose.onNodeWithTag(CONTENT).performTouchInput {
            val start = Offset(100.dp.toPx(), 300.dp.toPx())
            swipe(start, start + Offset(0f, dy.dp.toPx()), durationMillis = 200)
        }
        settle()
    }

    private fun swipeUp() = swipeBy(-200f)

    private fun swipeDown() = swipeBy(200f)

    private fun tapDots() = compose.tapPageDots(::settle)

    @Test
    fun `a swipe up to the next page ticks once at the default Light strength`() {
        show(3, provideSetting = false)
        swipeUp()
        assertEquals(1, page)
        assertEquals(listOf(light), haptics.performed)
    }

    @Test
    fun `a swipe up to the next page ticks once`() {
        show(3)
        swipeUp()
        assertEquals(1, page)
        assertEquals(listOf(pageTickFeedback(HapticFeedback.LIGHT)), haptics.performed)
    }

    @Test
    fun `a swipe down to the previous page ticks once`() {
        show(3, startPage = 2)
        swipeDown()
        assertEquals(1, page)
        assertEquals(listOf(pageTickFeedback(HapticFeedback.LIGHT)), haptics.performed)
    }

    @Test
    fun `a tap on another page's dot opens it and ticks once`() {
        show(3)
        compose.tapPageDot(2, ::settle)
        assertEquals(2, page)
        assertEquals(listOf(light), haptics.performed)
    }

    @Test
    fun `a tap on the first dot from the last page opens it and ticks once`() {
        show(3, startPage = 2)
        compose.tapPageDot(0, ::settle)
        assertEquals(0, page)
        assertEquals(listOf(light), haptics.performed)
    }

    @Test
    fun `a tap on the current page's dot asks for nothing and gives no tick`() {
        show(3, startPage = 1)
        compose.tapPageDot(1, ::settle)
        assertEquals(1, page)
        assertEquals(emptyList<Int>(), requests)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `with Strong a tap on a dot performs one strong tick`() {
        show(4, initial = HapticFeedback.STRONG)
        compose.tapPageDot(3, ::settle)
        assertEquals(3, page)
        assertEquals(listOf(strong), haptics.performed)
    }

    @Test
    fun `two successive swipes give exactly two ticks`() {
        show(4)
        swipeUp()
        swipeUp()
        assertEquals(2, page)
        assertEquals(listOf(light, light), haptics.performed)
    }

    @Test
    fun `a swipe up on the last page changes nothing and gives no tick`() {
        show(3, startPage = 2)
        swipeUp()
        assertEquals(2, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `a swipe down on the first page changes nothing and gives no tick`() {
        show(3)
        swipeDown()
        assertEquals(0, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `opening the screen on the first page gives no tick`() {
        show(3)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `opening the screen on a later page gives no tick`() {
        show(3, startPage = 2)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `the screen clamping to fewer pages gives no tick`() {
        show(5, startPage = 4)
        pages = 2
        settle()
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `the caller setting its page directly gives no tick`() {
        show(5)
        page = 3
        settle()
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `with Off swipes and a dot tap still change the page and nothing is performed`() {
        show(4, initial = HapticFeedback.OFF)
        swipeUp()
        assertEquals(1, page)
        tapDots()
        assertEquals(2, page)
        swipeDown()
        assertEquals(1, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `with Strong a swipe performs one strong tick`() {
        show(3, initial = HapticFeedback.STRONG)
        swipeUp()
        assertEquals(1, page)
        assertEquals(listOf(pageTickFeedback(HapticFeedback.STRONG)), haptics.performed)
    }

    @Test
    fun `changing the setting from Light to Off while the screen is open takes effect on the next swipe`() {
        show(4)
        swipeUp()
        assertEquals(listOf(light), haptics.performed)
        strength = HapticFeedback.OFF
        settle()
        swipeUp()
        assertEquals(2, page)
        assertEquals(listOf(light), haptics.performed)
    }

    @Test
    fun `a swipe the caller refuses leaves the page and gives no tick`() {
        show(3, startPage = 1, accept = false)
        swipeUp()
        assertEquals("the page was asked for", listOf(2), requests)
        assertEquals(1, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `a dot tap the caller refuses leaves the page and gives no tick`() {
        show(3, startPage = 1, accept = false)
        tapDots()
        assertEquals("the page was asked for", listOf(2), requests)
        assertEquals(1, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `a tap on the last page's dot the caller refuses leaves the page and gives no tick`() {
        show(3, accept = false)
        compose.tapPageDot(2, ::settle)
        assertEquals(listOf(2), requests)
        assertEquals(0, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `a refused swipe never ticks for a page the caller moves to later`() {
        show(3, startPage = 1, accept = false)
        swipeUp()
        page = 2
        settle()
        assertEquals(2, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `a refused dot tap never ticks for a page the caller moves to later`() {
        show(3, startPage = 1, accept = false)
        tapDots()
        page = 2
        settle()
        assertEquals(2, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `a single page has no dots and a swipe gives no tick`() {
        show(1)
        assertFalse(compose.hasPageDots())
        swipeUp()
        swipeDown()
        assertEquals(0, page)
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun `the page tick feedback maps Off to none, Light to a segment tick and Strong to a long press`() {
        assertNull(pageTickFeedback(HapticFeedback.OFF))
        assertEquals(HapticFeedbackConstants.SEGMENT_TICK, pageTickFeedback(HapticFeedback.LIGHT))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, pageTickFeedback(HapticFeedback.STRONG))
        assertNotEquals(pageTickFeedback(HapticFeedback.LIGHT), strong)
    }
}
