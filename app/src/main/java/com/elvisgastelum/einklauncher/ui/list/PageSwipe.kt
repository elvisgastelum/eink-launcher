package com.elvisgastelum.einklauncher.ui.list

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** How far a finger must travel along its dominant axis before the drag counts as a page swipe. */
val PageSwipeThreshold: Dp = 48.dp

/**
 * Calls [onNext] (drag up or left) or [onPrevious] (drag down or right) once when a drag ends with
 * at least [PageSwipeThreshold] of travel along its dominant axis. Nothing follows the finger:
 * the result is a single instant page change.
 */
@Composable
fun Modifier.onPageSwipe(onNext: () -> Unit, onPrevious: () -> Unit): Modifier {
    val currentNext by rememberUpdatedState(onNext)
    val currentPrevious by rememberUpdatedState(onPrevious)
    val threshold = with(LocalDensity.current) { PageSwipeThreshold.toPx() }
    return pointerInput(threshold) {
        var dragX = 0f
        var dragY = 0f
        detectDragGestures(
            onDragStart = {
                dragX = 0f
                dragY = 0f
            },
            onDragEnd = {
                val travel = if (abs(dragY) >= abs(dragX)) dragY else dragX
                if (travel <= -threshold) {
                    currentNext()
                } else if (travel >= threshold) {
                    currentPrevious()
                }
            },
            onDragCancel = {
                dragX = 0f
                dragY = 0f
            },
        ) { change, dragAmount ->
            change.consume()
            dragX += dragAmount.x
            dragY += dragAmount.y
        }
    }
}
