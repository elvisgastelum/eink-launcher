package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The epic entries of a Development list (MVP-131) are as tall as they are measured, so pages never cut a row; and so is the Epic pop-up. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h2400dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EpicEntryHeightTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val longName = "Hub launch with the pin page, the dots, the weekly report and more"
    private val entries = listOf(
        DevelopmentEntry.Header("Docs", value = "8 pts"),
        DevelopmentEntry.Header(longName, value = "21 pts"),
        DevelopmentEntry.EpicRow(
            Epic(1, longName),
            summary = "21 of 34 pts · 9 h 40 m spent · ≈ 9 h left",
            progress = DevelopmentEntry.Progress(done = 21, planned = 34),
        ),
        DevelopmentEntry.EpicRow(Epic(2, "Docs 🚀"), "done", DevelopmentEntry.Progress(done = 0, planned = 0)),
        DevelopmentEntry.NewEpic,
        DevelopmentEntry.Goal("Goal: edit files."),
        DevelopmentEntry.Goal("Goal: " + "edit files and tasks from a computer. ".repeat(12)),
        DevelopmentEntry.Progress(done = 1, planned = 2),
        DevelopmentEntry.Value(label = "Total", value = "≈ 18 h 40 m"),
    )

    private fun heightsMatch(size: TextSize) {
        val measured = mutableListOf<Int>()
        compose.setContent {
            EInkTheme(textSize = size) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val styles = entryStyles()
                val widthPx = with(density) { 312.dp.roundToPx() }
                measured.clear()
                measured += entries.map { entryHeightPx(it, measurer, density, styles, widthPx) }
                Column(Modifier.width(312.dp)) {
                    entries.forEachIndexed { index, entry ->
                        Box(Modifier.testTag("entry$index")) {
                            Entry(entry, { _, _ -> }, {}, {}, {}, onOpenBacklog = {}, onOpenEpic = {}, onNewEpic = {})
                        }
                    }
                }
            }
        }
        val drawn = entries.indices.map { compose.onNodeWithTag("entry$it").fetchSemanticsNode().size.height }
        assertEquals("$size drawn vs measured", measured, drawn)
    }

    @Test fun epicEntriesAreDrawnAsTallAsMeasuredAtSizeS() = heightsMatch(TextSize.S)
    @Test fun epicEntriesAreDrawnAsTallAsMeasuredAtSizeM() = heightsMatch(TextSize.M)
    @Test fun epicEntriesAreDrawnAsTallAsMeasuredAtSizeL() = heightsMatch(TextSize.L)
    @Test fun epicEntriesAreDrawnAsTallAsMeasuredAtSizeXL() = heightsMatch(TextSize.XL)

    @Test
    fun aHeaderWithoutPointsTakesAtMostTwoLines() {
        val header = DevelopmentEntry.Header("$longName ".repeat(20))
        val heights = mutableListOf<Int>()
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val styles = entryStyles()
                val widthPx = with(density) { 312.dp.roundToPx() }
                val line = measurer.measure("HUB", styles.header, density = density).size.height
                val padding = with(density) { styles.padding.roundToPx() + styles.small.roundToPx() }
                heights += entryHeightPx(header, measurer, density, styles, widthPx)
                heights += 3 * line + padding
                Box(Modifier.width(312.dp).testTag("header")) {
                    Entry(header, { _, _ -> }, {}, {}, {}, onOpenBacklog = {}, onOpenEpic = {}, onNewEpic = {})
                }
            }
        }
        val drawn = compose.onNodeWithTag("header").fetchSemanticsNode().size.height
        assertEquals(heights[0], drawn)
        assertTrue("$heights", drawn < heights[1])
    }

    @Test
    fun theEpicPopUpPagesWhenTheEpicsDoNotFitBesideNoEpicAndNewEpic() {
        fun labels(count: Int, page: Int) = epicChoices((1L..count).map { Epic(it, "E$it") }, page).map { it.label }
        assertEquals(listOf("No epic", "New epic…"), labels(count = 0, page = 0))
        assertEquals(listOf("No epic", "E1", "E2", "E3", "E4", "New epic…"), labels(count = 4, page = 0))
        assertEquals(listOf("No epic", "E1", "E2", "E3", "More", "New epic…"), labels(count = 5, page = 0))
        assertEquals(listOf("No epic", "E4", "E5", "More", "New epic…"), labels(count = 5, page = 1))
    }
}
