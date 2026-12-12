package com.elvisgastelum.einklauncher.ui.paging

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlin.math.roundToInt

/**
 * The test tag of the page dots' strip at the end edge (the left in a right-to-left language): it holds one tap band per
 * shown dot and says the open page.
 */
const val PAGE_DOTS_TAG = "pageDots"

/** The test tag of the drawn dot for the 0-based [page]. */
fun pageDotTag(page: Int): String = "pageDot:$page"

/**
 * The page dots' measures (design README, "Page indicators"): a rounded square [side] wide and tall with [corner]
 * radii, the other pages' [outline], and [pitch] from one dot's centre to the next.
 */
data class PageDotStyle(val side: Dp, val corner: Dp, val outline: Dp, val pitch: Dp) {
    /** The height of [count] dots, from the first one's top to the last one's bottom. */
    fun groupHeight(count: Int): Dp = if (count <= 0) 0.dp else pitch * (count - 1) + side

    /** How many dots fit in [height], at least one. */
    fun fitting(height: Dp): Int = if (height < side) 1 else ((height - side) / pitch).toInt() + 1
}

/**
 * The page dots for a favorites text size of [textSize] sp, taken as dp so the system font scale leaves the dots as they
 * are: a side of 0.375 × the text size, corners ⅓ of the side, an outline of 0.2 × the side, and centres 1.8 sides apart,
 * rounded to whole dp. At S, M, L and XL (28, 32, 36 and 44 sp) the dots are 10.5, 12, 13.5 and 16.5 dp, 19, 22, 24 and
 * 30 dp apart.
 */
fun pageDotStyle(textSize: Float): PageDotStyle {
    val side = textSize * SIDE_PER_TEXT_SIZE
    return PageDotStyle(
        side = side.dp,
        corner = (side * CORNER_PER_SIDE).dp,
        outline = (side * OUTLINE_PER_SIDE).dp,
        pitch = (side * PITCH_PER_SIDE).roundToInt().dp,
    )
}

private const val SIDE_PER_TEXT_SIZE = 0.375f
private const val CORNER_PER_SIDE = 1f / 3f
private const val OUTLINE_PER_SIDE = 0.2f
private const val PITCH_PER_SIDE = 1.8f

/**
 * Vertical page dots, one rounded square per page sized by the favorites text size ([pageDotStyle]): the current page
 * filled, the others outlined at the same outer size. Nothing is drawn for a single page.
 *
 * The dots sit in a strip as wide as the touch minimum (48 dp), as tall as the group and at least that, centred in the
 * height it is given; the dots' end edge is one side margin ([com.elvisgastelum.einklauncher.ui.theme.EInkSizes.Margin])
 * in from the strip's end edge (its right edge, or its left in a right-to-left language). The strip is split into one
 * tap band per shown dot ([pageDotBandEdges]): each reaches halfway to the next dot, and the first and last reach the
 * strip's ends. A tap on a band opens its dot's page; the current page's dot does nothing. Each band is spoken as its
 * page, "Page k of N", and the strip says the open page. When the dots do not fit the height, a window around the
 * current page is shown (see [pageDotWindow]); a tapped dot opens its own page and moving the page moves the window.
 * No scrolling and no animation.
 */
@Composable
fun PageDots(
    currentPage: Int,
    pageCount: Int,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pageCount <= 1) return
    val current = Paging.clampPage(currentPage, pageCount)
    val style = pageDotStyle(EInkTheme.typography.favorites.fontSize.value)
    val target = EInkTheme.sizes.MinTouchTarget
    val margin = EInkTheme.sizes.Margin
    val color = EInkTheme.colors.content
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val maxVisible = if (constraints.hasBoundedHeight) style.fitting(maxHeight) else pageCount
        val shown = pageDotWindow(current, pageCount, maxVisible)
        // Placed by hand at whole multiples of the pitch, so rounding each dot and gap to pixels never adds up.
        Layout(
            contents = listOf(
                {
                    for (index in shown) {
                        PageDot(filled = index == current, style, color, Modifier.testTag(pageDotTag(index)))
                    }
                },
                {
                    for (index in shown) {
                        Box(
                            Modifier
                                .noMotionClickable(role = Role.Button) { if (index != current) onPageSelected(index) }
                                .semantics { contentDescription = pageDotDescription(index, pageCount) },
                        )
                    }
                },
            ),
            modifier = Modifier
                .width(target)
                .height(maxOf(target, style.groupHeight(shown.count())))
                .testTag(PAGE_DOTS_TAG)
                .semantics { contentDescription = pageDotDescription(current, pageCount) },
        ) { (dotMeasurables, bandMeasurables), constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val side = style.side.roundToPx()
            val tops = pageDotTops(height, dotMeasurables.size, side, style.pitch.toPx())
            val edges = pageDotBandEdges(tops, side, height)
            val dots = dotMeasurables.map { it.measure(Constraints.fixed(side, side)) }
            val bands = bandMeasurables.mapIndexed { index, band ->
                band.measure(Constraints.fixed(width, edges[index + 1] - edges[index]))
            }
            layout(width, height) {
                val left = width - margin.roundToPx() - side
                dots.forEachIndexed { index, dot -> dot.placeRelative(left, tops[index]) }
                // Placed last, over the dots, so the bands take the taps.
                bands.forEachIndexed { index, band -> band.placeRelative(0, edges[index]) }
            }
        }
    }
}

/**
 * The tops of [count] dots [side] px tall, tops [pitch] px apart, in a strip [height] px tall: centred on the strip as a
 * group, each dot at a whole multiple of the pitch from the first so rounding each dot and gap to pixels never adds up.
 */
internal fun pageDotTops(height: Int, count: Int, side: Int, pitch: Float): List<Int> {
    val group = if (count <= 0) 0 else (pitch * (count - 1)).roundToInt() + side
    val top = ((height - group) / 2f).roundToInt()
    return List(count) { top + (pitch * it).roundToInt() }
}

/**
 * The dots' tap bands as `tops.size + 1` edges from 0 to [height]: band i runs from edge i to edge i + 1. Each band
 * reaches halfway to the next dot (between the two dots' centres), and the first and last reach the strip's ends.
 */
internal fun pageDotBandEdges(tops: List<Int>, side: Int, height: Int): List<Int> =
    listOf(0) + tops.zipWithNext { a, b -> ((a + b + side) / 2f).roundToInt().coerceIn(0, height) } + height

/** One dot: a rounded square, filled for the current page, otherwise outlined inside the same outer size and corners. */
@Composable
private fun PageDot(filled: Boolean, style: PageDotStyle, color: Color, modifier: Modifier) {
    Canvas(modifier.size(style.side)) {
        val corner = style.corner.toPx()
        if (filled) {
            drawRoundRect(color, cornerRadius = CornerRadius(corner))
        } else {
            // A stroke is centred on its path: inset the path by half the stroke so the outer edge is the dot's edge.
            val stroke = style.outline.toPx()
            val half = stroke / 2f
            drawRoundRect(
                color,
                topLeft = Offset(half, half),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius((corner - half).coerceAtLeast(0f)),
                style = Stroke(width = stroke),
            )
        }
    }
}
