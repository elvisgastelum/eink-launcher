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
    /** Home, between Tasks and the app list. */
    Home,

    /** The app list, search included (the list with a query typed). */
    AppList,

    /** The Tasks list, whose first page leads to its Add field. */
    Tasks,

    /** A page Tasks opens over its list: Completed and the due date month page. */
    TaskSubPage,

    /** Every other screen: Settings and its pages, the pickers, About, permission pages and LAN sharing. */
    Other,
}

/** What a finished swipe does. */
enum class SwipeAction {
    /** Turns to the next page; the screen ignores it on its last page. */
    NextPage,

    /** Turns to the previous page; the screen ignores it on its first page. */
    PreviousPage,

    /** Opens Tasks. */
    OpenTasks,

    /** Opens the app list. */
    OpenAppList,

    /** Closes the screen to home, through the screen's own close. */
    GoHome,

    /** Android's Back. */
    Back,

    /** Focuses the screen's text field (the app list's search, the Tasks Add field) and opens the keyboard. */
    FocusField,

    /** Nothing. */
    None,
}

/**
 * The one place that decides what a swipe means on each screen: the owner's fixed map, the same whatever gesture
 * bindings are saved (those stay in storage, unused). Home sits between Tasks and the app list: its left-to-right
 * swipe opens Tasks and its right-to-left swipe opens the app list, and each of those screens leads back home with
 * the opposite swipe. Up and down turn pages on every screen; on the first page, which has no previous page, down
 * focuses the app list's search field or the Tasks Add field instead. Left to right is Android's Back on Tasks, its
 * sub-pages and every other screen; right to left does nothing on the app list and the other screens.
 *
 * [onFirstPage] is whether the screen shows its first page.
 */
fun resolveSwipe(screen: GestureScreen, direction: SwipeDirection, onFirstPage: Boolean): SwipeAction =
    when (direction) {
        SwipeDirection.Up -> SwipeAction.NextPage
        SwipeDirection.Down -> when {
            onFirstPage && (screen == GestureScreen.AppList || screen == GestureScreen.Tasks) -> SwipeAction.FocusField
            else -> SwipeAction.PreviousPage
        }
        SwipeDirection.LeftToRight -> when (screen) {
            GestureScreen.Home -> SwipeAction.OpenTasks
            GestureScreen.AppList -> SwipeAction.GoHome
            GestureScreen.Tasks, GestureScreen.TaskSubPage, GestureScreen.Other -> SwipeAction.Back
        }
        SwipeDirection.RightToLeft -> when (screen) {
            GestureScreen.Home -> SwipeAction.OpenAppList
            GestureScreen.Tasks, GestureScreen.TaskSubPage -> SwipeAction.GoHome
            GestureScreen.AppList, GestureScreen.Other -> SwipeAction.None
        }
    }

/**
 * The [screen] the gestures below it belong to, with that screen's own handlers: [onGoHome] closes the screen to
 * home, [onFocusField] focuses its text field and opens the keyboard (null while it has none to focus), and
 * [onLongPress], when not null, replaces the long-press on empty space that opens Settings (a Settings page opens
 * its section list instead).
 */
@Stable
class ScreenGestures(
    val screen: GestureScreen,
    val onGoHome: () -> Unit = {},
    val onFocusField: (() -> Unit)? = null,
    val onLongPress: (() -> Unit)? = null,
)

/** The screen [launcherGestures] resolves swipes for: [GestureScreen.Other] unless a screen provides its own. */
val LocalScreenGestures = compositionLocalOf { ScreenGestures(GestureScreen.Other) }

/** Names the screen of every [launcherGestures] in [content], with that screen's own handlers. */
@Composable
fun ProvideScreenGestures(gestures: ScreenGestures, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalScreenGestures provides gestures, content = content)
}
