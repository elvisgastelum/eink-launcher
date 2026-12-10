package com.elvisgastelum.einklauncher.ui.nomotion

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import androidx.compose.ui.semantics.Role

/** Indication that draws nothing: no ripple, highlight or press feedback on e-ink. */
object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = 0
}

/**
 * Turns off every built-in source of motion: indication, overscroll, Material ripples and cursor blink.
 * Must sit inside MaterialTheme, which provides its own ripple indication.
 */
@Composable
fun ProvideNoMotion(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIndication provides NoIndication,
        LocalOverscrollFactory provides null,
        LocalRippleConfiguration provides null,
        LocalCursorBlinkEnabled provides false,
        content = content,
    )
}

/**
 * Tap and optional long-press without indication; shared components use this for every clickable.
 * Accessibility semantics (OnClick and OnLongClick actions with their labels) come from
 * clickable / combinedClickable. No double-click is registered, so taps fire without delay.
 * Keep [onLongClick] either always null or always set for a given element: switching between the two
 * swaps the underlying node and drops a press in progress.
 */
fun Modifier.noMotionClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = if (onLongClick == null) {
    clickable(
        interactionSource = null,
        indication = null,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )
} else {
    combinedClickable(
        interactionSource = null,
        indication = null,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onLongClickLabel = onLongClickLabel,
        onLongClick = onLongClick,
        onDoubleClick = null,
        onClick = onClick,
    )
}

/**
 * Pads by the IME's final inset: the layout jumps once to where the keyboard animation ends
 * instead of following it frame by frame. Never use `imePadding()` or `WindowInsets.ime`.
 */
@Composable
fun Modifier.imeFinalInsetPadding(): Modifier = this.windowInsetsPadding(WindowInsets.imeAnimationTarget)

/**
 * Bottom and horizontal padding by the union of the IME's final inset and the navigation bars,
 * so edge-to-edge layouts clear the nav bar while the keyboard still only counts at its end state.
 */
@Composable
fun Modifier.imeFinalAndNavigationBarsPadding(): Modifier = this.windowInsetsPadding(
    WindowInsets.imeAnimationTarget
        .union(WindowInsets.navigationBars)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
)

/**
 * Pads all sides by the system bars and the bottom by the IME's final inset, whichever is larger,
 * for edge-to-edge screens; the keyboard counts only at its end state, never frame by frame.
 */
@Composable
fun Modifier.systemBarsAndImeFinalPadding(): Modifier =
    this.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.imeAnimationTarget))
