package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.habits.HabitBox
import com.elvisgastelum.einklauncher.domain.habits.HabitShade
import com.elvisgastelum.einklauncher.ui.tasks.TASK_CHECKBOX_SIZE
import com.elvisgastelum.einklauncher.ui.tasks.TaskCheckbox
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of a habit's row. */
internal const val HABIT_ROW_TAG = "habitRow"

/** Test tag of a habit's box for today. */
internal const val HABIT_BOX_TAG = "habitBox"

private val SQUARE_SIZE = 12.dp
private val SQUARE_GAP = 3.dp
private const val SQUARE_COUNT = 7

/** The width of the seven squares of [HabitSquares]. */
internal val HABIT_SQUARES_WIDTH = SQUARE_SIZE * SQUARE_COUNT + SQUARE_GAP * (SQUARE_COUNT - 1)

/**
 * Today's box of a habit, drawn as a [TaskCheckbox]: an open outline when [box] is EMPTY, with its left half filled when
 * PARTIAL (part of a count habit's target), and filled with the check mark when FULL. Purely decorative; the touch target
 * around it carries the semantics.
 */
@Composable
internal fun HabitBoxDrawing(box: HabitBox, modifier: Modifier = Modifier) {
    val content = EInkTheme.colors.content
    Box(modifier) {
        TaskCheckbox(checked = box == HabitBox.FULL)
        if (box == HabitBox.PARTIAL) {
            Canvas(Modifier.size(TASK_CHECKBOX_SIZE)) {
                drawRect(content, size = Size(size.width / 2, size.height))
            }
        }
    }
}

/**
 * The last days of a habit, oldest first and today last, as [shades] squares on one canvas: nothing for BLANK, a thin
 * outline for EMPTY, then a fill that grows from light to black. The node reads "Last 7 days: n done" for the n black
 * squares.
 */
@Composable
internal fun HabitSquares(shades: List<HabitShade>, modifier: Modifier = Modifier) {
    val background = EInkTheme.colors.background
    val content = EInkTheme.colors.content
    val outline = EInkTheme.colors.divider
    val done = shades.count { it == HabitShade.BLACK }
    Canvas(
        modifier
            .size(HABIT_SQUARES_WIDTH, SQUARE_SIZE)
            .semantics { contentDescription = "Last ${shades.size} days: $done done" },
    ) {
        val side = SQUARE_SIZE.toPx()
        val step = side + SQUARE_GAP.toPx()
        shades.forEachIndexed { index, shade ->
            drawHabitSquare(shade, Offset(index * step, 0f), side, background, content, outline)
        }
    }
}

/**
 * One habit square of [side] at [topLeft], in [shade]: nothing for BLANK, a thin [outline] for EMPTY, then a fill that
 * grows from light ([background] towards [content]) to black. The 7 days of the list and the heat maps share it.
 */
internal fun DrawScope.drawHabitSquare(
    shade: HabitShade,
    topLeft: Offset,
    side: Float,
    background: Color,
    content: Color,
    outline: Color,
) {
    val square = Size(side, side)
    when (shade) {
        HabitShade.BLANK -> Unit
        HabitShade.EMPTY -> {
            val line = 1.dp.toPx()
            drawRect(
                outline,
                topLeft = topLeft + Offset(line / 2, line / 2),
                size = Size(side - line, side - line),
                style = Stroke(line),
            )
        }
        HabitShade.LIGHT -> drawRect(lerp(background, content, LIGHT_SHADE), topLeft, square)
        HabitShade.DARK -> drawRect(lerp(background, content, DARK_SHADE), topLeft, square)
        HabitShade.BLACK -> drawRect(content, topLeft, square)
    }
}

/** How far towards the content colour the light and dark grey squares are. */
internal const val LIGHT_SHADE = 0.25f
internal const val DARK_SHADE = 0.6f
