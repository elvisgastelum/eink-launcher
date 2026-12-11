package com.elvisgastelum.einklauncher.ui.gestures

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf

/**
 * The screens whose swipes [resolveSwipe] tells apart. A screen names itself once with [ProvideScreenGestures]; a
 * screen that does not is [Other].
 */
enum class GestureScreen {
    /** Home: every sideways swipe runs the owner's saved binding. */
    Home,

    /** The app list, search included (the list with a query typed). */
    AppList,

    /** Tasks: its list, the Completed page and the due date month page. */
    Tasks,

    /** Every other screen: Settings and its pages, the pickers, About, permission pages, first run and LAN sharing. */
    Other,
}

/** What a finished swipe does. */
enum class SwipeAction {
    /** Turns to the next page; the screen ignores it on its last page. */
    NextPage,

    /** Turns to the previous page; the screen ignores it on its first page. */
    PreviousPage,

    /** Runs the action saved for "Swipe left to right". */
    SavedLeftToRight,

    /** Runs the action saved for "Swipe right to left". */
    SavedRightToLeft,

    /** Closes the screen to home, through the screen's own close. */
    GoHome,

    /** Focuses the search field and opens the keyboard. */
    FocusSearch,
}

/**
 * The one place that decides what a swipe means on each screen, so the same swipe does the matching thing wherever
 * it is made and builds muscle memory. Home sits between Tasks and the app list: by default its left-to-right swipe
 * opens Tasks and its right-to-left swipe opens the app list (the owner's saved bindings, which stay configurable),
 * and each of those screens leads back home with the opposite swipe, whatever the bindings are. Up and down turn
 * pages on every screen; on the app list's first page, which has no previous page, down focuses the search field
 * instead. Every other sideways swipe runs its saved binding, as on home. Double tap runs its saved binding on every
 * screen, and long press is each screen's own.
 *
 * [onFirstPage] is whether the screen shows its first page.
 */
fun resolveSwipe(screen: GestureScreen, direction: SwipeDirection, onFirstPage: Boolean): SwipeAction =
    when (direction) {
        SwipeDirection.Up -> SwipeAction.NextPage
        SwipeDirection.Down ->
            if (screen == GestureScreen.AppList && onFirstPage) SwipeAction.FocusSearch else SwipeAction.PreviousPage
        SwipeDirection.LeftToRight -> when (screen) {
            GestureScreen.AppList -> SwipeAction.GoHome
            GestureScreen.Home, GestureScreen.Tasks, GestureScreen.Other -> SwipeAction.SavedLeftToRight
        }
        SwipeDirection.RightToLeft -> when (screen) {
            GestureScreen.Tasks -> SwipeAction.GoHome
            GestureScreen.Home, GestureScreen.AppList, GestureScreen.Other -> SwipeAction.SavedRightToLeft
        }
    }

/**
 * The [screen] the gestures below it belong to, with that screen's own handlers for what [resolveSwipe] gives it:
 * [onGoHome] closes the screen to home and [onFocusSearch] focuses its search field and opens the keyboard.
 */
@Stable
class ScreenGestures(
    val screen: GestureScreen,
    val onGoHome: () -> Unit = {},
    val onFocusSearch: () -> Unit = {},
)

/** The screen [launcherGestures] resolves swipes for: [GestureScreen.Other] unless a screen provides its own. */
val LocalScreenGestures = compositionLocalOf { ScreenGestures(GestureScreen.Other) }

/** Names the screen of every [launcherGestures] in [content], with that screen's own handlers. */
@Composable
fun ProvideScreenGestures(gestures: ScreenGestures, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalScreenGestures provides gestures, content = content)
}
