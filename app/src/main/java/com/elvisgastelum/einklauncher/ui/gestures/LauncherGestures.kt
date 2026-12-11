package com.elvisgastelum.einklauncher.ui.gestures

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
 * The global gesture handlers, provided once above the screens with [ProvideLauncherGestures]
 * (MVP-51 wires the saved bindings). A screen whose swipes mean something of its own names itself with
 * [ProvideScreenGestures] instead, and [resolveSwipe] decides when these run.
 */
@Stable
class LauncherGestureActions(
    val onSwipeLeftToRight: () -> Unit = {},
    val onSwipeRightToLeft: () -> Unit = {},
    val onDoubleTap: () -> Unit = {},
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
 * down is [onPreviousPage] (or the screen's own action on its first page, as [isFirstPage] tells), and
 * left-to-right and right-to-left go to the provided [LauncherGestureActions] unless the screen leads
 * home with them. A shorter drag calls nothing. Double tap goes to the provided actions and
 * [onLongPress] (when not null) handles a long press. Nothing follows the finger.
 *
 * Why this works: detectTapGestures waits for an unconsumed down, and clickable children
 * (noMotionClickable) consume their down, so double tap and long-press only fire on empty space and
 * row taps fire on finger up without the double-tap wait. The swipe loop accepts consumed downs, so
 * a swipe starting on a row is still recognised, and consuming the moves after touch slop cancels
 * the row's click. A child that consumes its own moves (for example a letter-index slide strip) keeps
 * its gesture, because the slop detection here gives up on already-consumed moves.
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
    val currentIsFirstPage by rememberUpdatedState(isFirstPage)
    val currentNext by rememberUpdatedState(onNextPage)
    val currentPrevious by rememberUpdatedState(onPreviousPage)
    val currentLongPress by rememberUpdatedState(onLongPress)
    val hasLongPress = onLongPress != null
    val threshold = with(LocalDensity.current) { GestureSwipeThreshold.toPx() }
    return this
        .pointerInput(hasLongPress) {
            detectTapGestures(
                onDoubleTap = { actions.onDoubleTap() },
                onLongPress = if (hasLongPress) { _ -> currentLongPress?.invoke() } else null,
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
                                SwipeAction.SavedLeftToRight -> actions.onSwipeLeftToRight()
                                SwipeAction.SavedRightToLeft -> actions.onSwipeRightToLeft()
                                SwipeAction.GoHome -> screen.onGoHome()
                                SwipeAction.FocusSearch -> screen.onFocusSearch()
                            }
                        }
                    }
                }
            }
        }
}
