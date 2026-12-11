package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NoMotionTextFieldTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var text by mutableStateOf("")
    private val changes = mutableListOf<String>()

    private fun show(cursorAtEndWhenSet: Boolean? = null) {
        compose.setContent {
            EInkTheme {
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
}
