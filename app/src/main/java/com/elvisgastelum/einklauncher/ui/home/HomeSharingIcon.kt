package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * Icon A (MVP-136, docs/design/tasks/03): a phone in front of a computer, 26 by 22 dp like the folder it replaces, in
 * the content colour with the phone filled in the background colour. Decorative: the icon action around it carries
 * the spoken description "LAN sharing".
 */
@Composable
internal fun BoxScope.HomeSharingIcon() {
    val color = LocalContentColor.current
    val background = EInkTheme.colors.background
    Canvas(Modifier.align(Alignment.Center).size(width = 26.dp, height = 22.dp)) {
        // The design's 52 x 44 viewBox, one unit being size.width / 52 px; strokes are 4 units, round.
        val u = size.width / 52f
        val style = Stroke(width = 4 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun at(x: Float, y: Float) = Offset(x * u, y * u)
        // The computer: the screen, then the stand.
        drawRoundRect(
            color,
            topLeft = at(14f, 3f),
            size = Size(width = 35 * u, height = 25 * u),
            cornerRadius = CornerRadius(1.5f * u),
            style = style,
        )
        drawLine(color, start = at(26f, 38f), end = at(37f, 38f), strokeWidth = 4 * u, cap = StrokeCap.Round)
        drawLine(color, start = at(31.5f, 28f), end = at(31.5f, 38f), strokeWidth = 4 * u, cap = StrokeCap.Round)
        // The phone in front: filled in the background so it hides the computer behind it.
        val phone = Size(width = 15 * u, height = 27 * u)
        drawRoundRect(background, topLeft = at(3f, 14f), size = phone, cornerRadius = CornerRadius(2.5f * u))
        drawRoundRect(color, topLeft = at(3f, 14f), size = phone, cornerRadius = CornerRadius(2.5f * u), style = style)
        drawLine(color, start = at(8.5f, 36f), end = at(12.5f, 36f), strokeWidth = 4 * u, cap = StrokeCap.Round)
    }
}
