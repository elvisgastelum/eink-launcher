package com.elvisgastelum.einklauncher.ui.nomotion

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * The launcher's safe area: the status bar, the display cutout, the navigation bars (three-button navigation) and the
 * bottom gesture strip (mandatory system gestures; gesture navigation reports a navigation bar of 0 but still owns
 * that strip). The side zones for the Back gesture are not part of it. Left and right both take the larger of the
 * two sides, so the margins stay equal.
 */
val WindowInsets.Companion.launcherSafeArea: WindowInsets
    @Composable
    get() = EqualSidesInsets(
        WindowInsets.statusBars
            .union(WindowInsets.displayCutout)
            .union(WindowInsets.navigationBars)
            .union(WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom)),
    )

/**
 * Pads by the [launcherSafeArea] and, when [keyboard] is true, at the bottom by the IME's final inset when that is
 * larger. The app shell applies it once around every screen, so screens never pad by window insets themselves; it
 * leaves the keyboard out for home only, which has no text field of its own. The keyboard counts only at its end
 * state, never frame by frame.
 */
@Composable
fun Modifier.safeAreaAndImeFinalPadding(keyboard: Boolean = true): Modifier {
    // Both are read outside the `if`: reads inside a branch are replaced when [keyboard] flips, so every inset accessor
    // is forgotten at once, the window-inset listener detaches and reattaches, and the padding drops to 0 until the
    // next dispatch.
    val safeArea = WindowInsets.launcherSafeArea
    val ime = WindowInsets.imeAnimationTarget
    return this.windowInsetsPadding(if (keyboard) safeArea.union(ime) else safeArea)
}

/**
 * Bottom and horizontal padding by the [launcherSafeArea] and the IME's final inset, whichever is larger, for content
 * anchored to the bottom of an overlay that covers the whole screen: it clears the navigation bars, the bottom
 * gesture strip and the display cutout, and the keyboard counts only at its end state.
 */
@Composable
fun Modifier.imeFinalAndNavigationBarsPadding(): Modifier = this.windowInsetsPadding(
    WindowInsets.launcherSafeArea
        .union(WindowInsets.imeAnimationTarget)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
)

/** [insets] with its left and right sides both set to the larger of the two. */
private class EqualSidesInsets(private val insets: WindowInsets) : WindowInsets {
    override fun getLeft(density: Density, layoutDirection: LayoutDirection): Int = side(density, layoutDirection)

    override fun getTop(density: Density): Int = insets.getTop(density)

    override fun getRight(density: Density, layoutDirection: LayoutDirection): Int = side(density, layoutDirection)

    override fun getBottom(density: Density): Int = insets.getBottom(density)

    private fun side(density: Density, layoutDirection: LayoutDirection): Int =
        maxOf(insets.getLeft(density, layoutDirection), insets.getRight(density, layoutDirection))

    override fun equals(other: Any?): Boolean = other is EqualSidesInsets && other.insets == insets

    override fun hashCode(): Int = insets.hashCode()

    override fun toString(): String = "EqualSidesInsets($insets)"
}
