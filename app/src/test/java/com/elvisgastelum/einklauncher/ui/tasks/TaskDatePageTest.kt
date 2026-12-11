package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TaskDatePageTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 10)
    private val sets = mutableListOf<LocalDate>()
    private var clears = 0
    private var backs = 0

    private fun show(initial: LocalDate = LocalDate.of(2026, 12, 12), locale: Locale = Locale.US) {
        compose.setContent {
            EInkTheme {
                TaskDatePage(
                    initial = initial,
                    today = today,
                    locale = locale,
                    onSet = { sets += it },
                    onClear = { clears++ },
                    onBack = { backs++ },
                )
            }
        }
    }

    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun swipeUp() = compose.onNodeWithTag(TASK_DATE_PAGE_TAG).performTouchInput {
        swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.3f), durationMillis = 200)
    }

    private fun swipeDown() = compose.onNodeWithTag(TASK_DATE_PAGE_TAG).performTouchInput {
        swipe(Offset(width / 2f, height * 0.3f), Offset(width / 2f, height * 0.7f), durationMillis = 200)
    }

    @Test
    fun opensOnTheMonthOfTheInitialDay() {
        show()
        compose.onNodeWithText("Due date").assertExists()
        compose.onNodeWithText("Back").assertExists()
        compose.onNodeWithText("December 2026").assertExists()
        action("Set Sat, Dec 12")
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
    }

    @Test
    fun weeksStartOnTheLocalesFirstDay() {
        show(locale = Locale.UK)
        val first = compose.onNodeWithText("1").fetchSemanticsNode().boundsInRoot
        val monday = compose.onNodeWithText("7").fetchSemanticsNode().boundsInRoot
        // 1 December 2026 is a Tuesday: second column, the same column as Tuesday the 8th, right of Monday the 7th.
        assertTrue(first.left > monday.left)
        assertEquals(compose.onNodeWithText("8").fetchSemanticsNode().boundsInRoot.left, first.left, 0.5f)
    }

    @Test
    fun choosingADaySelectsItAndSetsIt() {
        show()
        compose.onNodeWithText("12").assertIsSelected()
        compose.onNodeWithText("13").assertIsNotSelected()
        compose.onNodeWithText("18").performClick()
        compose.onNodeWithText("18").assertIsSelected()
        compose.onNodeWithText("12").assertIsNotSelected()
        action("Set Fri, Dec 18").performClick()
        assertEquals(listOf(LocalDate.of(2026, 12, 18)), sets)
    }

    @Test
    fun arrowsChangeTheMonthButNotTheChosenDay() {
        show()
        compose.onNodeWithContentDescription("Next month").performClick()
        compose.onNodeWithText("January 2027").assertExists()
        action("Set Sat, Dec 12").assertExists()
        compose.onNodeWithContentDescription("Previous month").performClick()
        compose.onNodeWithContentDescription("Previous month").performClick()
        compose.onNodeWithText("November 2026").assertExists()
    }

    @Test
    fun swipingChangesTheMonth() {
        show()
        swipeUp()
        compose.onNodeWithText("January 2027").assertExists()
        swipeDown()
        swipeDown()
        compose.onNodeWithText("November 2026").assertExists()
    }

    @Test
    fun clearAndBackCallTheirHandlers() {
        show()
        action("Clear").performClick()
        assertEquals(1, clears)
        assertTrue(sets.isEmpty())
        action("Back").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun aDayOfAnotherMonthCanBeChosen() {
        show()
        compose.onNodeWithContentDescription("Next month").performClick()
        compose.onNodeWithText("5").performClick()
        action("Set Tue, Jan 5, 2027").performClick()
        assertEquals(listOf(LocalDate.of(2027, 1, 5)), sets)
    }
}
