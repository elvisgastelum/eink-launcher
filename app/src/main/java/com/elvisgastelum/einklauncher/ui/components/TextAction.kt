package com.elvisgastelum.einklauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkColors
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** How a [TextAction] is drawn: [Main] for the one main action of a screen, [Plain] for every other action. */
enum class TextActionStyle {
    /** Bold text in the background colour on a solid box in the content colour. */
    Main,

    /** Bold text in the content colour with no box. */
    Plain,
}

/**
 * Shared text action: the label as given (sentence case) in the action role, drawn in [style], with no
 * outline, ripple or animation. It is as wide as its label plus padding, never full width, and at least
 * [EInkSizes.MinTouchTarget] in both directions even when the caller's [modifier] asks for less. A label
 * wider than the space wraps onto more lines instead of being cut off. When [enabled] is false it ignores
 * taps and turns grey: a [TextActionStyle.Main] box turns light grey, a [TextActionStyle.Plain] label grey.
 */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextActionStyle = TextActionStyle.Plain,
    enabled: Boolean = true,
) {
    val colors = EInkTheme.colors
    val minTarget = EInkTheme.sizes.MinTouchTarget
    val box: Color? = when {
        style == TextActionStyle.Plain -> null
        enabled -> colors.content
        else -> disabledBox(colors)
    }
    val label = when {
        style == TextActionStyle.Main -> colors.background
        enabled -> colors.content
        else -> disabledLabel(colors)
    }
    Box(
        Modifier
            .sizeIn(minWidth = minTarget, minHeight = minTarget)
            .then(modifier)
            .sizeIn(minWidth = minTarget, minHeight = minTarget)
            .noMotionClickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { textActionStyle = style }
            .then(if (box != null) Modifier.background(box) else Modifier)
            .padding(horizontal = textActionPadding(style)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = EInkTheme.typography.action,
            color = label,
        )
    }
}

/** The [TextActionStyle] a [TextAction] is drawn in, so tests can tell a main action from a plain one. */
internal val TextActionStyleKey = SemanticsPropertyKey<TextActionStyle>("TextActionStyle")

internal var SemanticsPropertyReceiver.textActionStyle by TextActionStyleKey

/**
 * Pixel size [TextAction] lays out for [text] in [style] when its label fits one line: the label in the
 * action role plus the style's side padding, at least the touch target. Layouts that page rows measure with it.
 */
@Composable
internal fun textActionSizePx(
    measurer: TextMeasurer,
    text: String,
    style: TextActionStyle = TextActionStyle.Plain,
): IntSize {
    val density = LocalDensity.current
    val textSize = measurer.measure(
        text = text,
        style = EInkTheme.typography.action,
        maxLines = 1,
        softWrap = false,
        density = density,
    ).size
    return with(density) {
        val min = EInkTheme.sizes.MinTouchTarget.roundToPx()
        IntSize(maxOf(min, textSize.width + 2 * textActionPadding(style).roundToPx()), maxOf(min, textSize.height))
    }
}

/**
 * Padding on each side of the label: a main box clears its label by a wider margin than a plain label's tap
 * margin. There is no vertical padding; the height is the touch target, or the label when that is taller.
 */
@Composable
private fun textActionPadding(style: TextActionStyle): Dp = when (style) {
    TextActionStyle.Main -> EInkTheme.spacing.M
    TextActionStyle.Plain -> EInkTheme.spacing.S
}

/** Grey label of a disabled plain action: the theme's divider grey, readable but clearly not black. */
private fun disabledLabel(colors: EInkColors): Color = colors.divider

/**
 * Light grey box of a disabled main action in either theme: the divider grey halfway to the lighter of the
 * background and content colours, so the background-coloured label stays visible on it.
 */
private fun disabledBox(colors: EInkColors): Color {
    val lighter = if (colors.background.luminance() >= colors.content.luminance()) colors.background else colors.content
    return lerp(colors.divider, lighter, 0.5f)
}
