package com.elvisgastelum.einklauncher.ui.gestures

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenGesturesTest {
    private fun both(action: SwipeAction) = action to action

    /**
     * Asserts [resolveSwipe] for [direction] on every screen, on its first page and a later one. [expected] must name
     * every [GestureScreen] entry, so a new screen fails here until its swipes are written down.
     */
    private fun assertSwipes(
        direction: SwipeDirection,
        expected: Map<GestureScreen, Pair<SwipeAction, SwipeAction>>,
    ) {
        assertEquals("expected table must name every GestureScreen", GestureScreen.entries.toSet(), expected.keys)
        expected.forEach { (screen, actions) ->
            assertEquals(
                "$screen $direction on the first page",
                actions.first,
                resolveSwipe(screen, direction, onFirstPage = true),
            )
            assertEquals(
                "$screen $direction on a later page",
                actions.second,
                resolveSwipe(screen, direction, onFirstPage = false),
            )
        }
    }

    @Test
    fun `up turns to the next page on every screen`() {
        assertSwipes(
            SwipeDirection.Up,
            mapOf(
                GestureScreen.Home to both(SwipeAction.NextPage),
                GestureScreen.AppList to both(SwipeAction.NextPage),
                GestureScreen.Tasks to both(SwipeAction.NextPage),
                GestureScreen.Other to both(SwipeAction.NextPage),
            ),
        )
    }

    @Test
    fun `down focuses search only on the app list first page and otherwise turns to the previous page`() {
        assertSwipes(
            SwipeDirection.Down,
            mapOf(
                GestureScreen.Home to both(SwipeAction.PreviousPage),
                GestureScreen.AppList to (SwipeAction.FocusSearch to SwipeAction.PreviousPage),
                GestureScreen.Tasks to both(SwipeAction.PreviousPage),
                GestureScreen.Other to both(SwipeAction.PreviousPage),
            ),
        )
    }

    @Test
    fun `left to right goes home on the app list and runs the saved binding elsewhere`() {
        assertSwipes(
            SwipeDirection.LeftToRight,
            mapOf(
                GestureScreen.Home to both(SwipeAction.SavedLeftToRight),
                GestureScreen.AppList to both(SwipeAction.GoHome),
                GestureScreen.Tasks to both(SwipeAction.SavedLeftToRight),
                GestureScreen.Other to both(SwipeAction.SavedLeftToRight),
            ),
        )
    }

    @Test
    fun `right to left goes home on tasks and runs the saved binding elsewhere`() {
        assertSwipes(
            SwipeDirection.RightToLeft,
            mapOf(
                GestureScreen.Home to both(SwipeAction.SavedRightToLeft),
                GestureScreen.AppList to both(SwipeAction.SavedRightToLeft),
                GestureScreen.Tasks to both(SwipeAction.GoHome),
                GestureScreen.Other to both(SwipeAction.SavedRightToLeft),
            ),
        )
    }
}
