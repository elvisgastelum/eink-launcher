package com.elvisgastelum.einklauncher.ui.gestures

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** How far a finger must travel along its dominant axis before a drag counts as a swipe. */
val GestureSwipeThreshold: Dp = 48.dp

/** The four swipe directions the launcher recognises. */
enum class SwipeDirection { Up, Down, LeftToRight, RightToLeft }

/**
 * Classifies a finished drag by its dominant axis (vertical when the travel is equal). Returns null
 * when the travel along the dominant axis is shorter than [thresholdPx].
 */
fun classifySwipe(dragX: Float, dragY: Float, thresholdPx: Float): SwipeDirection? =
    if (abs(dragY) >= abs(dragX)) {
        when {
            dragY <= -thresholdPx -> SwipeDirection.Up
            dragY >= thresholdPx -> SwipeDirection.Down
            else -> null
        }
    } else {
        when {
            dragX >= thresholdPx -> SwipeDirection.LeftToRight
            dragX <= -thresholdPx -> SwipeDirection.RightToLeft
            else -> null
        }
    }
