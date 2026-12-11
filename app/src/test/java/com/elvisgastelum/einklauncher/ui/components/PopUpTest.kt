package com.elvisgastelum.einklauncher.ui.components

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PopUpTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sizes = listOf("S", "M", "L", "XL")

    private fun setHost(
        state: PopUpState,
        beforeHost: @androidx.compose.runtime.Composable () -> Unit = {},
        content: @androidx.compose.runtime.Composable () -> Unit = { Text("Beneath") },
    ) {
        compose.setContent {
            EInkTheme {
                beforeHost()
                PopUpHost(Modifier.fillMaxSize(), state = state, content = content)
            }
        }
    }

    private fun showSizes(state: PopUpState, current: Int? = 1, onChoose: (Int) -> Unit = {}) {
        compose.runOnIdle { state.showChoice("Text size", sizes, current, onChoose) }
        compose.waitForIdle()
    }

    @Test
    fun showsTitleOptionsAndCancel() {
        val state = PopUpState()
        setHost(state)
        showSizes(state)
        compose.onNodeWithText("TEXT SIZE").assertIsDisplayed()
        sizes.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.onNodeWithTag(POP_UP_TAG).assertIsDisplayed()
    }

    @Test
    fun currentOptionIsSelected() {
        val state = PopUpState()
        setHost(state)
        showSizes(state, current = 1)
        compose.onNodeWithText("M").assertIsSelected()
        listOf("S", "L", "XL").forEach { compose.onNodeWithText(it).assertIsNotSelected() }
    }

    @Test
    fun nullCurrentSelectsNone() {
        val state = PopUpState()
        setHost(state)
        showSizes(state, current = null)
        sizes.forEach { compose.onNodeWithText(it).assertIsNotSelected() }
    }

    @Test
    fun tappingAnOptionClosesAndChoosesOnce() {
        val state = PopUpState()
        val chosen = mutableListOf<Int>()
        setHost(state)
        showSizes(state) { chosen += it }
        compose.onNodeWithText("L").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertFalse(state.isVisible)
        assertEquals(listOf(2), chosen)
    }

    @Test
    fun cancelClosesWithoutChoice() {
        val state = PopUpState()
        val chosen = mutableListOf<Int>()
        setHost(state)
        showSizes(state) { chosen += it }
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertFalse(state.isVisible)
        assertTrue(chosen.isEmpty())
    }

    @Test
    fun backClosesWithoutChoiceAndBeatsEarlierBackHandlers() {
        val state = PopUpState()
        val chosen = mutableListOf<Int>()
        var earlierBackCalls = 0
        setHost(state, beforeHost = { BackHandler { earlierBackCalls++ } })
        showSizes(state) { chosen += it }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertFalse(state.isVisible)
        assertTrue(chosen.isEmpty())
        assertEquals(0, earlierBackCalls)
    }

    @Test
    fun veilTapClosesButTapInsideBoxDoesNot() {
        val state = PopUpState()
        val chosen = mutableListOf<Int>()
        setHost(state)
        showSizes(state) { chosen += it }
        compose.onNodeWithText("TEXT SIZE").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertIsDisplayed()
        assertTrue(chosen.isEmpty())

        compose.onNodeWithTag(POP_UP_VEIL_TAG).performTouchInput { click(Offset(10f, 10f)) }
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertTrue(chosen.isEmpty())
    }

    @Test
    fun showChoiceRejectsInvalidArguments() {
        val state = PopUpState()
        setHost(state)
        fun fails(options: List<String>, current: Int?) {
            try {
                state.showChoice("T", options, current) {}
                throw AssertionError("expected IllegalArgumentException")
            } catch (_: IllegalArgumentException) {
            }
        }
        fails(emptyList(), null)
        fails(List(7) { "o$it" }, null)
        fails(sizes, 4)
        fails(sizes, -1)
        state.showChoice("T", List(6) { "o$it" }, 0) {}
        assertTrue(state.isVisible)
    }

    @Test
    fun contentBeneathIsHiddenFromSemanticsWhileShowing() {
        val state = PopUpState()
        setHost(state)
        compose.onNodeWithText("Beneath").assertIsDisplayed()
        showSizes(state)
        compose.onNodeWithText("Beneath").assertDoesNotExist()
        compose.runOnIdle { state.dismiss() }
        compose.waitForIdle()
        compose.onNodeWithText("Beneath").assertExists()
    }

    @Test
    fun veilCoversTheWholeHostEvenWhenContentIsPadded() {
        val state = PopUpState()
        setHost(state, content = { Box(Modifier.fillMaxSize().padding(40.dp)) { Text("Beneath") } })
        showSizes(state)
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val veil = compose.onNodeWithTag(POP_UP_VEIL_TAG).getUnclippedBoundsInRoot()
        assertEquals(root, veil)
    }

    @Test
    fun rowsAndCancelAreAtLeastMinTouchTarget() {
        val state = PopUpState()
        setHost(state)
        showSizes(state)
        sizes.forEach { compose.onNodeWithText(it).assertHeightIsAtLeast(48.dp) }
        compose.onNodeWithText("Cancel").assertHeightIsAtLeast(48.dp)
    }

    private fun showConfirm(state: PopUpState) {
        compose.runOnIdle {
            state.show {
                Text("Clear 2 tasks?")
                TextAction("Cancel", onClick = state::dismiss)
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun showDrawsCallerContentInsideTheFrameAndCancelCloses() {
        val state = PopUpState()
        setHost(state)
        showConfirm(state)
        compose.onNodeWithTag(POP_UP_TAG).assertIsDisplayed()
        compose.onNodeWithText("Clear 2 tasks?").assertIsDisplayed()
        compose.onNode(hasText("Clear 2 tasks?").and(hasAnyAncestor(hasTestTag(POP_UP_TAG)))).assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertFalse(state.isVisible)
    }

    @Test
    fun backClosesAShownPopUp() {
        val state = PopUpState()
        setHost(state)
        showConfirm(state)
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertFalse(state.isVisible)
    }

    @Test
    fun aSecondPopUpReplacesTheFirst() {
        val state = PopUpState()
        setHost(state)
        showConfirm(state)
        showSizes(state)
        compose.onNodeWithText("Clear 2 tasks?").assertDoesNotExist()
        compose.onNodeWithText("TEXT SIZE").assertIsDisplayed()
        compose.onAllNodesWithTag(POP_UP_TAG).assertCountEquals(1)
        showConfirm(state)
        compose.onNodeWithText("TEXT SIZE").assertDoesNotExist()
        compose.onNodeWithText("Clear 2 tasks?").assertIsDisplayed()
        compose.onAllNodesWithTag(POP_UP_TAG).assertCountEquals(1)
    }

    @Test
    fun theVeilIsHiddenFromAccessibilityButStillFindable() {
        val state = PopUpState()
        setHost(state)
        showSizes(state)
        compose.onNodeWithTag(POP_UP_VEIL_TAG).assertExists().assertHasNoClickAction()
    }

    @Test
    fun aTapAndASwipeOnTheVeilNeverReachTheScreenBeneath() {
        val state = PopUpState()
        var clicks = 0
        var drags = 0
        setHost(state) {
            Box(
                Modifier.fillMaxSize()
                    .noMotionClickable { clicks++ }
                    .pointerInput(Unit) { detectDragGestures { _, _ -> drags++ } },
            ) { Text("Beneath") }
        }
        showSizes(state)
        compose.onNodeWithTag(POP_UP_VEIL_TAG).performTouchInput { swipeUp() }
        compose.waitForIdle()
        // A swipe ending inside the veil counts as a tap on it, so the pop-up may close; open it again for the tap.
        showSizes(state)
        compose.onNodeWithTag(POP_UP_VEIL_TAG).performTouchInput { click(Offset(10f, 10f)) }
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertEquals(0, clicks)
        assertEquals(0, drags)
    }

    private var content = Color.Unspecified
    private var grey = Color.Unspecified

    private fun setHostWithColours(state: PopUpState) = setHost(state, beforeHost = {
        content = EInkTheme.colors.content
        grey = EInkTheme.colors.divider
    })

    private fun colorOf(text: String): Color {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.style.color
    }

    @Test
    fun optionsAreDrawnInTheContentColourByDefault() {
        val state = PopUpState()
        setHostWithColours(state)
        showSizes(state)
        sizes.forEach { assertEquals(it, content, colorOf(it)) }
    }

    @Test
    fun greyedOptionsAreDrawnInTheDividerGreyAndStayChoosable() {
        val state = PopUpState()
        val chosen = mutableListOf<Int>()
        setHostWithColours(state)
        compose.runOnIdle {
            state.showChoice("Priority", listOf("! High", "Medium", "Low"), current = 2, onChoose = { chosen += it }, greyed = setOf(2))
        }
        compose.waitForIdle()
        assertEquals(grey, colorOf("Low"))
        assertEquals(content, colorOf("Medium"))
        assertEquals(content, colorOf("! High"))
        compose.onNodeWithText("Low").assertIsSelected().performClick()
        compose.waitForIdle()
        assertEquals(listOf(2), chosen)
        assertFalse(state.isVisible)
    }

    @Test
    fun showChoiceRejectsGreyedIndicesOutsideTheOptions() {
        val state = PopUpState()
        setHost(state)
        assertThrows(IllegalArgumentException::class.java) {
            state.showChoice("Priority", listOf("High", "Low"), current = null, onChoose = {}, greyed = setOf(2))
        }
        assertFalse(state.isVisible)
    }

    private fun showSheet(state: PopUpState) {
        compose.runOnIdle {
            state.showSheet {
                Text("Buy coffee filters")
                Text("Edit")
                TextAction("Cancel", onClick = state::dismiss)
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun showSheetDrawsCallerContentAtTheBottomOverTheWholeHost() {
        val state = PopUpState()
        setHost(state, content = { Box(Modifier.fillMaxSize().padding(40.dp)) { Text("Beneath") } })
        showSheet(state)
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        assertEquals(root, compose.onNodeWithTag(POP_UP_TAG).getUnclippedBoundsInRoot())
        compose.onNode(hasText("Buy coffee filters").and(hasAnyAncestor(hasTestTag(POP_UP_TAG)))).assertIsDisplayed()
        // Anchored to the bottom: the last row sits in the lower half of the screen.
        assertTrue(compose.onNodeWithText("Cancel").getUnclippedBoundsInRoot().top > root.bottom / 2)
        compose.onNodeWithText("Beneath").assertDoesNotExist()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
        assertFalse(state.isVisible)
    }

    @Test
    fun aTapOnTheDimmedScreenOrBackClosesASheetButATapInsideDoesNot() {
        val state = PopUpState()
        var earlierBackCalls = 0
        setHost(state, beforeHost = { BackHandler { earlierBackCalls++ } })
        showSheet(state)
        compose.onNodeWithText("Buy coffee filters").performClick()
        compose.waitForIdle()
        assertTrue(state.isVisible)
        compose.onNodeWithTag(POP_UP_TAG).performTouchInput { click(Offset(10f, 10f)) }
        compose.waitForIdle()
        assertFalse(state.isVisible)

        showSheet(state)
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertFalse(state.isVisible)
        assertEquals(0, earlierBackCalls)
    }

    @Test
    fun theSheetVeilIsHiddenFromAccessibilityButStillFindable() {
        val state = PopUpState()
        setHost(state)
        showSheet(state)
        compose.onNodeWithTag(POP_UP_VEIL_TAG).assertExists().assertHasNoClickAction()
    }

    @Test
    fun aSheetAndAFrameReplaceEachOther() {
        val state = PopUpState()
        setHost(state)
        showSheet(state)
        showSizes(state)
        compose.onNodeWithText("Buy coffee filters").assertDoesNotExist()
        compose.onAllNodesWithTag(POP_UP_TAG).assertCountEquals(1)
        showSheet(state)
        compose.onNodeWithText("TEXT SIZE").assertDoesNotExist()
        compose.onAllNodesWithTag(POP_UP_TAG).assertCountEquals(1)
    }
}
