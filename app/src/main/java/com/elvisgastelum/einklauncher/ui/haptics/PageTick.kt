package com.elvisgastelum.einklauncher.ui.haptics

import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import com.elvisgastelum.einklauncher.data.settings.HapticFeedback

/**
 * Performs one feedback of [HapticFeedbackConstants]: the screen's view on a device, which needs no permission, or a
 * fake that records them in tests.
 */
fun interface Haptics {
    fun perform(feedbackConstant: Int)
}

/** The [Haptics] page ticks go through. Null, the default, means the composition's own view. */
val LocalHaptics = staticCompositionLocalOf<Haptics?> { null }

/** The "Haptic feedback" choice page ticks follow. The app provides the stored one; until it does, the default. */
val LocalHapticFeedbackSetting = compositionLocalOf { HapticFeedback.DEFAULT }

/**
 * The [HapticFeedbackConstants] feedback one page tick performs at [strength], or null for none (Off). Light is
 * SEGMENT_TICK, a light tick made for stepping past one discrete unit such as a page (CLOCK_TICK is fainter, made for
 * ticks that repeat quickly); Strong is LONG_PRESS, the platform's heavy click. Neither needs the VIBRATE permission,
 * and both stay silent when the system's touch feedback is off.
 */
fun pageTickFeedback(strength: HapticFeedback): Int? = when (strength) {
    HapticFeedback.OFF -> null
    HapticFeedback.LIGHT -> HapticFeedbackConstants.SEGMENT_TICK
    HapticFeedback.STRONG -> HapticFeedbackConstants.LONG_PRESS
}

/**
 * One page tick at the chosen [LocalHapticFeedbackSetting] strength, through [LocalHaptics]; nothing when Off. Call it
 * once for each page change the user makes (a swipe or a tap that lands on another page), never for a page the screen
 * moves to by itself.
 */
@Composable
fun rememberPageTick(): () -> Unit {
    val strength = LocalHapticFeedbackSetting.current
    val haptics = LocalHaptics.current
    val view = LocalView.current
    return remember(strength, haptics, view) {
        val performer = haptics ?: Haptics { view.performHapticFeedback(it) }
        val tick: () -> Unit = { pageTickFeedback(strength)?.let(performer::perform) }
        tick
    }
}
