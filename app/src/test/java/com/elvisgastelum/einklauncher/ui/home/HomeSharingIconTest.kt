package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Icon A (MVP-136, docs/design/tasks/03): a phone in front of a computer at the top right of home. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeSharingIconTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var openLanSharing = 0

    private fun show() {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = TextSize.M) {
                Box(Modifier.background(EInkTheme.colors.background)) {
                    HomeScreen(
                        favorites = emptyList(),
                        settings = LauncherSettings(firstRunDone = true),
                        onLaunch = {},
                        onLongPress = {},
                        onOpenSettings = {},
                        onClockMinute = {},
                        onPageFlip = {},
                        onOpenLanSharing = { openLanSharing++ },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** Where the icon draws ink, for a point in viewBox units (52 x 44) of the 26 x 22 dp icon centred in its action. */
    private fun iconInk(): (Float, Float) -> Boolean {
        val image = compose.onNodeWithTag(HOME_LAN_SHARING_TAG).captureToImage()
        val pixels = image.toPixelMap()
        val width = with(compose.density) { 26.dp.toPx() }
        val height = with(compose.density) { 22.dp.toPx() }
        val left = (image.width - width) / 2f
        val top = (image.height - height) / 2f
        return { x, y -> pixels[(left + x / 52f * width).toInt(), (top + y / 44f * height).toInt()].luminance() < 0.5f }
    }

    @Test
    fun `the top-right icon is a phone in front of a computer`() {
        show()
        val ink = iconInk()
        listOf(
            "computer top edge" to (31.5f to 3f),
            "computer right edge" to (49f to 15f),
            "computer bottom edge right of the phone" to (40f to 28f),
            "stand stem" to (31.5f to 33f),
            "stand foot left" to (29f to 38f),
            "stand foot right" to (35f to 38f),
            "phone left edge" to (3f to 28f),
            "phone top edge" to (10.5f to 14f),
            "phone bottom edge" to (10.5f to 41f),
            "phone right edge" to (18f to 33f),
            "phone bar" to (10.5f to 36f),
        ).forEach { (name, p) -> assertTrue("ink on the $name", ink(p.first, p.second)) }
        listOf(
            "inside the screen" to (32f to 15f),
            "the computer's left edge behind the phone" to (14f to 22f),
            "inside the phone" to (10.5f to 26f),
            "right of the stand foot" to (45f to 38f),
            "the top-left corner" to (2.5f to 2.5f),
        ).forEach { (name, p) -> assertFalse("no ink at the $name", ink(p.first, p.second)) }
    }

    @Test
    fun `the icon says LAN sharing and a tap opens LAN sharing once`() {
        show()
        compose.onNodeWithTag(HOME_LAN_SHARING_TAG).assertContentDescriptionEquals("LAN sharing")
        compose.onNodeWithTag(HOME_LAN_SHARING_TAG).performClick()
        compose.waitForIdle()
        assertEquals(1, openLanSharing)
    }
}
