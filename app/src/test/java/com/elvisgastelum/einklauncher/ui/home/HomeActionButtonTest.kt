package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.ui.launcheractions.LauncherActionRunner
import com.elvisgastelum.einklauncher.ui.launcheractions.LocalLauncherActionRunner
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp")
class HomeActionButtonTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ran = mutableListOf<LauncherAction>()

    private fun show() {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = TextSize.M) {
                CompositionLocalProvider(LocalLauncherActionRunner provides LauncherActionRunner { ran += it }) {
                    HomeActionButton()
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the button shows naming App list and a tap runs exactly App list once`() {
        show()
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: App list")
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).performClick()
        assertEquals(listOf<LauncherAction>(LauncherAction.AppList), ran)
    }

    /** Paints the background under the button, since the theme paints none, and returns where its icon draws ink. */
    private fun iconInk(): (Float, Float) -> Boolean {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = TextSize.M) {
                Box(Modifier.background(EInkTheme.colors.background)) {
                    CompositionLocalProvider(LocalLauncherActionRunner provides LauncherActionRunner { ran += it }) {
                        HomeActionButton()
                    }
                }
            }
        }
        compose.waitForIdle()
        val image = compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).captureToImage()
        val pixels = image.toPixelMap()
        val icon = with(compose.density) { ICON_SIZE.toPx() }
        val left = (image.width - icon) / 2f
        val top = (image.height - icon) / 2f
        // A point given as fractions of the 22 dp icon square, centred in the button.
        return { x, y -> pixels[(left + x * icon).toInt(), (top + y * icon).toInt()].luminance() < 0.5f }
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp-xhdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the button shows the dot grid`() {
        val ink = iconInk()
        listOf(1f / 6, 0.5f, 5f / 6).forEach { x ->
            listOf(1f / 6, 0.5f, 5f / 6).forEach { y -> assertTrue("a dot at $x, $y", ink(x, y)) }
        }
        assertFalse("no ink between the dots", ink(1f / 3, 1f / 3))
    }
}

/** The size of the home button's icons. */
private val ICON_SIZE = 22.dp
