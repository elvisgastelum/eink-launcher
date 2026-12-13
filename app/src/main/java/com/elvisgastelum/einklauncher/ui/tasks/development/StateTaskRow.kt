package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.tasks.TASK_CHECKBOX_SIZE
import com.elvisgastelum.einklauncher.ui.tasks.TaskCheckbox
import com.elvisgastelum.einklauncher.ui.theme.EInkRadii
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Gap between a state box and its task's text; with the box it makes the 48 dp touch target. */
internal val STATE_BOX_GAP: Dp = EInkSizes.MinTouchTarget - TASK_CHECKBOX_SIZE

/**
 * A task's state box, the size of the task checkbox: dashed (Backlog), empty (To do), half filled (In progress), a dot
 * (In review) or filled (Done). To do and Done are the To-do checkbox, open and checked. Decorative only: the row's box
 * target carries the semantics.
 */
@Composable
internal fun StateBox(state: DevelopmentState, modifier: Modifier = Modifier) {
    when (state) {
        DevelopmentState.TO_DO -> TaskCheckbox(checked = false, modifier = modifier)
        DevelopmentState.DONE -> TaskCheckbox(checked = true, modifier = modifier)
        else -> {
            val content = EInkTheme.colors.content
            Canvas(modifier.size(TASK_CHECKBOX_SIZE)) {
                // The same 3 dp outline as the checkbox.
                val stroke = 3.dp.toPx()
                val outlineAt = Offset(stroke / 2, stroke / 2)
                val outline = Size(size.width - stroke, size.height - stroke)
                when (state) {
                    DevelopmentState.BACKLOG -> {
                        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                        drawRect(content, outlineAt, outline, style = Stroke(stroke, pathEffect = dashes))
                    }
                    DevelopmentState.IN_PROGRESS -> {
                        drawRect(content, Offset.Zero, Size(size.width / 2, size.height))
                        drawRect(content, outlineAt, outline, style = Stroke(stroke))
                    }
                    else -> {
                        drawRect(content, outlineAt, outline, style = Stroke(stroke))
                        val dot = size.width * 0.36f
                        drawRect(content, Offset((size.width - dot) / 2, (size.height - dot) / 2), Size(dot, dot))
                    }
                }
            }
        }
    }
}

/**
 * One Development task: its [StateBox] in a 48 dp target, then the [title] (wrapping) and an optional [subtitle] line.
 * Tapping the box calls [onTap] (one state forward) and long-pressing it [onPick] (any state); the box is described as
 * [text] and its [state]. A tap on the text calls [onOpenPage] (the task's page) and a long-press on it [onOpen] (the
 * task menu). A task with planned [effort] shows its points boxed at the right end of the row; the running task
 * (MVP-129) shows its minutes, [timerTag], in a black tag before them; the title wraps in the width left of both.
 * [grey] and [struck] are as in the To-do row. Its height is [com.elvisgastelum.einklauncher.ui.tasks.taskRowHeightPx]
 * with [STATE_BOX_GAP] as the gap, in the width left of the tag and the badge (see [badgeWidthPx]).
 */
@Composable
internal fun StateTaskRow(
    text: String,
    title: String,
    subtitle: String?,
    state: DevelopmentState,
    onTap: () -> Unit,
    onPick: () -> Unit,
    onOpen: () -> Unit,
    onOpenPage: () -> Unit,
    modifier: Modifier = Modifier,
    effort: Int? = null,
    grey: Boolean = false,
    struck: Boolean = false,
    timerTag: String? = null,
) {
    val color = if (grey) EInkTheme.colors.divider else EInkTheme.colors.content
    val next = state.next()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .testTag(STATE_ROW_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(TASK_CHECKBOX_SIZE + STATE_BOX_GAP)
                .heightIn(min = EInkTheme.sizes.MinTouchTarget)
                .noMotionClickable(
                    onClickLabel = if (next != state) "Move to ${next.label()}" else null,
                    role = Role.Button,
                    onLongClickLabel = "Pick a state",
                    onLongClick = onPick,
                    onClick = onTap,
                )
                .semantics { contentDescription = stateBoxDescription(text, state) }
                .testTag(STATE_BOX_TAG),
            contentAlignment = Alignment.CenterStart,
        ) {
            StateBox(state)
        }
        Column(
            Modifier
                .weight(1f)
                .noMotionClickable(onClickLabel = "Open", onLongClickLabel = "Options", onLongClick = onOpen, onClick = onOpenPage)
                .padding(vertical = EInkTheme.spacing.S),
        ) {
            Text(
                text = title,
                style = EInkTheme.typography.appRow,
                color = color,
                textDecoration = if (struck) TextDecoration.LineThrough else null,
            )
            if (subtitle != null) {
                Text(text = subtitle, style = EInkTheme.typography.value, color = color)
            }
        }
        if (timerTag != null) {
            Spacer(Modifier.width(EInkTheme.spacing.S))
            Text(
                text = timerTag,
                style = EInkTheme.typography.label,
                color = EInkTheme.colors.background,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .testTag(TIMER_TAG)
                    .background(EInkTheme.colors.content)
                    // The same insets as the effort badge, so it measures as [badgeWidthPx] does.
                    .padding(horizontal = EInkTheme.spacing.XS, vertical = EInkSizes.Hairline),
            )
        }
        if (effort != null) {
            Spacer(Modifier.width(EInkTheme.spacing.S))
            Text(
                text = effort.toString(),
                style = EInkTheme.typography.label,
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .testTag(EFFORT_BADGE_TAG)
                    .semantics { contentDescription = effortLabel(effort) }
                    .border(EInkSizes.Hairline, color, RoundedCornerShape(EInkRadii.S))
                    // Inside the border, so it never touches the digits.
                    .padding(horizontal = EInkTheme.spacing.XS, vertical = EInkSizes.Hairline),
            )
        }
    }
}

/**
 * The width a row's effort badge takes: the points' text in [style] (one line), the horizontal [padding] on both sides
 * and the [gap] before it. [StateTaskRow] draws exactly this, so the measured row height matches the drawn one.
 */
internal fun effortBadgeWidthPx(measurer: TextMeasurer, density: Density, style: TextStyle, padding: Dp, gap: Dp, points: Int): Int =
    badgeWidthPx(
        measurer = measurer,
        density = density,
        style = style,
        padding = padding,
        gap = gap,
        text = points.toString(),
    )

/** The width a row's badge or tag with [text] takes, as [effortBadgeWidthPx] measures the effort badge (MVP-129). */
internal fun badgeWidthPx(
    measurer: TextMeasurer,
    density: Density,
    style: TextStyle,
    padding: Dp,
    gap: Dp,
    text: String,
): Int =
    with(density) {
        val textWidth = measurer.measure(
            text = text,
            style = style,
            constraints = Constraints(),
            density = density,
            softWrap = false,
            maxLines = 1,
        ).size.width
        textWidth + 2 * padding.roundToPx() + gap.roundToPx()
    }
