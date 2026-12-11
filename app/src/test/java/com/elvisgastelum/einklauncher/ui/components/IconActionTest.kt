package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconActionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun drawsNoCircle() {
        compose.setContent {
            Painted(ThemeMode.LIGHT) {
                IconAction("Open apps", onClick = {}, modifier = Modifier.testTag("icon"))
            }
        }
        val bmp = compose.onNodeWithTag("icon").captureToImage()
        val px = IntArray(bmp.width * bmp.height)
        bmp.readPixels(px)
        assertTrue("icon draws something other than the background", px.all { it == Color.White.toArgb() })
    }

    @Test
    fun hasClickActionAndMinimumTouchTargetEvenWhenSmallerSizeIsRequested() {
        compose.setContent {
            EInkTheme { IconAction("Open apps", onClick = {}, size = 24.dp) }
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
            EInkTheme { IconAction("Open apps", onClick = { clicks++ }) }
        }
        compose.onNodeWithContentDescription("Open apps").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun longClickCallsOnLongClickOnce() {
        var longClicks = 0
        compose.setContent {
            EInkTheme {
                IconAction("Open apps", onClick = {}, onLongClick = { longClicks++ }, onLongClickLabel = "Actions")
            }
        }
        compose.onNodeWithContentDescription("Open apps").performTouchInput { longClick() }
        assertEquals(1, longClicks)
    }

    @Test
    fun keepsMinimumTouchTargetWhenCallerModifierRequestsSmallerSize() {
        compose.setContent {
            EInkTheme { IconAction("Open apps", onClick = {}, modifier = Modifier.size(24.dp)) }
        }
        compose.onNodeWithContentDescription("Open apps")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun contentIsDecorativeAndNotAnnouncedSeparately() {
        compose.setContent {
            EInkTheme { IconAction("Open apps", onClick = {}, content = { Text("X") }) }
        }
        compose.onNodeWithContentDescription("Open apps").assertExists()
        compose.onNodeWithText("X").assertDoesNotExist()
    }

    // IconAction relies on noMotionClickable (indication = null) and the theme's NoIndication,
    // so no ripple can appear; check the theme side at the call site.
    @Test
    fun themeProvidesNoIndicationAtCallSite() {
        var indication: Any? = null
        compose.setContent {
            EInkTheme {
                IconAction("Open apps", onClick = {}, content = { indication = LocalIndication.current })
            }
        }
        assertSame(NoIndication, indication)
    }
}

/** The theme does not paint a window background, so pixel tests paint it under the content. */
@Composable
private fun Painted(theme: ThemeMode, content: @Composable () -> Unit) {
    EInkTheme(theme = theme) {
        Box(Modifier.background(EInkTheme.colors.background)) { content() }
    }
}
