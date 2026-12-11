package com.elvisgastelum.einklauncher.ui.gestures

import androidx.activity.ComponentActivity
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class LauncherGesturesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()

    private val actions = LauncherGestureActions(
        onSwipeLeftToRight = { events += "ltr" },
        onSwipeRightToLeft = { events += "rtl" },
        onDoubleTap = { events += "double" },
    )

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun px(dp: Int): Float = with(compose.density) { dp.dp.toPx() }

    @Composable
    private fun Screen(extra: @Composable () -> Unit = {}) {
        Box(
            Modifier
                .fillMaxSize()
                .testTag(SCREEN)
                .launcherGestures(
                    onNextPage = { events += "next" },
                    onPreviousPage = { events += "previous" },
                    onLongPress = { events += "long" },
                ),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .testTag(ROW)
                    .noMotionClickable(role = Role.Button) { events += "row" },
            )
            extra()
        }
    }

    private fun show(provide: Boolean = true, content: @Composable () -> Unit = { Screen() }) {
        compose.setContent {
            EInkTheme {
                if (provide) ProvideLauncherGestures(actions, content) else content()
            }
        }
        settle()
    }

    /** Drags from the empty-space point (180dp, 400dp) by the given dp amounts. */
    private fun dragEmpty(dxDp: Int, dyDp: Int) {
        compose.onNodeWithTag(SCREEN).performTouchInput {
            val start = Offset(px(180), px(400))
            swipe(start, start + Offset(px(dxDp), px(dyDp)), durationMillis = 200)
        }
        settle()
    }

    @Test
    fun `a drag of 60 dp in each direction calls exactly one matching handler`() {
        show()
        dragEmpty(0, -60)
        dragEmpty(0, 60)
        dragEmpty(60, 0)
        dragEmpty(-60, 0)
        assertEquals(listOf("next", "previous", "ltr", "rtl"), events)
    }

    @Test
    fun `a drag of 40 dp in each direction calls nothing`() {
        show()
        dragEmpty(0, -40)
        dragEmpty(0, 40)
        dragEmpty(40, 0)
        dragEmpty(-40, 0)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `a diagonal drag follows the dominant axis only`() {
        show()
        dragEmpty(70, 30)
        assertEquals(listOf("ltr"), events)
    }

    @Test
    fun `a swipe starting on a clickable row is recognised and does not click it`() {
        show()
        compose.onNodeWithTag(ROW).performTouchInput {
            val start = center
            swipe(start, start + Offset(0f, -px(60)), durationMillis = 200)
        }
        settle()
        compose.onNodeWithTag(ROW).performTouchInput {
            val start = center
            swipe(start, start + Offset(px(60), 0f), durationMillis = 200)
        }
        settle()
        assertEquals(listOf("next", "ltr"), events)
    }

    @Test
    fun `double tap on empty space calls its handler`() {
        show()
        compose.onNodeWithTag(SCREEN).performTouchInput { doubleClick(Offset(px(180), px(400))) }
        settle()
        assertEquals(listOf("double"), events)
    }

    @Test
    fun `long press on empty space calls its handler`() {
        show()
        compose.onNodeWithTag(SCREEN).performTouchInput { longClick(Offset(px(180), px(400))) }
        settle()
        assertEquals(listOf("long"), events)
    }

    @Test
    fun `double tap and long press on a clickable row call neither handler`() {
        show()
        compose.onNodeWithTag(ROW).performTouchInput { doubleClick() }
        settle()
        assertEquals(listOf("row", "row"), events)
        events.clear()
        compose.onNodeWithTag(ROW).performTouchInput { longClick() }
        settle()
        assertEquals(false, events.contains("long"))
        assertEquals(listOf("row"), events)
    }

    @Test
    fun `a row tap fires on finger up without advancing the clock`() {
        show()
        compose.onNodeWithTag(ROW).performTouchInput {
            down(center)
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("row"), events)
    }

    @Test
    fun `handlers provided once above two screens reach both`() {
        show {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(200.dp).testTag("a").launcherGestures())
                Box(Modifier.fillMaxWidth().height(200.dp).testTag("b").launcherGestures())
            }
        }
        listOf("a", "b").forEach { tag ->
            compose.onNodeWithTag(tag).performTouchInput {
                swipe(center, center + Offset(px(60), 0f), durationMillis = 200)
            }
            settle()
        }
        assertEquals(listOf("ltr", "ltr"), events)
    }

    @Test
    fun `a child that consumes its own drags keeps its gesture`() {
        show {
            Box(Modifier.fillMaxSize().launcherGestures(onNextPage = { events += "next" })) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .testTag("strip")
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = { events += "strip" },
                            ) { change, _ -> change.consume() }
                        },
                )
            }
        }
        compose.onNodeWithTag("strip").performTouchInput {
            swipe(center, center + Offset(0f, -px(60)), durationMillis = 200)
        }
        settle()
        assertEquals(listOf("strip"), events)
    }

    @Test
    fun `without a provider horizontal swipe and double tap do nothing`() {
        show(provide = false)
        dragEmpty(60, 0)
        compose.onNodeWithTag(SCREEN).performTouchInput { doubleClick(Offset(px(180), px(400))) }
        settle()
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `app list screen sends left-to-right home and first-page down to the search field`() {
        var home = 0
        var focus = 0
        var next = 0
        var previous = 0
        var ltr = 0
        var rtl = 0
        var firstPage = true
        val counting = LauncherGestureActions(
            onSwipeLeftToRight = { ltr++ },
            onSwipeRightToLeft = { rtl++ },
        )
        compose.setContent {
            EInkTheme {
                ProvideLauncherGestures(counting) {
                    ProvideScreenGestures(
                        ScreenGestures(GestureScreen.AppList, onGoHome = { home++ }, onFocusSearch = { focus++ }),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag(SCREEN)
                                .launcherGestures(
                                    onNextPage = { next++ },
                                    onPreviousPage = { previous++ },
                                    isFirstPage = { firstPage },
                                ),
                        )
                    }
                }
            }
        }
        settle()
        dragEmpty(60, 0)
        assertEquals(1, home)
        assertEquals(0, ltr)
        dragEmpty(-60, 0)
        assertEquals(1, rtl)
        dragEmpty(0, 60)
        assertEquals(1, focus)
        assertEquals(0, previous)
        firstPage = false
        dragEmpty(0, 60)
        assertEquals(1, previous)
        assertEquals(1, focus)
        dragEmpty(0, -60)
        assertEquals(1, next)
    }

    @Test
    fun `tasks screen sends right-to-left home and keeps left-to-right on its binding`() {
        var home = 0
        var focus = 0
        var previous = 0
        var ltr = 0
        var rtl = 0
        val counting = LauncherGestureActions(
            onSwipeLeftToRight = { ltr++ },
            onSwipeRightToLeft = { rtl++ },
        )
        compose.setContent {
            EInkTheme {
                ProvideLauncherGestures(counting) {
                    ProvideScreenGestures(
                        ScreenGestures(GestureScreen.Tasks, onGoHome = { home++ }, onFocusSearch = { focus++ }),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag(SCREEN)
                                .launcherGestures(onPreviousPage = { previous++ }),
                        )
                    }
                }
            }
        }
        settle()
        dragEmpty(-60, 0)
        assertEquals(1, home)
        assertEquals(0, rtl)
        dragEmpty(60, 0)
        assertEquals(1, ltr)
        assertEquals(1, home)
        dragEmpty(0, 60)
        assertEquals(1, previous)
        assertEquals(0, focus)
    }

    private companion object {
        const val SCREEN = "screen"
        const val ROW = "row"
    }
}
