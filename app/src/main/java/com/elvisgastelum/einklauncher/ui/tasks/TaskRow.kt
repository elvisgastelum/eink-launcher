package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the [TaskRow] node. */
internal const val TASK_ROW_TAG = "taskRow"

/**
 * One task: a [TaskCheckbox] centred on the text block, the [title] (wrapping, never ellipsized) and an
 * optional [subtitle] line under it. [grey] turns the text grey (Low tasks, done rows) and [struck] strikes
 * the title through (done rows). [underlined] draws a heavy bar right under the title (the task being moved, design
 * C1), above the due line, without changing the row's height: as wide as the title when it fits on one line, the
 * whole text width when it wraps.
 * The whole row toggles through [onToggle]; [onLongPress] is the hook for the task menus (MVP-84 open tasks,
 * MVP-85 completed tasks). Keep it always null or always set for one row (see noMotionClickable). Its height
 * is [taskRowHeightPx], which the paging uses.
 * A [trailing] text (Shopping's amount, "×2") is drawn at the row's end after the text column, which then takes the
 * remaining width: one line in the value style, in the row's text colour and never struck, a gap before it. Pass the
 * same [trailing] to [taskRowHeightPx], so the measured height is the drawn one.
 */
@Composable
internal fun TaskRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    grey: Boolean = false,
    struck: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    underlined: Boolean = false,
    trailing: String? = null,
) {
    val color = if (grey) EInkTheme.colors.divider else EInkTheme.colors.content
    val bar = EInkTheme.sizes.FocusBorder
    val padding = EInkTheme.spacing.S
    // The underline's gap comes out of the bottom padding (wider than the bar), so the measured height holds; taken in
    // whole pixels, because the padding and the gap round to pixels on their own (4 dp is 11 px at 420 dpi, 8 dp 21 px).
    val bottom = if (underlined) with(LocalDensity.current) { (padding.roundToPx() - bar.roundToPx()).toDp() } else padding
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Checkbox, onLongClick = onLongPress, onClick = onToggle)
            .semantics(mergeDescendants = true) { toggleableState = ToggleableState(checked) }
            .testTag(TASK_ROW_TAG)
            .padding(top = padding, bottom = bottom),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TaskCheckbox(checked)
        Spacer(Modifier.width(EInkTheme.spacing.M))
        // The text wraps at the whole width; a one-line text is only as wide as itself, so the underline is too.
        // With a trailing text the column takes the width left, which keeps that text at the row's end.
        Column(Modifier.weight(1f, fill = trailing != null)) {
            Text(
                text = title,
                style = EInkTheme.typography.appRow,
                color = color,
                textDecoration = if (struck) TextDecoration.LineThrough else null,
                // Design C1: the bar is under the task's text only, as wide as it, above the due line.
                modifier = if (underlined) {
                    Modifier.drawBehind { drawRect(color, Offset(0f, size.height), Size(size.width, bar.toPx())) }
                } else {
                    Modifier
                },
            )
            if (underlined) Spacer(Modifier.height(bar))
            if (subtitle != null) {
                Text(text = subtitle, style = EInkTheme.typography.value, color = color)
            }
        }
        // Shopping (MVP-132): the amount at the row's end.
        if (trailing != null) {
            Spacer(Modifier.width(EInkTheme.spacing.M))
            Text(text = trailing, style = EInkTheme.typography.value, color = color, softWrap = false)
        }
    }
}

/**
 * Pixel height [TaskRow] lays out for [title] and [subtitle] in a row [widthPx] wide: the wrapped text
 * (next to the checkbox and the gap, and next to the [trailing] text and its gap) plus the vertical padding, at least
 * the touch target.
 */
@Composable
internal fun taskRowHeightPx(
    measurer: TextMeasurer,
    title: String,
    subtitle: String?,
    widthPx: Int,
    trailing: String? = null,
): Int =
    taskRowHeightPx(
        measurer = measurer,
        density = LocalDensity.current,
        titleStyle = EInkTheme.typography.appRow,
        subtitleStyle = EInkTheme.typography.value,
        gap = EInkTheme.spacing.M,
        verticalPadding = EInkTheme.spacing.S,
        minHeight = EInkTheme.sizes.MinTouchTarget,
        title = title,
        subtitle = subtitle,
        widthPx = widthPx,
        trailing = trailing,
    )

/** The measuring behind [taskRowHeightPx], with every theme input passed in so callers can remember it. */
internal fun taskRowHeightPx(
    measurer: TextMeasurer,
    density: Density,
    titleStyle: TextStyle,
    subtitleStyle: TextStyle,
    gap: Dp,
    verticalPadding: Dp,
    minHeight: Dp,
    title: String,
    subtitle: String?,
    widthPx: Int,
    trailing: String? = null,
): Int = with(density) {
    // Shopping (MVP-132): the trailing text and the gap before it come out of the text's width.
    val trailingSize = trailing?.let {
        measurer.measure(
            text = it,
            style = subtitleStyle,
            constraints = Constraints(),
            density = density,
            softWrap = false,
        ).size
    }
    val trailingWidth = trailingSize?.let { it.width + gap.roundToPx() } ?: 0
    val textWidth = (widthPx - TASK_CHECKBOX_SIZE.roundToPx() - gap.roundToPx() - trailingWidth).coerceAtLeast(0)
    val constraints = Constraints(maxWidth = textWidth)
    val titleHeight = measurer.measure(
        text = title,
        style = titleStyle,
        constraints = constraints,
        density = density,
    ).size.height
    val subtitleHeight = if (subtitle == null) {
        0
    } else {
        measurer.measure(
            text = subtitle,
            style = subtitleStyle,
            constraints = constraints,
            density = density,
        ).size.height
    }
    val content = maxOf(TASK_CHECKBOX_SIZE.roundToPx(), titleHeight + subtitleHeight, trailingSize?.height ?: 0)
    maxOf(minHeight.roundToPx(), content + 2 * verticalPadding.roundToPx())
}
