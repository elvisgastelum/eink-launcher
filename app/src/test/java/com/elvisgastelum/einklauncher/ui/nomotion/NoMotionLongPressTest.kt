package com.elvisgastelum.einklauncher.ui.nomotion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.InspectableValue
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.isDebugInspectorInfoEnabled
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.center
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoMotionLongPressTest {
    @get:Rule
    val compose = createComposeRule()

    private var clicks = 0
    private var longClicks = 0
    private var longPressTimeout = 0L

    private fun setTarget(withLongClick: Boolean = true) {
        compose.setContent {
            EInkTheme {
                longPressTimeout = LocalViewConfiguration.current.longPressTimeoutMillis
                Box(
                    Modifier
                        .testTag("target")
                        .size(100.dp)
                        .background(Color.White)
                        .noMotionClickable(
                            onClickLabel = "open",
                            onLongClickLabel = "options",
                            onLongClick = if (withLongClick) ({ longClicks++ }) else null,
                            onClick = { clicks++ },
                        ),
                ) { Text("x") }
            }
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun target() = compose.onNodeWithTag("target")

    private fun pixels(node: SemanticsNodeInteraction): List<Int> {
        val bmp = node.captureToImage()
        val px = IntArray(bmp.width * bmp.height)
        bmp.readPixels(px)
        return px.toList()
    }

    @Test
    fun tapInvokesOnClickOnly() {
        compose.mainClock.autoAdvance = false
        setTarget()
        target().performTouchInput { down(center); up() }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(100)
        assertEquals(1, clicks)
        assertEquals(0, longClicks)
    }

    @Test
    fun longPressInvokesOnLongClickOnly() {
        compose.mainClock.autoAdvance = false
        setTarget()
        target().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(longPressTimeout + 100)
        target().performTouchInput { up() }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(1, longClicks)
        assertEquals(0, clicks)
    }

    @Test
    fun semanticsExposeLabelledActionsThatInvokeCallbacks() {
        compose.mainClock.autoAdvance = false
        setTarget()
        val config = target().fetchSemanticsNode().config
        assertEquals("open", config.getOrNull(SemanticsActions.OnClick)?.label)
        assertEquals("options", config.getOrNull(SemanticsActions.OnLongClick)?.label)
        target().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, clicks)
        assertEquals(0, longClicks)
        target().performSemanticsAction(SemanticsActions.OnLongClick)
        assertEquals(1, clicks)
        assertEquals(1, longClicks)
    }

    /**
     * Pixel smoke check under the app theme: pressing, holding and releasing never repaints the node.
     * Robolectric does not render Material ripples, so [combinedClickableHasNullIndication] is the
     * proof that the modifier itself passes `indication = null`.
     */
    @Test
    fun pressAndReleaseLeaveNodePixelsUnchanged() {
        compose.mainClock.autoAdvance = false
        setTarget()
        val before = pixels(target())
        target().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(100)
        assertEquals("highlight drawn while held", before, pixels(target()))
        compose.mainClock.advanceTimeBy(longPressTimeout + 100)
        assertEquals("highlight drawn past long-press timeout", before, pixels(target()))
        target().performTouchInput { up() }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(300)
        assertEquals("highlight drawn after release", before, pixels(target()))
    }

    @Test
    fun combinedClickableHasNullIndication() {
        compose.mainClock.autoAdvance = false
        val previous = isDebugInspectorInfoEnabled
        isDebugInspectorInfoEnabled = true
        try {
            val modifier = Modifier.noMotionClickable(onLongClick = {}, onClick = {})
            val elements = modifier.foldIn(emptyList<InspectableValue>()) { acc, element ->
                if (element is InspectableValue) acc + element else acc
            }
            val combined = elements.firstOrNull { it.nameFallback == "combinedClickable" }
            assertNotNull("no inspectable combinedClickable element in $elements", combined)
            val indication = combined!!.inspectableElements.firstOrNull { it.name == "indicationNodeFactory" }
            assertNotNull("combinedClickable exposes no indicationNodeFactory property", indication)
            assertNull(indication!!.value)
        } finally {
            isDebugInspectorInfoEnabled = previous
        }
    }

    @Test
    fun withoutOnLongClickThereIsNoLongClickAction() {
        compose.mainClock.autoAdvance = false
        setTarget(withLongClick = false)
        target().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(longPressTimeout + 100)
        target().performTouchInput { up() }
        compose.mainClock.advanceTimeByFrame()
        assertNull(target().fetchSemanticsNode().config.getOrNull(SemanticsActions.OnLongClick))
        assertEquals(0, longClicks)
    }
}
