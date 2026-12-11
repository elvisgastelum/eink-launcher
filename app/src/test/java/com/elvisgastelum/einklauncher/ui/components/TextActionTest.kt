package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.ui.nomotion.NoIndication
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class TextActionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class Capture(val pixels: IntArray, val width: Int, val height: Int) {
        fun corners(): List<Int> =
            listOf(pixels[0], pixels[width - 1], pixels[(height - 1) * width], pixels[height * width - 1])
    }

    private fun capture(tag: String): Capture {
        val bmp = compose.onNodeWithTag(tag).captureToImage()
        val px = IntArray(bmp.width * bmp.height)
        bmp.readPixels(px)
        return Capture(px, bmp.width, bmp.height)
    }

    private fun red(argb: Int) = (argb shr 16) and 0xFF
    private fun green(argb: Int) = (argb shr 8) and 0xFF
    private fun blue(argb: Int) = argb and 0xFF

    private fun layoutOf(text: String): TextLayoutResult {
        val node = compose.onNode(hasText(text) and !hasClickAction(), useUnmergedTree = true)
            .fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        assertTrue("text node exposes no GetTextLayoutResult", results.isNotEmpty())
        return results.first()
    }

    private fun assertMinimumTouchTarget(style: TextActionStyle) {
        compose.setContent {
            EInkTheme { TextAction("Clear", onClick = {}, style = style) }
        }
        compose.onNodeWithText("Clear")
            .assertHasClickAction()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    private fun assertClickCallsOnClickOnce(style: TextActionStyle) {
        var clicks = 0
        compose.setContent {
            EInkTheme { TextAction("Clear", onClick = { clicks++ }, style = style) }
        }
        compose.onNodeWithText("Clear").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun plainShowsLabelAtMinimumTouchTarget() = assertMinimumTouchTarget(TextActionStyle.Plain)

    @Test
    fun mainShowsLabelAtMinimumTouchTarget() = assertMinimumTouchTarget(TextActionStyle.Main)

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
    fun plainClickCallsOnClickOnce() = assertClickCallsOnClickOnce(TextActionStyle.Plain)

    @Test
    fun mainClickCallsOnClickOnce() = assertClickCallsOnClickOnce(TextActionStyle.Main)

    @Test
    fun labelIsDrawnInSentenceCase() {
        compose.setContent {
            EInkTheme { TextAction("Clear", onClick = {}) }
        }
        assertEquals("Clear", layoutOf("Clear").layoutInput.text.text)
    }

    @Test
    fun longLabelWrapsInsteadOfEllipsizing() {
        compose.setContent {
            EInkTheme {
                Box(Modifier.width(120.dp)) {
                    TextAction("Open home settings", onClick = {}, style = TextActionStyle.Main)
                }
            }
        }
        val layout = layoutOf("Open home settings")
        assertTrue("label did not wrap: ${layout.lineCount} line(s)", layout.lineCount > 1)
        for (line in 0 until layout.lineCount) {
            assertFalse("line $line is ellipsized", layout.isLineEllipsized(line))
        }
    }

    @Test
    fun plainDrawsTextWithoutABox() {
        compose.setContent {
            Painted(ThemeMode.LIGHT) {
                TextAction("Clear", onClick = {}, modifier = Modifier.testTag("action"))
            }
        }
        val c = capture("action")
        assertEquals(List(4) { Color.White.toArgb() }, c.corners())
        assertTrue("no text pixel drawn", c.pixels.any { it == Color.Black.toArgb() })
    }

    @Test
    fun mainDrawsASolidBoxWithBackgroundColouredText() {
        compose.setContent {
            Painted(ThemeMode.LIGHT) {
                TextAction("Clear", onClick = {}, style = TextActionStyle.Main, modifier = Modifier.testTag("action"))
            }
        }
        val c = capture("action")
        assertEquals(List(4) { Color.Black.toArgb() }, c.corners())
        assertTrue("no text pixel drawn", c.pixels.any { it == Color.White.toArgb() })
    }

    @Test
    fun mainInvertsInDarkTheme() {
        compose.setContent {
            Painted(ThemeMode.DARK) {
                TextAction("Clear", onClick = {}, style = TextActionStyle.Main, modifier = Modifier.testTag("action"))
            }
        }
        val c = capture("action")
        assertEquals(List(4) { Color.White.toArgb() }, c.corners())
        assertTrue("no text pixel drawn", c.pixels.any { it == Color.Black.toArgb() })
    }

    @Test
    fun disabledMainIsLightGreyAndIgnoresClicks() {
        var clicks = 0
        compose.setContent {
            Painted(ThemeMode.LIGHT) {
                TextAction(
                    "Clear",
                    onClick = { clicks++ },
                    style = TextActionStyle.Main,
                    enabled = false,
                    modifier = Modifier.testTag("action"),
                )
            }
        }
        val c = capture("action")
        val corner = c.corners().first()
        assertTrue("corner is not neutral grey: ${corner.toUInt().toString(16)}", red(corner) == green(corner) && green(corner) == blue(corner))
        assertTrue("corner is not light grey: ${red(corner)}", red(corner) > 0x80 && red(corner) < 0xFF)
        assertTrue("no white text pixel drawn", c.pixels.any { it == Color.White.toArgb() })
        compose.onNodeWithTag("action").assertIsNotEnabled()
        compose.onNodeWithTag("action").performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun disabledPlainIsGreyAndIgnoresClicks() {
        var clicks = 0
        compose.setContent {
            Painted(ThemeMode.LIGHT) {
                TextAction(
                    "Clear",
                    onClick = { clicks++ },
                    style = TextActionStyle.Plain,
                    enabled = false,
                    modifier = Modifier.testTag("action"),
                )
            }
        }
        val c = capture("action")
        assertFalse("disabled text is pure black", c.pixels.any { it == Color.Black.toArgb() })
        assertTrue("no text drawn", c.pixels.any { it != Color.White.toArgb() })
        val darkest = c.pixels.minBy { red(it) + green(it) + blue(it) }
        assertTrue("darkest pixel is not neutral: ${darkest.toUInt().toString(16)}", red(darkest) == green(darkest) && green(darkest) == blue(darkest))
        assertTrue("darkest pixel is not mid grey: ${red(darkest)}", red(darkest) in 0x40..0xC0)
        compose.onNodeWithTag("action").assertIsNotEnabled()
        compose.onNodeWithTag("action").performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun disabledMainIsLightGreyInDarkTheme() {
        compose.setContent {
            Painted(ThemeMode.DARK) {
                TextAction(
                    "Clear",
                    onClick = {},
                    style = TextActionStyle.Main,
                    enabled = false,
                    modifier = Modifier.testTag("action"),
                )
            }
        }
        val c = capture("action")
        val corner = c.corners().first()
        assertTrue("corner is not neutral grey: ${corner.toUInt().toString(16)}", red(corner) == green(corner) && green(corner) == blue(corner))
        assertTrue("corner is not light grey: ${red(corner)}", red(corner) > 0x80 && red(corner) < 0xFF)
        assertTrue("no black text pixel drawn", c.pixels.any { it == Color.Black.toArgb() })
        compose.onNodeWithTag("action").assertIsNotEnabled()
    }

    @Test
    fun disabledPlainIsGreyInDarkTheme() {
        compose.setContent {
            Painted(ThemeMode.DARK) {
                TextAction(
                    "Clear",
                    onClick = {},
                    style = TextActionStyle.Plain,
                    enabled = false,
                    modifier = Modifier.testTag("action"),
                )
            }
        }
        val c = capture("action")
        assertFalse("disabled text is pure white", c.pixels.any { it == Color.White.toArgb() })
        assertTrue("no text drawn", c.pixels.any { it != Color.Black.toArgb() })
        val brightest = c.pixels.maxBy { red(it) + green(it) + blue(it) }
        assertTrue("brightest pixel is not neutral: ${brightest.toUInt().toString(16)}", red(brightest) == green(brightest) && green(brightest) == blue(brightest))
        assertTrue("brightest pixel is not mid grey: ${red(brightest)}", red(brightest) in 0x40..0xC0)
        compose.onNodeWithTag("action").assertIsNotEnabled()
    }

    @Test
    fun exposesItsStyleInSemantics() {
        compose.setContent {
            EInkTheme {
                Column {
                    TextAction("Save", onClick = {}, style = TextActionStyle.Main)
                    TextAction("Cancel", onClick = {})
                }
            }
        }
        compose.onNode(hasText("Save") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        compose.onNode(hasText("Cancel") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Plain))
    }

    @Test
    fun widthFollowsTheTextAndIsNeverFullWidth() {
        compose.setContent {
            EInkTheme {
                Box(Modifier.width(360.dp)) {
                    Column {
                        for (style in TextActionStyle.entries) {
                            TextAction("OK", onClick = {}, style = style, modifier = Modifier.testTag("short-$style"))
                            TextAction("Open settings", onClick = {}, style = style, modifier = Modifier.testTag("long-$style"))
                        }
                    }
                }
            }
        }
        for (style in TextActionStyle.entries) {
            val short = compose.onNodeWithTag("short-$style")
            val long = compose.onNodeWithTag("long-$style")
            val shortWidth = short.getUnclippedBoundsInRoot().let { it.right - it.left }
            val longWidth = long.getUnclippedBoundsInRoot().let { it.right - it.left }
            assertTrue("$style: short $shortWidth not narrower than long $longWidth", shortWidth < longWidth)
            assertTrue("$style: long $longWidth is full width", longWidth < 360.dp)
            for (node: SemanticsNodeInteraction in listOf(short, long)) {
                node.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            }
        }
    }

    @Test
    fun sizeHelperMatchesTheLaidOutSize() {
        // One composition per test, so both styles are laid out side by side.
        val expected = mutableMapOf<TextActionStyle, IntSize>()
        compose.setContent {
            EInkTheme {
                Column {
                    for (style in TextActionStyle.entries) {
                        expected[style] = textActionSizePx(rememberTextMeasurer(), "Unhide", style)
                        TextAction("Unhide", onClick = {}, style = style, modifier = Modifier.testTag("action-$style"))
                    }
                }
            }
        }
        for (style in TextActionStyle.entries) {
            val size = compose.onNodeWithTag("action-$style").fetchSemanticsNode().size
            assertEquals("$style", expected.getValue(style), size)
        }
    }
}

/** The theme does not paint a window background, so pixel tests paint it under the content. */
@Composable
private fun Painted(theme: ThemeMode, content: @Composable () -> Unit) {
    EInkTheme(theme = theme) {
        Box(Modifier.background(EInkTheme.colors.background)) { content() }
    }
}
