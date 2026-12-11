package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Side of the checkbox square. */
internal val TASK_CHECKBOX_SIZE = EInkSizes.Icon

/**
 * A square checkbox: an open 3 dp outline, or a filled box with a check mark when [checked]. Purely
 * decorative; the row that holds it carries the checkbox semantics.
 */
@Composable
internal fun TaskCheckbox(checked: Boolean, modifier: Modifier = Modifier) {
    val content = EInkTheme.colors.content
    val background = EInkTheme.colors.background
    Canvas(modifier.size(TASK_CHECKBOX_SIZE)) {
        val stroke = 3.dp.toPx()
        if (checked) {
            drawRect(content)
            val check = Path().apply {
                moveTo(size.width * 0.22f, size.height * 0.52f)
                lineTo(size.width * 0.43f, size.height * 0.72f)
                lineTo(size.width * 0.78f, size.height * 0.30f)
            }
            drawPath(check, background, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawRect(
                content,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke),
            )
        }
    }
}
