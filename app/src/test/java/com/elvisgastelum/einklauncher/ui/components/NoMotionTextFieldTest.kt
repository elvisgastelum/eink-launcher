package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NoMotionTextFieldTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var text by mutableStateOf("")
    private val changes = mutableListOf<String>()
    private var fieldStyle = TextStyle.Default
    private var contentColor = Color.Unspecified
    private var dividerColor = Color.Unspecified
    private var backgroundColor = Color.Unspecified

    private fun show(cursorAtEndWhenSet: Boolean? = null) {
        compose.setContent {
            EInkTheme {
                capture()
                val modifier = Modifier.testTag("field")
                val onChange: (String) -> Unit = {
                    text = it
                    changes += it
                }
                if (cursorAtEndWhenSet == null) {
                    // Exactly how every existing caller writes it.
                    NoMotionTextField(value = text, onValueChange = onChange, modifier = modifier, placeholder = "Add a task")
                } else {
                    NoMotionTextField(
                        value = text,
                        onValueChange = onChange,
                        modifier = modifier,
                        placeholder = "Add a task",
                        cursorAtEndWhenSet = cursorAtEndWhenSet,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @androidx.compose.runtime.Composable
    private fun capture() {
        fieldStyle = EInkTheme.typography.field
        contentColor = EInkTheme.colors.content
        dividerColor = EInkTheme.colors.divider
        backgroundColor = EInkTheme.colors.background
    }

    private fun styleOf(node: SemanticsNodeInteraction): TextStyle = layoutOf(node).layoutInput.style

    private fun layoutOf(node: SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }

    private fun field() = compose.onNodeWithTag("field")

    private fun fieldText() = field().fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun selection() = field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

    private fun setFromOutside(value: String) {
        compose.runOnIdle { text = value }
        compose.waitForIdle()
    }

    @Test
    fun byDefaultATextSetByTheCallerKeepsTheCursorWhereItWas() {
        show()
        setFromOutside("Buy")
        field().performTextInput("x")
        assertEquals("xBuy", text)
    }

    @Test
    fun withCursorAtEndATextSetByTheCallerPutsTheCursorAfterIt() {
        show(cursorAtEndWhenSet = true)
        setFromOutside("Buy coffee filters")
        assertEquals(TextRange(18), selection())
        field().performTextInput(" now")
        assertEquals("Buy coffee filters now", text)
        assertEquals("Buy coffee filters now", fieldText())
    }

    @Test
    fun withCursorAtEndTypingReachesTheCallerAndAMovedCursorIsKept() {
        show(cursorAtEndWhenSet = true)
        field().performTextInput("ab")
        assertEquals("ab", text)
        val before = changes.size
        field().performTextInputSelection(TextRange(0))
        compose.waitForIdle()
        // Moving the cursor is not a change of the text.
        assertEquals(before, changes.size)
        field().performTextInput("x")
        assertEquals("xab", text)
    }

    @Test
    fun withCursorAtEndClearingFromTheCallerEmptiesTheFieldAndShowsThePlaceholder() {
        show(cursorAtEndWhenSet = true)
        field().performTextInput("abc")
        setFromOutside("")
        assertEquals("", fieldText())
        compose.onNodeWithText("Add a task").assertExists()
    }

    @Test
    fun withCursorAtEndOffBehavesLikeTheDefault() {
        show(cursorAtEndWhenSet = false)
        setFromOutside("Buy")
        field().performTextInput("x")
        assertEquals("xBuy", text)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun typedTextUsesTheBoldFieldStyle() {
        show()
        field().performTextInput("Milk")
        compose.waitForIdle()
        val style = styleOf(field())
        assertEquals(FontWeight.Bold, style.fontWeight)
        assertEquals(fieldStyle.fontSize, style.fontSize)
        assertEquals(contentColor, style.color)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun thePlaceholderIsGreyAndBold() {
        show()
        val style = styleOf(compose.onNodeWithText("Add a task", useUnmergedTree = true))
        assertEquals(FontWeight.Bold, style.fontWeight)
        assertEquals(fieldStyle.fontSize, style.fontSize)
        assertEquals(dividerColor, style.color)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aSingleLineFieldKeepsALongPlaceholderOnOneLine() {
        compose.setContent {
            EInkTheme {
                NoMotionTextField(
                    value = "",
                    onValueChange = {},
                    modifier = Modifier.width(80.dp),
                    placeholder = "Add a task to the list",
                )
            }
        }
        compose.waitForIdle()
        val layout = layoutOf(compose.onNodeWithText("Add a task to the list", useUnmergedTree = true))
        assertEquals(1, layout.lineCount)
    }

    // The heavy line never overlaps the 48 dp text box: it sits below it. The text field's own node covers only that
    // box, so the line is read from a wrapper around the field.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theUnderlineIsAsHeavyAsAPopUpBorderAndSitsBelowTheTouchTarget() {
        var heavyPx = 0
        var boxPx = 0
        compose.setContent {
            EInkTheme {
                capture()
                heavyPx = with(LocalDensity.current) { HeavyLine.roundToPx() }
                boxPx = with(LocalDensity.current) { EInkTheme.sizes.MinTouchTarget.roundToPx() }
                Column(Modifier.testTag("wrapper").background(EInkTheme.colors.background)) {
                    NoMotionTextField(value = "", onValueChange = {}, modifier = Modifier.testTag("field").width(200.dp))
                }
            }
        }
        compose.waitForIdle()
        val wrapper = compose.onNodeWithTag("wrapper")
        assertEquals(heavyPx, wrapper.underlineRows(backgroundColor))
        assertEquals(boxPx, field().fetchSemanticsNode().size.height)
        assertEquals(boxPx + heavyPx, wrapper.fetchSemanticsNode().size.height)
    }

    // The Tasks field still draws its own 4 dp line, which must coincide with the field's: one line, not two.
    @Test
    @Config(sdk = [35], qualifiers = "276dpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aCallerUnderlineOfTheSameWeightLandsOnTheFieldsOwn() {
        var heavyPx = 0
        compose.setContent {
            EInkTheme {
                capture()
                heavyPx = with(LocalDensity.current) { HeavyLine.roundToPx() }
                val content = EInkTheme.colors.content
                val thickness = EInkTheme.sizes.FocusBorder
                Column(Modifier.background(EInkTheme.colors.background)) {
                    Column(Modifier.testTag("plain")) {
                        NoMotionTextField(value = "", onValueChange = {}, modifier = Modifier.width(200.dp))
                    }
                    Column(Modifier.testTag("drawn")) {
                        NoMotionTextField(
                            value = "",
                            onValueChange = {},
                            modifier = Modifier
                                .width(200.dp)
                                .drawBehind {
                                    val t = thickness.toPx()
                                    drawRect(content, topLeft = Offset(0f, size.height - t), size = Size(size.width, t))
                                },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals(heavyPx, compose.onNodeWithTag("plain").underlineRows(backgroundColor))
        assertEquals(heavyPx, compose.onNodeWithTag("drawn").underlineRows(backgroundColor))
        // Nothing else is drawn at the edge: the two lines are one.
        assertEquals(heavyPx, compose.onNodeWithTag("drawn").inkRows(backgroundColor))
    }
}
