package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OverlayTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var background = Color.Unspecified

    /** The colour the veil leaves at the top-left corner of an all-black screen. */
    private fun veilPixel(dimmed: Boolean): Color {
        compose.setContent {
            EInkTheme {
                background = EInkTheme.colors.background
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Overlay(visible = true, onDismissRequest = {}, dimmed = dimmed) { Text("Panel") }
                }
            }
        }
        compose.waitForIdle()
        return compose.onRoot().captureToImage().toPixelMap()[4, 4]
    }

    // The app menu (ActionSheet) uses the default: the screen beneath is hidden, as before.
    @Test
    fun theDefaultVeilHidesTheScreenBeneath() {
        val pixel = veilPixel(dimmed = false)
        assertEquals(background, pixel)
    }

    @Test
    fun aDimmedVeilLetsTheScreenBeneathShowThroughFaded() = assertFaded(veilPixel(dimmed = true))

    @Test
    fun aSheetPopUpDimsTheScreenBeneath() {
        val state = PopUpState()
        compose.setContent {
            EInkTheme {
                background = EInkTheme.colors.background
                PopUpHost(state = state) { Box(Modifier.fillMaxSize().background(Color.Black)) }
            }
        }
        compose.runOnIdle { state.showSheet { Text("Panel") } }
        compose.waitForIdle()
        assertFaded(compose.onRoot().captureToImage().toPixelMap()[4, 4])
    }

    private fun assertFaded(pixel: Color) {
        assertTrue("the dimmed veil should not hide the screen: $pixel", pixel != background)
        assertTrue("the dimmed veil should fade the screen: $pixel", pixel.red in 0.3f..0.8f)
    }
}
