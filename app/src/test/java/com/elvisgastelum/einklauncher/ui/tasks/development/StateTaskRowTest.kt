package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [StateTaskRow] with an effort badge (MVP-128): the height [DevelopmentPagedList] measures (the title wraps in the width
 * left of the badge) is the height drawn, at every text size, and the badge sits right of the text column.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w600dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StateTaskRowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val title = "Ship the release"

    private fun item(text: String, effort: Int?, timerTag: String? = null) = DevelopmentEntry.Item(
        task = Task(id = 1, text = text, order = 1, state = DevelopmentState.TO_DO, effort = effort),
        state = DevelopmentState.TO_DO,
        title = text,
        subtitle = null,
        timerTag = timerTag,
    )

    @Composable
    private fun TaskRow(entry: DevelopmentEntry.Item) = StateTaskRow(
        text = entry.task.text,
        title = entry.title,
        subtitle = entry.subtitle,
        state = entry.state,
        onTap = {},
        onPick = {},
        onOpen = {},
        onOpenPage = {},
        effort = entry.task.effort,
        timerTag = entry.timerTag,
    )

    /**
     * Two rows (with effort 13, without) in a width where the title fits on one line only without the badge. The measured
     * heights are taken as [DevelopmentPagedList] takes them; the drawn rows must match, and the badge's row is taller.
     */
    private fun heightFits(size: TextSize, timerTag: String? = null) {
        val measured = mutableListOf<Int>()
        compose.setContent {
            EInkTheme(textSize = size) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val styles = entryStyles()
                val oneLine = measurer.measure(title, styles.title).size.width
                // The state box's 48 dp target, the title on one line, and a few pixels to spare.
                val boxPx = with(density) { EInkTheme.sizes.MinTouchTarget.roundToPx() }
                val widthPx = boxPx + oneLine + 4
                val plain = item(title, null)
                val badged = item(text = title, effort = 13, timerTag = timerTag)
                measured += entryHeightPx(badged, measurer, density, styles, widthPx)
                measured += entryHeightPx(plain, measurer, density, styles, widthPx)
                Column(Modifier.width(with(density) { widthPx.toDp() })) {
                    TaskRow(badged)
                    TaskRow(plain)
                }
            }
        }
        val drawn = compose.onAllNodesWithTag(STATE_ROW_TAG).fetchSemanticsNodes().map { it.size.height }
        assertEquals("$size drawn vs measured", measured, drawn)
        assertTrue("$size: only the badge makes the title wrap ($drawn)", drawn[0] > drawn[1])
    }

    @Test fun measuredHeightWithABadgeMatchesTheDrawnRowAtSizeS() = heightFits(TextSize.S)
    @Test fun measuredHeightWithABadgeMatchesTheDrawnRowAtSizeM() = heightFits(TextSize.M)
    @Test fun measuredHeightWithABadgeMatchesTheDrawnRowAtSizeL() = heightFits(TextSize.L)
    @Test fun measuredHeightWithABadgeMatchesTheDrawnRowAtSizeXL() = heightFits(TextSize.XL)

    // The running task's minutes tag (MVP-129) comes out of the title's width too.
    @Test fun measuredHeightWithATimerTagMatchesTheDrawnRowAtSizeS() = heightFits(TextSize.S, timerTag = "1h 12m")
    @Test fun measuredHeightWithATimerTagMatchesTheDrawnRowAtSizeM() = heightFits(TextSize.M, timerTag = "1h 12m")
    @Test fun measuredHeightWithATimerTagMatchesTheDrawnRowAtSizeL() = heightFits(TextSize.L, timerTag = "1h 12m")
    @Test fun measuredHeightWithATimerTagMatchesTheDrawnRowAtSizeXL() = heightFits(TextSize.XL, timerTag = "1h 12m")

    @Test fun theTimerTagSitsBetweenTheTextColumnAndTheBadge() {
        compose.setContent {
            EInkTheme {
                Column(Modifier.width(300.dp)) { TaskRow(item("Plan", 13, timerTag = "38m")) }
            }
        }
        val text = compose.onNodeWithText("Plan").fetchSemanticsNode().boundsInRoot
        val tag = compose.onNodeWithTag(TIMER_TAG).fetchSemanticsNode().boundsInRoot
        val badge = compose.onNodeWithTag(EFFORT_BADGE_TAG).fetchSemanticsNode().boundsInRoot
        assertTrue("tag ${tag.left} right of the text ${text.right}", tag.left >= text.right)
        assertTrue("badge ${badge.left} right of the tag ${tag.right}", badge.left >= tag.right)
        compose.onNodeWithTag(TIMER_TAG).assertTextEquals("38m")
    }

    @Test fun theBadgeSitsRightOfTheTextColumn() {
        compose.setContent {
            EInkTheme {
                Column(Modifier.width(300.dp)) { TaskRow(item("Plan", 13)) }
            }
        }
        val text = compose.onNodeWithText("Plan").fetchSemanticsNode().boundsInRoot
        val badge = compose.onNodeWithTag(EFFORT_BADGE_TAG).fetchSemanticsNode().boundsInRoot
        assertTrue("badge ${badge.left} right of the text ${text.right}", badge.left >= text.right)
    }
}
