package com.elvisgastelum.einklauncher.ui.gestures

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity

/**
 * The launcher-wide gesture handlers, provided once above the screens with [ProvideLauncherGestures]: home's
 * sideways swipes open Tasks ([onOpenTasks]) and the app list ([onOpenAppList]), a double tap refreshes the screen
 * ([onDoubleTap]) and a long-press on empty space opens Settings ([onOpenSettings], none when null). A swipe that
 * [resolveSwipe] makes Back presses Android's Back, unless [onBack] is set to run instead (first-time setup sets it to
 * do nothing). They are fixed: saved gesture bindings are not read.
 */
@Stable
class LauncherGestureActions(
    val onOpenTasks: () -> Unit = {},
    val onOpenAppList: () -> Unit = {},
    val onDoubleTap: () -> Unit = {},
    val onOpenSettings: (() -> Unit)? = null,
    val onBack: (() -> Unit)? = null,
)

/** The handlers [launcherGestures] reads; the default does nothing. */
val LocalLauncherGestureActions = compositionLocalOf { LauncherGestureActions() }

/** Provides [actions] to every [launcherGestures] below. */
@Composable
fun ProvideLauncherGestures(actions: LauncherGestureActions, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLauncherGestureActions provides actions, content = content)
}

/**
 * The one gesture arbiter a screen puts on its root or page container. A drag of at least
 * [GestureSwipeThreshold] does exactly one thing, which [resolveSwipe] picks from its dominant axis and the
 * screen provided with [ProvideScreenGestures] ([GestureScreen.Other] when none is): up is [onNextPage],
 * down is [onPreviousPage] (or the screen's field on its first page, as [isFirstPage] tells), and the
 * sideways swipes open Tasks or the app list through the provided [LauncherGestureActions], close the
 * screen to home, or press Android's Back (which runs the screen's own Back, as the system Back does, and
 * does nothing where nothing handles Back) unless the provided actions replace it. A shorter drag calls
 * nothing. Double tap goes to the provided actions. A long press runs [onLongPress] when
 * not null, else the screen's own long press, else the provided [LauncherGestureActions.onOpenSettings].
 * Nothing follows the finger.
 *
 * Why this works: detectTapGestures waits for an unconsumed down, and clickable children
 * (noMotionClickable) consume their down, so double tap and long-press only fire on empty space and
 * row taps fire on finger up without the double-tap wait; rows with a long-press of their own keep it. The
 * swipe loop accepts consumed downs, so a swipe starting on a row is still recognised, and consuming the
 * moves after touch slop cancels the row's click. A child that consumes its own moves (for example a
 * letter-index slide strip) keeps its gesture, because the slop detection here gives up on already-consumed
 * moves.
 */
@Composable
fun Modifier.launcherGestures(
    onNextPage: () -> Unit = {},
    onPreviousPage: () -> Unit = {},
    onLongPress: (() -> Unit)? = null,
    isFirstPage: () -> Boolean = { true },
): Modifier {
    val actions by rememberUpdatedState(LocalLauncherGestureActions.current)
    val screen by rememberUpdatedState(LocalScreenGestures.current)
    val backDispatcher by rememberUpdatedState(LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher)
    val currentIsFirstPage by rememberUpdatedState(isFirstPage)
    val currentNext by rememberUpdatedState(onNextPage)
    val currentPrevious by rememberUpdatedState(onPreviousPage)
    val longPress by rememberUpdatedState(
        onLongPress ?: LocalScreenGestures.current.onLongPress ?: LocalLauncherGestureActions.current.onOpenSettings,
    )
    val hasLongPress = longPress != null
    val threshold = with(LocalDensity.current) { GestureSwipeThreshold.toPx() }
    return this
        .pointerInput(hasLongPress) {
            detectTapGestures(
                onDoubleTap = { actions.onDoubleTap() },
                onLongPress = if (hasLongPress) { _ -> longPress?.invoke() } else null,
            )
        }
        .pointerInput(threshold) {
            awaitEachGesture {
                // Consumed downs are accepted so a swipe can start on a clickable row.
                val down = awaitFirstDown(requireUnconsumed = false)
                var last = down.position
                val slop = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                if (slop != null) {
                    last = slop.position
                    val finished = drag(slop.id) { change ->
                        change.consume()
                        last = change.position
                    }
                    if (finished) {
                        // Travel counts from the down position, touch slop included.
                        val direction = classifySwipe(last.x - down.position.x, last.y - down.position.y, threshold)
                        if (direction != null) {
                            when (resolveSwipe(screen.screen, direction, currentIsFirstPage())) {
                                SwipeAction.NextPage -> currentNext()
                                SwipeAction.PreviousPage -> currentPrevious()
                                SwipeAction.OpenTasks -> actions.onOpenTasks()
                                SwipeAction.OpenAppList -> actions.onOpenAppList()
                                SwipeAction.GoHome -> screen.onGoHome()
                                SwipeAction.Back -> {
                                    val back = actions.onBack
                                    // Only where something handles Back: a swipe never finishes the activity.
                                    if (back != null) {
                                        back()
                                    } else {
                                        backDispatcher?.takeIf { it.hasEnabledCallbacks() }?.onBackPressed()
                                    }
                                }
                                SwipeAction.FocusField -> screen.onFocusField?.invoke()
                                SwipeAction.None -> Unit
                            }
                        }
                    }
                }
            }
        }
}
