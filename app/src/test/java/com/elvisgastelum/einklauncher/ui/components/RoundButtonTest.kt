package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
class RoundButtonTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun hasClickActionAndMinimumTouchTargetEvenWhenSmallerSizeIsRequested() {
        compose.setContent {
            EInkTheme { RoundButton("Open apps", onClick = {}, size = 24.dp) }
        }
        compose.onNodeWithContentDescription("Open apps")
            .assertHasClickAction()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun clickCallsOnClickOnce() {
        var clicks = 0
        compose.setContent {
            EInkTheme { RoundButton("Open apps", onClick = { clicks++ }) }
        }
        compose.onNodeWithContentDescription("Open apps").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun longClickCallsOnLongClickOnce() {
        var longClicks = 0
        compose.setContent {
            EInkTheme {
                RoundButton("Open apps", onClick = {}, onLongClick = { longClicks++ }, onLongClickLabel = "Actions")
            }
        }
        compose.onNodeWithContentDescription("Open apps").performTouchInput { longClick() }
        assertEquals(1, longClicks)
    }

    @Test
    fun keepsMinimumTouchTargetWhenCallerModifierRequestsSmallerSize() {
        compose.setContent {
            EInkTheme { RoundButton("Open apps", onClick = {}, modifier = Modifier.size(24.dp)) }
        }
        compose.onNodeWithContentDescription("Open apps")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun contentIsDecorativeAndNotAnnouncedSeparately() {
        compose.setContent {
            EInkTheme { RoundButton("Open apps", onClick = {}, content = { Text("X") }) }
        }
        compose.onNodeWithContentDescription("Open apps").assertExists()
        compose.onNodeWithText("X").assertDoesNotExist()
    }

    // RoundButton relies on noMotionClickable (indication = null) and the theme's NoIndication,
    // so no ripple can appear; check the theme side at the call site.
    @Test
    fun themeProvidesNoIndicationAtCallSite() {
        var indication: Any? = null
        compose.setContent {
            EInkTheme {
                RoundButton("Open apps", onClick = {}, content = { indication = LocalIndication.current })
            }
        }
        assertSame(NoIndication, indication)
    }
}
