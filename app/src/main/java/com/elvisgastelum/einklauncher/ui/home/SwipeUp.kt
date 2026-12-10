package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How far a finger must travel upwards before the gesture counts as a swipe up. */
val SwipeUpThreshold: Dp = 48.dp

/**
 * Calls [onSwipeUp] once when a vertical drag ends at least [SwipeUpThreshold] above where it
 * started. Nothing follows the finger: the result is a single instant screen swap.
 */
@Composable
fun Modifier.onSwipeUp(onSwipeUp: () -> Unit): Modifier {
    val current by rememberUpdatedState(onSwipeUp)
    val threshold = with(LocalDensity.current) { SwipeUpThreshold.toPx() }
    return pointerInput(threshold) {
        var dragged = 0f
        detectVerticalDragGestures(
            onDragStart = { dragged = 0f },
            onDragEnd = { if (dragged <= -threshold) current() },
            onDragCancel = { dragged = 0f },
        ) { change, dragAmount ->
            change.consume()
            dragged += dragAmount
        }
    }
}
