package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskRowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(content: @Composable () -> Unit) = compose.setContent { EInkTheme { content() } }

    @Test fun showsTitleAndSubtitle() {
        show { TaskRow("Renew passport", "Today", checked = false, onToggle = {}) }
        compose.onNodeWithText("Renew passport").assertExists()
        compose.onNodeWithText("Today").assertExists()
    }

    @Test fun tapCallsOnToggleOnce() {
        var toggles = 0
        show { TaskRow("Renew passport", null, checked = false, onToggle = { toggles++ }) }
        compose.onNodeWithTag(TASK_ROW_TAG).performClick()
        assertEquals(1, toggles)
    }

    @Test fun roleIsCheckbox() {
        show { TaskRow("Renew passport", null, checked = false, onToggle = {}) }
        compose.onNodeWithTag(TASK_ROW_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
    }

    @Test fun toggleableStateFollowsChecked() {
        show { TaskRow("Open", null, checked = false, onToggle = {}) }
        compose.onNodeWithTag(TASK_ROW_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
    }

    @Test fun checkedRowIsOn() {
        show { TaskRow("Done", "Done today", checked = true, onToggle = {}) }
        compose.onNodeWithTag(TASK_ROW_TAG)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
    }

    @Test fun longPressCallsOnLongPress() {
        var longs = 0
        var toggles = 0
        show { TaskRow("Renew passport", null, checked = false, onToggle = { toggles++ }, onLongPress = { longs++ }) }
        compose.onNodeWithTag(TASK_ROW_TAG).performTouchInput { longClick() }
        assertEquals(1, longs)
        assertEquals(0, toggles)
    }

    @Test fun underliningKeepsTheRowHeightPagingMeasured() {
        show {
            Column(Modifier.width(320.dp)) {
                TaskRow("Buy coffee filters", null, checked = false, onToggle = {})
                TaskRow("Buy coffee filters", null, checked = false, onToggle = {}, underlined = true)
                TaskRow("Finish chapter 4 of Dune", "Sat, Dec 12", checked = false, onToggle = {})
                TaskRow("Finish chapter 4 of Dune", "Sat, Dec 12", checked = false, onToggle = {}, underlined = true)
            }
        }
        val heights = compose.onAllNodesWithTag(TASK_ROW_TAG).fetchSemanticsNodes().map { it.size.height }
        assertEquals(heights[0], heights[1])
        assertEquals(heights[2], heights[3])
    }

    /**
     * Design C1: the bar sits right under the task's text, as wide as that text, above the due line; it is neither
     * under the due line nor as wide as it. "Tea" is much narrower than its due line, so the two widths differ.
     */
    @Test fun theMoveUnderlineSpansOnlyTheTaskTextAboveTheDueLine() {
        show { Box(Modifier.width(320.dp)) { TaskRow("Tea", "Overdue · Dec 8", checked = false, onToggle = {}, underlined = true) } }
        val row = compose.onNodeWithTag(TASK_ROW_TAG).getBoundsInRoot()
        val title = compose.onNodeWithText("Tea", useUnmergedTree = true).getBoundsInRoot()
        val due = compose.onNodeWithText("Overdue · Dec 8", useUnmergedTree = true).getBoundsInRoot()
        val px = with(compose.density) { { dp: Dp -> dp.toPx().toInt() } }
        val bitmap = compose.onNodeWithTag(TASK_ROW_TAG).captureToImage()
        val pixels = IntArray(bitmap.width * bitmap.height).also { bitmap.readPixels(it) }
        fun dark(x: Int, y: Int) = (pixels[y * bitmap.width + x] shr 16 and 0xFF) < 96
        val titleLeft = px(title.left - row.left)
        val titleRight = px(title.right - row.left)
        val dueRight = px(due.right - row.left)
        assertTrue("the due line is wider than the title", dueRight > titleRight + px(16.dp))
        // Pixel rows that are dark all the way across the title: only the bar can be.
        val barRows = (0 until bitmap.height).filter { y -> (titleLeft + 2 until titleRight - 2).all { x -> dark(x, y) } }
        assertTrue("a bar under the title", barRows.isNotEmpty())
        val titleBottom = px(title.bottom - row.top)
        val dueTop = px(due.top - row.top)
        assertTrue("bar $barRows between the title ($titleBottom) and the due line ($dueTop)",
            barRows.all { it >= titleBottom - 1 && it <= dueTop + 1 })
        barRows.forEach { y -> assertTrue("bar no wider than the title at y=$y", !dark(titleRight + px(8.dp), y)) }
    }

    /** At 420 dpi 8 dp is 21 px but 4 dp is 11 px, so the underline's gap must be taken from the padding in whole pixels. */
    @Config(qualifiers = "420dpi")
    @Test fun underliningKeepsTheRowHeightAt420Dpi() = underliningKeepsTheRowHeightPagingMeasured()

    @Test fun greyAndStruckRowsStillShowTheirText() {
        show { TaskRow("Old task", "Done today", checked = true, onToggle = {}, grey = true, struck = true) }
        compose.onNodeWithText("Old task").assertExists()
        compose.onNodeWithText("Done today").assertExists()
    }

    private fun textColorOf(text: String): Color {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.style.color
    }

    @Test fun greyRowDrawsItsTextInTheDividerGrey() {
        var grey = Color.Unspecified
        show {
            grey = EInkTheme.colors.divider
            TaskRow("Low task", "Today", checked = false, onToggle = {}, grey = true)
        }
        assertEquals(grey, textColorOf("Low task"))
        assertEquals(grey, textColorOf("Today"))
    }

    @Test fun normalRowDrawsItsTextInContent() {
        var content = Color.Unspecified
        show {
            content = EInkTheme.colors.content
            TaskRow("Normal task", "Today", checked = false, onToggle = {})
        }
        assertEquals(content, textColorOf("Normal task"))
        assertEquals(content, textColorOf("Today"))
    }

    private val longTitle = "Renew the passport and book the appointment at the embassy before the trip"

    private fun heightFits(title: String, subtitle: String?, size: TextSize, trailing: String? = null) {
        var expected = -1
        compose.setContent {
            EInkTheme(textSize = size) {
                Box(Modifier.width(300.dp)) {
                    val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) { 300.dp.roundToPx() }
                    expected = taskRowHeightPx(rememberTextMeasurer(), title, subtitle, widthPx, trailing)
                    TaskRow(title, subtitle, checked = false, onToggle = {}, trailing = trailing)
                }
            }
        }
        val laidOut = compose.onNodeWithTag(TASK_ROW_TAG).fetchSemanticsNode().size.height
        assertEquals("$size \"$title\" / $subtitle", expected, laidOut)
    }

    /** Shopping's amount: drawn at the row's end, and the measured row height still matches the drawn one. */
    @Test fun trailingIsDrawnAtTheRowsEndAndTheMeasuredHeightMatchesALongTitle() {
        heightFits(longTitle, "Overdue · Dec 8", TextSize.DEFAULT, trailing = "×12")
        val row = compose.onNodeWithTag(TASK_ROW_TAG).getBoundsInRoot()
        val amount = compose.onNodeWithText("×12", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(row.right.value, amount.right.value, 0.5f)
        assertTrue("the text column ends before the amount", compose.onNodeWithText(longTitle, useUnmergedTree = true)
            .getBoundsInRoot().right <= amount.left)
    }

    @Test fun aGreyStruckRowKeepsItsTrailingTextGreyAndNotStruck() {
        var grey = Color.Unspecified
        show {
            grey = EInkTheme.colors.divider
            TaskRow("Coffee", null, checked = true, onToggle = {}, grey = true, struck = true, trailing = "×2")
        }
        assertEquals(grey, textColorOf("×2"))
        val node = compose.onNodeWithText("×2", useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertEquals(null, results.single().layoutInput.style.textDecoration)
    }

    @Test fun heightFitsShortTitleAtDefaultSize() = heightFits("Buy milk", null, TextSize.DEFAULT)
    @Test fun heightFitsShortTitleWithSubtitleAtDefaultSize() = heightFits("Buy milk", "Today", TextSize.DEFAULT)
    @Test fun heightFitsWrappedTitleAtDefaultSize() = heightFits(longTitle, "Overdue · Dec 8", TextSize.DEFAULT)
    @Test fun heightFitsShortTitleAtLargestSize() = heightFits("Buy milk", null, TextSize.XL)
    @Test fun heightFitsShortTitleWithSubtitleAtLargestSize() = heightFits("Buy milk", "Today", TextSize.XL)
    // At XL the wrapped row, with its gaps scaled, is taller than the default 470 dp test screen, which would clip it.
    @Test @Config(qualifiers = "h800dp")
    fun heightFitsWrappedTitleAtLargestSize() = heightFits(longTitle, "Overdue · Dec 8", TextSize.XL)
}
