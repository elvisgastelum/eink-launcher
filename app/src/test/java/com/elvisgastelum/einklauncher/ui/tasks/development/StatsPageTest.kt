package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Stats page's rows (MVP-130): the height [StatsPage] measures for each kind is the height drawn, at M and XL. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w600dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StatsPageTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val long = "A very long name that has to wrap or be cut, never push the numbers off the row at all"

    private val entries = listOf(
        StatsEntry.Group("Hub launch"),
        StatsEntry.Group(long),
        StatsEntry.Value(label = "Planned", value = "18 pts"),
        StatsEntry.Value(label = long, value = "1 pt ≈ 1 h 12 min"),
        StatsEntry.FinishedHeader,
        StatsEntry.Finished(taskId = 1, title = "Idle stop", value = "8 → 13"),
        StatsEntry.Finished(taskId = 2, title = long, value = "13 → 13"),
        StatsEntry.Finished(taskId = 3, title = "Ship it 🚀 出荷", value = "1 → 1"),
        StatsEntry.Note("The rate comes from your last 12 finished tasks that have time."),
        StatsEntry.Note("No finished tasks with effort and time this month. $long"),
    )

    /** Draws every kind in a column [width] wide and compares each drawn height with [statsHeightPx]. */
    private fun heightsMatch(size: TextSize, width: Dp) {
        val measured = mutableListOf<Int>()
        compose.setContent {
            EInkTheme(textSize = size) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val styles = statsStyles()
                val widthPx = with(density) { width.roundToPx() }
                entries.forEach { measured += statsHeightPx(it, measurer, density, styles, widthPx) }
                // Scrolls, so no row is cut short by the screen's height.
                Column(Modifier.width(with(density) { widthPx.toDp() }).verticalScroll(rememberScrollState())) { entries.forEach { StatsRow(it) } }
            }
        }
        val drawn = compose.onAllNodesWithTag(STATS_ROW_TAG).fetchSemanticsNodes().map { it.size.height }
        assertEquals("$size at $width, drawn vs measured", measured, drawn)
    }

    @Test fun measuredHeightsMatchTheDrawnRowsAtSizeMInAWideColumn() = heightsMatch(TextSize.M, 360.dp)
    @Test fun measuredHeightsMatchTheDrawnRowsAtSizeMInANarrowColumn() = heightsMatch(TextSize.M, 220.dp)
    @Test fun measuredHeightsMatchTheDrawnRowsAtSizeXLInAWideColumn() = heightsMatch(TextSize.XL, 360.dp)
    @Test fun measuredHeightsMatchTheDrawnRowsAtSizeXLInANarrowColumn() = heightsMatch(TextSize.XL, 220.dp)

    @Test
    fun aGroupsNameTakesAtMostTwoLines() {
        val heights = mutableListOf<Int>()
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val styles = statsStyles()
                val widthPx = with(density) { 360.dp.roundToPx() }
                val line = measurer.measure("HUB", styles.header, density = density).size.height
                val padding = with(density) { styles.padding.roundToPx() + styles.small.roundToPx() }
                heights += statsHeightPx(StatsEntry.Group(long.repeat(20)), measurer, density, styles, widthPx)
                heights += 3 * line + padding
                Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) { StatsRow(StatsEntry.Group(long.repeat(20))) }
            }
        }
        val drawn = compose.onNodeWithTag(STATS_ROW_TAG).fetchSemanticsNode().size.height
        assertEquals(heights[0], drawn)
        assertTrue("$heights", drawn < heights[1])
    }

    @Test
    fun theFinishedHeaderTakesTwoLinesOnlyWhereBothTextsDoNotFitOneRow() {
        val rows = mutableListOf<Int>()
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val styles = statsStyles()
                val wide = with(density) { 600.dp.roundToPx() }
                val narrow = with(density) { 200.dp.roundToPx() }
                rows += statsHeightPx(StatsEntry.FinishedHeader, measurer, density, styles, widthPx = wide)
                rows += statsHeightPx(StatsEntry.FinishedHeader, measurer, density, styles, widthPx = narrow)
            }
        }
        assertTrue("one row ${rows[0]} is less than two ${rows[1]}", rows[0] < rows[1])
    }
}
