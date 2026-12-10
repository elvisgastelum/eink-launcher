package com.elvisgastelum.einklauncher.ui.nomotion

import android.app.ActivityOptions
import android.content.Context
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.InspectableValue
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import androidx.compose.ui.platform.isDebugInspectorInfoEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.testTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.Overlay
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoMotionTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun overlayReachesFinalStateAfterOneFrame() {
        compose.mainClock.autoAdvance = false
        var visible by mutableStateOf(false)
        compose.setContent {
            EInkTheme {
                Box(Modifier.fillMaxSize()) {
                    Overlay(visible = visible, onDismissRequest = { visible = false }) { Text("Panel") }
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Panel").assertDoesNotExist()
        compose.runOnIdle { visible = true; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Panel").assertIsDisplayed()
        fun rootPixels(): List<Int> {
            val bmp = compose.onRoot().captureToImage()
            val px = IntArray(bmp.width * bmp.height)
            bmp.readPixels(px)
            return px.toList()
        }
        val firstFrame = rootPixels()
        compose.mainClock.advanceTimeBy(500)
        val settled = rootPixels()
        assertEquals("overlay changed after its first frame (fade-in)", firstFrame, settled)
        val ink = androidx.compose.ui.graphics.Color.Black.toArgb()
        assertTrue("panel text not drawn at full contrast", firstFrame.any { it == ink })
        compose.runOnIdle { visible = false; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Panel").assertDoesNotExist()
    }

    @Test
    fun themeProvidesNoMotionLocals() {
        compose.mainClock.autoAdvance = false
        var indication: Any? = null
        var overscroll: Any? = "unset"
        var ripple: Any? = "unset"
        var blink = true
        compose.setContent {
            EInkTheme {
                indication = LocalIndication.current
                overscroll = LocalOverscrollFactory.current
                ripple = LocalRippleConfiguration.current
                blink = LocalCursorBlinkEnabled.current
            }
        }
        compose.mainClock.advanceTimeByFrame()
        assertSame(NoIndication, indication)
        assertNull(overscroll)
        assertNull(ripple)
        assertFalse(blink)
    }

    @Test
    fun noMotionClickableHasNullIndication() {
        compose.mainClock.autoAdvance = false
        val previous = isDebugInspectorInfoEnabled
        isDebugInspectorInfoEnabled = true
        try {
            val modifier = Modifier.noMotionClickable {}
            val elements = modifier.foldIn(emptyList<InspectableValue>()) { acc, element ->
                if (element is InspectableValue) acc + element else acc
            }
            val clickable = elements.firstOrNull { it.nameFallback == "clickable" }
            assertNotNull("no inspectable clickable element in $elements", clickable)
            val indication = clickable!!.inspectableElements.firstOrNull { it.name == "indicationNodeFactory" }
            assertNotNull("clickable exposes no indicationNodeFactory property", indication)
            assertNull(indication!!.value)
        } finally {
            isDebugInspectorInfoEnabled = previous
        }
    }

    @Test
    fun cursorStaysStaticWhileFocused() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            EInkTheme {
                var text by remember { mutableStateOf("") }
                NoMotionTextField(value = text, onValueChange = { text = it }, modifier = Modifier.testTag("field"))
            }
        }
        compose.onNodeWithTag("field").performClick()
        compose.mainClock.advanceTimeBy(100)
        val node = compose.onNodeWithTag("field")
        fun snapshot(): List<Int> {
            val bmp = node.captureToImage()
            val px = IntArray(bmp.width * bmp.height)
            bmp.readPixels(px)
            return px.toList()
        }
        val t0 = snapshot()
        compose.mainClock.advanceTimeBy(500)
        val t500 = snapshot()
        compose.mainClock.advanceTimeBy(500)
        val t1000 = snapshot()
        assertEquals(t0, t500)
        assertEquals(t0, t1000)
        val ink = androidx.compose.ui.graphics.Color.Black.toArgb()
        assertTrue("cursor not drawn", t0.any { it == ink })
    }

    @Test
    fun noAnimationOptionsAreCustomZeroZero() {
        val options: ActivityOptions = noAnimationOptions(context)
        val bundle = options.toBundle()
        assertNotNull(bundle)
        assertEquals(0, bundle!!.getInt("android:activity.animEnterRes", -1))
        assertEquals(0, bundle.getInt("android:activity.animExitRes", -1))
    }

    @Test
    fun imeFinalInsetPaddingComposes() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            EInkTheme { Box(Modifier.imeFinalInsetPadding().testTag("box")) { Text("x") } }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("x").assertIsDisplayed()
    }
}
