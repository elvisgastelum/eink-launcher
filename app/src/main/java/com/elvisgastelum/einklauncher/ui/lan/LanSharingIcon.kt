package com.elvisgastelum.einklauncher.ui.lan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Spoken description of the home icon that opens LAN sharing. */
const val LAN_SHARING_ICON_DESCRIPTION = "LAN sharing"

/**
 * The LAN sharing mark for the top right of home (screen 1): a folder outline with a small arc inside, about 26 dp
 * wide, drawn in the content colour. Decorative: the icon action around it carries the spoken description.
 */
@Composable
fun BoxScope.LanSharingIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.align(Alignment.Center).size(width = 26.dp, height = 22.dp)) {
        val stroke = 2.5.dp.toPx()
        val half = stroke / 2
        val w = size.width
        val h = size.height
        val tabWidth = w * 0.4f
        val tabHeight = h * 0.22f
        val folder = Path().apply {
            moveTo(half, half)
            lineTo(tabWidth, half)
            lineTo(tabWidth + tabHeight, tabHeight + half)
            lineTo(w - half, tabHeight + half)
            lineTo(w - half, h - half)
            lineTo(half, h - half)
            close()
        }
        drawPath(folder, color, style = Stroke(width = stroke, join = StrokeJoin.Round))
        // A shallow arc in the folder: the files reach out over the network.
        val arcWidth = w * 0.46f
        val arcHeight = h * 0.36f
        drawArc(
            color = color,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset((w - arcWidth) / 2, h * 0.5f),
            size = Size(arcWidth, arcHeight),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}
