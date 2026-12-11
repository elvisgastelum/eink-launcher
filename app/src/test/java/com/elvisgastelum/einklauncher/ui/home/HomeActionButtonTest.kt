package com.elvisgastelum.einklauncher.ui.home

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.launcheractions.LauncherActionRunner
import com.elvisgastelum.einklauncher.ui.launcheractions.LocalLauncherActionRunner
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp")
class HomeActionButtonTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ran = mutableListOf<LauncherAction>()

    private fun show(settings: LauncherSettings) {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = TextSize.M) {
                CompositionLocalProvider(LocalLauncherActionRunner provides LauncherActionRunner { ran += it }) {
                    HomeActionButton(settings)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bound(action: LauncherAction) =
        LauncherSettings(actionBindings = mapOf(ActionBinding.HOME_BUTTON to action))

    @Test
    fun `default settings show the button naming App list and a click runs it`() {
        show(LauncherSettings())
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: App list")
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).performClick()
        assertEquals(listOf<LauncherAction>(LauncherAction.AppList), ran)
    }

    @Test
    fun `another bound action is the one that runs and is named`() {
        show(bound(LauncherAction.Search))
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: Search")
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).performClick()
        assertEquals(listOf<LauncherAction>(LauncherAction.Search), ran)
    }

    @Test
    fun `an Open app target is described without a package name`() {
        show(bound(LauncherAction.OpenApp(com.elvisgastelum.einklauncher.domain.model.AppKey("com.example.app/.Main", 0))))
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: Open app")
    }

    @Test
    fun `an installed Open app target is named by its label`() {
        val info = PackageInfo().apply {
            packageName = "com.example.calendar"
            applicationInfo = ApplicationInfo().apply {
                packageName = "com.example.calendar"
                nonLocalizedLabel = "Calendar"
            }
        }
        shadowOf(compose.activity.packageManager).installPackage(info)
        show(bound(LauncherAction.OpenApp(AppKey("com.example.calendar/.Main", 0))))
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: Open Calendar")
    }

    @Test
    fun `do nothing renders no button`() {
        show(bound(LauncherAction.DoNothing))
        assertTrue(compose.onAllNodesWithTag(HOME_ACTION_BUTTON_TAG).fetchSemanticsNodes().isEmpty())
    }

    /** Paints the background under the button, since the theme paints none, and returns where its icon draws ink. */
    private fun iconInk(action: LauncherAction): (Float, Float) -> Boolean {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = TextSize.M) {
                Box(Modifier.background(EInkTheme.colors.background)) {
                    CompositionLocalProvider(LocalLauncherActionRunner provides LauncherActionRunner { ran += it }) {
                        HomeActionButton(bound(action))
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
    fun `Search shows a magnifying glass the size of the dot grid`() {
        val ink = iconInk(LauncherAction.Search)
        assertTrue("the lens ring at its top", ink(0.41f, 0.13f))
        assertTrue("the lens ring at its left", ink(0.13f, 0.41f))
        assertFalse("the lens is open in the middle", ink(0.41f, 0.41f))
        assertTrue("the handle runs to the bottom right", ink(0.76f, 0.76f))
        assertFalse("nothing at the bottom left", ink(0.15f, 0.85f))
        assertFalse("nothing at the top right", ink(0.85f, 0.15f))
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp-xhdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `App list still shows the dot grid`() {
        val ink = iconInk(LauncherAction.AppList)
        listOf(1f / 6, 0.5f, 5f / 6).forEach { x ->
            listOf(1f / 6, 0.5f, 5f / 6).forEach { y -> assertTrue("a dot at $x, $y", ink(x, y)) }
        }
        assertFalse("no ink between the dots", ink(1f / 3, 1f / 3))
    }
}

/** The size of the home button's icons. */
private val ICON_SIZE = 22.dp
