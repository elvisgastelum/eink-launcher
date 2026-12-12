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
        assertSwipes(SwipeDirection.Up, GestureScreen.entries.associateWith { both(SwipeAction.NextPage) })
    }

    @Test
    fun `down focuses the field on the first page of the app list and tasks and otherwise turns to the previous page`() {
        assertSwipes(
            SwipeDirection.Down,
            mapOf(
                GestureScreen.Home to both(SwipeAction.PreviousPage),
                GestureScreen.AppList to (SwipeAction.FocusField to SwipeAction.PreviousPage),
                GestureScreen.Tasks to (SwipeAction.FocusField to SwipeAction.PreviousPage),
                GestureScreen.TaskSubPage to both(SwipeAction.PreviousPage),
                GestureScreen.Other to both(SwipeAction.PreviousPage),
            ),
        )
    }

    @Test
    fun `left to right opens tasks from home, goes home from the app list and is back elsewhere`() {
        assertSwipes(
            SwipeDirection.LeftToRight,
            mapOf(
                GestureScreen.Home to both(SwipeAction.OpenTasks),
                GestureScreen.AppList to both(SwipeAction.GoHome),
                GestureScreen.Tasks to both(SwipeAction.Back),
                GestureScreen.TaskSubPage to both(SwipeAction.Back),
                GestureScreen.Other to both(SwipeAction.Back),
            ),
        )
    }

    @Test
    fun `right to left opens the app list from home, goes home from tasks and does nothing elsewhere`() {
        assertSwipes(
            SwipeDirection.RightToLeft,
            mapOf(
                GestureScreen.Home to both(SwipeAction.OpenAppList),
                GestureScreen.AppList to both(SwipeAction.None),
                GestureScreen.Tasks to both(SwipeAction.GoHome),
                GestureScreen.TaskSubPage to both(SwipeAction.GoHome),
                GestureScreen.Other to both(SwipeAction.None),
            ),
        )
    }
}
