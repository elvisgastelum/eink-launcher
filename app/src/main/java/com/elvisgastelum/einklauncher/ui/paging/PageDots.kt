package com.elvisgastelum.einklauncher.ui.paging

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * Vertical page dots for the right edge, the current page filled. Nothing is drawn for a single page.
 * Each dot is a 48 dp tall target, [targetWidth] wide (48 dp unless the caller narrows it), described
 * as "Page n of N"; when they do not fit the height, a window around the current page is shown (see
 * [pageDotWindow]) and moving the page moves the window. Each dot is drawn in the middle of its target, or with its
 * centre [dotCentreFromEnd] from the target's end edge when given (it may then reach past the target's start).
 * No scrolling and no animation.
 */
@Composable
fun PageDots(
    currentPage: Int,
    pageCount: Int,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    targetWidth: Dp = EInkTheme.sizes.MinTouchTarget,
    dotCentreFromEnd: Dp? = null,
) {
    if (pageCount <= 1) return
    val target = EInkTheme.sizes.MinTouchTarget
    val current = Paging.clampPage(currentPage, pageCount)
    val color = EInkTheme.colors.content
    val hairline = EInkTheme.sizes.Hairline
    val dotSize = EInkTheme.spacing.S
    // Offsets apply in the layout direction, so a negative x moves the dot from the end edge towards the start.
    val dotShift = dotCentreFromEnd?.let { -(it - dotSize / 2) } ?: 0.dp
    BoxWithConstraints(modifier.width(targetWidth)) {
        val maxVisible = maxOf(1, (maxHeight / target).toInt())
        Column(
            Modifier.align(Alignment.Center),
            verticalArrangement = Arrangement.Center,
        ) {
            for (index in pageDotWindow(current, pageCount, maxVisible)) {
                Box(
                    Modifier
                        .width(targetWidth)
                        .height(target)
                        .testTag("pageDot:$index")
                        .noMotionClickable(role = Role.Button) {
                            if (index != current) onPageSelected(index)
                        }
                        .semantics {
                            contentDescription = pageDotDescription(index, pageCount)
                            selected = index == current
                        },
                    contentAlignment = if (dotCentreFromEnd == null) Alignment.Center else Alignment.CenterEnd,
                ) {
                    Canvas(Modifier.offset(x = dotShift).testTag("pageDotMark:$index").size(dotSize)) {
                        if (index == current) {
                            drawCircle(color, style = Fill)
                        } else {
                            val stroke = hairline.toPx()
                            drawCircle(
                                color,
                                radius = (size.minDimension - stroke) / 2f,
                                style = Stroke(width = stroke),
                            )
                        }
                    }
                }
            }
        }
    }
}
