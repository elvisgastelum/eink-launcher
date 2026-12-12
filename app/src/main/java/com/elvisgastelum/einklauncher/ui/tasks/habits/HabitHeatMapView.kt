package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitShade
import com.elvisgastelum.einklauncher.domain.habits.HeatMap
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.format.TextStyle
import java.util.Locale

/** Test tag of a habit's heat map. */
internal const val HABIT_HEAT_MAP_TAG = "habitHeatMap"

/** What a heat map draws, for tests: its weeks of days with their shades and today. */
internal val HeatMapDays = SemanticsPropertyKey<HeatMap>("HeatMapDays")

private const val DAYS_IN_WEEK = 7

/** The outline round today's square: [TODAY_LINE] wide, [TODAY_OFFSET] out from the square. */
private val TODAY_LINE = 1.5.dp
private val TODAY_OFFSET = 1.dp

/** Room kept round the squares so today's outline is never cut at the map's edges. */
private val EDGE = TODAY_LINE + TODAY_OFFSET

/**
 * [map] drawn on one canvas as the design's heat map: one column per week, oldest at the start, each week's days from top
 * to bottom in the calendar's order, in the four shades of [drawHabitSquare]; today's square is outlined. The squares are
 * as big as the width allows, up to [maxSquare], with [gap] between them. With [showMonths] each month's short name sits
 * over the week of its first day, left out when it would run into the one before or past the end. The node reads
 * [description] and carries the map as [HeatMapDays]; with [onClick] it is a button that opens the month page.
 */
@Composable
internal fun HabitHeatMapView(
    map: HeatMap,
    description: String,
    locale: Locale,
    modifier: Modifier = Modifier,
    maxSquare: Dp = 16.dp,
    gap: Dp = 2.dp,
    showMonths: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = EInkTheme.colors
    val labelStyle = EInkTheme.typography.sectionHeader.copy(color = colors.content)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelHeight = if (showMonths) with(density) { measurer.measure("Ag", labelStyle).size.height.toDp() } else 0.dp
    val labelGap = if (showMonths) EInkTheme.spacing.XS else 0.dp
    val columns = map.weeks.size.coerceAtLeast(1)
    val clickable = if (onClick != null) {
        Modifier.noMotionClickable(onClickLabel = "Open month", role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .then(clickable)
            .semantics {
                contentDescription = description
                set(HeatMapDays, map)
            },
    ) {
        val side = heatMapSquare(maxWidth, columns, maxSquare, gap)
        val height = labelHeight + labelGap + heatMapGridHeight(maxWidth, columns, maxSquare, gap)
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val sidePx = side.toPx()
            val step = sidePx + gap.toPx()
            val edge = EDGE.toPx()
            val top = (labelHeight + labelGap).toPx() + edge
            if (showMonths) {
                var free = 0f
                map.months.forEach { (column, month) ->
                    val label = measurer.measure(month.month.getDisplayName(TextStyle.SHORT, locale), labelStyle)
                    val x = edge + column * step
                    if (x >= free && x + label.size.width <= size.width) {
                        drawText(label, topLeft = Offset(x, 0f))
                        free = x + label.size.width + gap.toPx() * 2
                    }
                }
            }
            map.weeks.forEachIndexed { column, week ->
                week.forEachIndexed { row, day ->
                    val topLeft = Offset(edge + column * step, top + row * step)
                    drawHabitSquare(day.shade, topLeft, sidePx, colors.background, colors.content, colors.divider)
                    if (day.isToday) {
                        val line = TODAY_LINE.toPx()
                        val out = TODAY_OFFSET.toPx() + line / 2
                        drawRect(
                            colors.content,
                            topLeft = topLeft - Offset(out, out),
                            size = Size(sidePx + out * 2, sidePx + out * 2),
                            style = Stroke(line),
                        )
                    }
                }
            }
        }
    }
}

/** The side of a heat map's squares at [width] for [columns] weeks: as big as fits, up to [maxSquare]. */
internal fun heatMapSquare(width: Dp, columns: Int, maxSquare: Dp, gap: Dp): Dp {
    val count = columns.coerceAtLeast(1)
    return min(maxSquare, (width - EDGE * 2 - gap * (count - 1)) / count).coerceAtLeast(1.dp)
}

/** How tall [HabitHeatMapView]'s squares are at [width], with the room kept for today's outline, without month labels. */
internal fun heatMapGridHeight(width: Dp, columns: Int, maxSquare: Dp, gap: Dp): Dp =
    heatMapSquare(width, columns, maxSquare, gap) * DAYS_IN_WEEK + gap * (DAYS_IN_WEEK - 1) + EDGE * 2

/**
 * The key under a habit's heat map: "missed", "done" and, for a habit with days off, "day off" for a yes or no habit;
 * "Less" to "More" over the four shades for a count habit. Text only, read as one line.
 */
@Composable
internal fun HeatMapLegend(kind: HabitKind, hasDaysOff: Boolean, modifier: Modifier = Modifier) {
    val text = legendText(kind, hasDaysOff)
    Row(
        modifier.clearAndSetSemantics { contentDescription = text },
        horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.XS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (kind == HabitKind.COUNT) {
            LegendText("Less")
            listOf(HabitShade.EMPTY, HabitShade.LIGHT, HabitShade.DARK, HabitShade.BLACK).forEach { LegendSquare(it) }
            LegendText("More")
        } else {
            LegendSquare(HabitShade.EMPTY)
            LegendText("missed")
            LegendSquare(HabitShade.BLACK)
            LegendText("done")
            if (hasDaysOff) {
                LegendSquare(HabitShade.LIGHT)
                LegendText("day off")
            }
        }
    }
}

/** What [HeatMapLegend] reads out. */
internal fun legendText(kind: HabitKind, hasDaysOff: Boolean): String = when {
    kind == HabitKind.COUNT -> "Less to more of the target"
    hasDaysOff -> "Empty: missed, black: done, light grey: day off"
    else -> "Empty: missed, black: done"
}

@Composable
private fun LegendText(text: String) {
    Text(text, style = EInkTheme.typography.sectionHeader, color = EInkTheme.colors.content)
}

@Composable
private fun LegendSquare(shade: HabitShade) {
    val colors = EInkTheme.colors
    Canvas(Modifier.size(LEGEND_SQUARE)) {
        drawHabitSquare(shade, Offset.Zero, size.minDimension, colors.background, colors.content, colors.divider)
    }
}

private val LEGEND_SQUARE = 12.dp
