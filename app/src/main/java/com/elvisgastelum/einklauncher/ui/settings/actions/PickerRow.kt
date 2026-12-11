package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkSpacing
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** The heavy bar under the current choice, as thick as the one the choice pop-up draws. */
private val UnderlineBar = 4.dp

/** Space between a label and its underline. */
private val UnderlineGap = EInkSpacing.XS

/** Space between a label and its note: room for the underline's gap and bar, the same as the row's bottom padding. */
private val NoteGap = UnderlineGap + UnderlineBar

/**
 * One row of a settings sub-page list (screens 11, 12 and 16): [label] in the app-row role, wrapping onto as many
 * lines as it needs so it is never cut off, and an optional grey [note] below it. The [selected] row is the current
 * choice: its label is underlined with a heavy bar and it reports `selected` to accessibility. Rows of a list that is
 * not a choice (About, the app picker) leave [selected] null, so accessibility announces no selection state. The
 * underline sits in the space every row already keeps below its label (the row padding, or the gap above the note), so
 * marking a row never moves the others. Tappable when [onClick] is set. Its height is [pickerRowHeightPx], which the
 * paging uses.
 */
@Composable
internal fun PickerRow(
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    note: String? = null,
) {
    val colors = EInkTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .then(if (onClick != null) Modifier.noMotionClickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { if (selected != null) this.selected = selected }
            .padding(vertical = EInkTheme.spacing.S),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = EInkTheme.typography.appRow,
            color = colors.content,
            modifier = Modifier.underline(if (selected == true) colors.content else null),
        )
        if (note != null) {
            Text(
                text = note,
                style = EInkTheme.typography.value,
                color = colors.divider,
                modifier = Modifier.padding(top = NoteGap),
            )
        }
    }
}

/** Pixel height [PickerRow] lays out for [label] and [note] in a row [widthPx] wide: the wrapped texts plus padding, at least the touch target. */
@Composable
internal fun pickerRowHeightPx(measurer: TextMeasurer, label: String, note: String?, widthPx: Int): Int {
    val density = LocalDensity.current
    val typography = EInkTheme.typography
    fun textHeight(text: String, style: TextStyle): Int = measurer.measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = widthPx.coerceAtLeast(0)),
        density = density,
    ).size.height
    return with(density) {
        val noteHeight = if (note != null) NoteGap.roundToPx() + textHeight(note, typography.value) else 0
        maxOf(
            EInkTheme.sizes.MinTouchTarget.roundToPx(),
            textHeight(label, typography.appRow) + noteHeight + 2 * EInkTheme.spacing.S.roundToPx(),
        )
    }
}

/** Draws a [UnderlineBar] bar in [color] (none when null) a small gap below the text, without changing its layout. */
private fun Modifier.underline(color: Color?): Modifier = drawBehind {
    if (color != null) {
        val top = size.height + UnderlineGap.toPx()
        drawRect(color, topLeft = Offset(0f, top), size = Size(size.width, UnderlineBar.toPx()))
    }
}
