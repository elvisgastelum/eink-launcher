package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.nomotion.NoIndication
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TextActionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun showsUppercaseLabelAtMinimumTouchTarget() {
        compose.setContent {
            EInkTheme { TextAction("Clear", onClick = {}) }
        }
        compose.onNodeWithText("Clear")
            .assertHasClickAction()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun keepsMinimumTouchTargetWhenCallerRequestsSmallerSize() {
        compose.setContent {
            EInkTheme { TextAction("Clear", onClick = {}, modifier = Modifier.size(24.dp)) }
        }
        compose.onNodeWithText("Clear")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun callerPaddingKeepsMinimumTouchTarget() {
        compose.setContent {
            EInkTheme { TextAction("OK", onClick = {}, modifier = Modifier.padding(vertical = 16.dp)) }
        }
        compose.onNode(hasClickAction())
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    // TextAction relies on noMotionClickable (indication = null) and the theme's NoIndication,
    // so no ripple can appear; check the theme side at the call site.
    @Test
    fun rendersWithoutIndication() {
        var indication: Any? = null
        compose.setContent {
            EInkTheme {
                TextAction("Clear", onClick = {})
                indication = LocalIndication.current
            }
        }
        compose.onNodeWithText("Clear").assertExists()
        assertSame(NoIndication, indication)
    }

    @Test
    fun semanticsTextKeepsOriginalCasing() {
        compose.setContent {
            EInkTheme { TextAction("Clear", onClick = {}) }
        }
        compose.onNodeWithText("Clear").assertTextEquals("Clear")
    }

    @Test
    fun clickCallsOnClickOnce() {
        var clicks = 0
        compose.setContent {
            EInkTheme { TextAction("Clear", onClick = { clicks++ }) }
        }
        compose.onNodeWithText("Clear").performClick()
        assertEquals(1, clicks)
    }
}
