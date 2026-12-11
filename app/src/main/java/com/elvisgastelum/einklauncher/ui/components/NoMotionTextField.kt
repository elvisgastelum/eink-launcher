package com.elvisgastelum.einklauncher.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * Text field with a static, non-blinking cursor, drawn as the design's field (screens.html `.field`): typed text in
 * the bold field style, a grey placeholder in the same style (on one line in a single-line field), and a [HeavyLine]
 * underline below the field's touch target, so the line never touches the text.
 *
 * By default a [value] the caller sets (rather than one typed) keeps the cursor where it was, as a plain
 * [BasicTextField] does. With [cursorAtEndWhenSet] the cursor goes to the end of such a value instead, so text put
 * back in the field for editing (the task Edit) continues where it ends; typing and moving the cursor work as usual
 * when [onValueChange] accepts each edit as typed. An edit the caller rejects or changes counts as a value it set: the
 * cursor goes to the end and any text being composed by the keyboard ends. Setting the text the field already shows
 * leaves the cursor where it is.
 */
@Composable
fun NoMotionTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    placeholder: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    cursorAtEndWhenSet: Boolean = false,
) {
    val colors = EInkTheme.colors
    val style = EInkTheme.typography.field
    // The line spans the whole field at its bottom edge, like a caller's own 4 dp line drawn there (the Tasks field).
    val fieldModifier = modifier
        .drawBehind {
            val line = HeavyLine.toPx()
            drawRect(colors.content, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
        }
        .padding(bottom = HeavyLine)
        .heightIn(min = EInkTheme.sizes.MinTouchTarget)
    val textStyle = style.copy(color = colors.content)
    val cursorBrush = SolidColor(colors.content)
    val decorationBox: @Composable (@Composable () -> Unit) -> Unit = { inner ->
        Box(contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty() && placeholder != null) {
                BasicText(
                    placeholder,
                    style = style.copy(color = colors.divider),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                )
            }
            inner()
        }
    }
    CompositionLocalProvider(LocalCursorBlinkEnabled provides false) {
        if (!cursorAtEndWhenSet) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = fieldModifier,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                textStyle = textStyle,
                cursorBrush = cursorBrush,
                decorationBox = decorationBox,
            )
        } else {
            // As BasicTextField's String overload, except that a text it did not type moves the cursor to its end.
            var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
            val shown = if (field.text == value) field else TextFieldValue(value, TextRange(value.length))
            SideEffect {
                if (shown != field) field = shown
            }
            var lastText by remember(value) { mutableStateOf(value) }
            BasicTextField(
                value = shown,
                onValueChange = { next ->
                    field = next
                    val changed = lastText != next.text
                    lastText = next.text
                    if (changed) onValueChange(next.text)
                },
                modifier = fieldModifier,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                textStyle = textStyle,
                cursorBrush = cursorBrush,
                decorationBox = decorationBox,
            )
        }
    }
}
