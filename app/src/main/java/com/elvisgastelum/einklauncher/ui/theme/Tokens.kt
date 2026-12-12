package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.elvisgastelum.einklauncher.data.settings.TextSize
import kotlin.math.roundToInt

/**
 * Gaps between and inside items: rows, sections, buttons, menus, pop-ups and lists. They scale with the chosen text
 * size by the type scale's factors, 6/7 at S, 1 at M, 8/7 at L and 10/7 at XL, rounded to whole dp, so small text gets
 * small gaps (docs/design/redesign/README.md, "Spacing between items"). At M every gap is a multiple of 4 dp.
 *
 * Distances from the screen's edges are not gaps: they stay [EInkSizes.Margin] at every text size.
 */
@Immutable
class EInkSpacing private constructor(val textSize: TextSize) {
    private val factor = textSizeFactor(textSize)

    val None: Dp = 0.dp
    val XS: Dp = gap(4)
    val S: Dp = gap(8)
    val M: Dp = gap(16)
    val L: Dp = gap(24)
    val XL: Dp = gap(32)
    val XXL: Dp = gap(48)

    /**
     * The height of one menu or pop-up row (the app menu, the task menu, a choice pop-up): the touch target at M, scaled
     * like every gap, and never under [EInkSizes.MinTouchTarget]. What the label leaves of it is the gap between rows.
     */
    val MenuRow: Dp = maxOf(EInkSizes.MinTouchTarget, gap(48))

    /**
     * How tall a one-line row of [style] text is, baseline to baseline: [ROW_PITCH] × its font size, and never shorter
     * than the text's own line height. There is no touch-target floor: the owner chose rows this tight on 2026-12-12
     * (docs/design/redesign/README.md, "Spacing between items").
     */
    fun rowPitch(style: TextStyle, density: Density): Dp = with(density) {
        maxOf(lineHeightDp(style), (style.fontSize * ROW_PITCH).toDp())
    }

    /**
     * The padding above and below a row of [style] text that can wrap: what [rowPitch] adds to one line of it, so a row
     * that wraps sits as far from its neighbours as one-line rows do; it is 0 where the line height sets the pitch.
     * A one-line row is [rowPitch] tall with or without it.
     */
    fun rowPadding(style: TextStyle, density: Density): Dp = with(density) {
        (rowPitch(style, density) - lineHeightDp(style)) / 2
    }

    /** One line of [style] text: its line height, or its font size when it sets none. */
    private fun Density.lineHeightDp(style: TextStyle): Dp =
        if (style.lineHeight.isSpecified) style.lineHeight.toDp() else style.fontSize.toDp()

    private fun gap(atM: Int): Dp = (atM * factor).roundToInt().dp

    override fun toString(): String = "EInkSpacing($textSize)"

    companion object {
        /**
         * A one-line row is this many times its font size tall, baseline to baseline: the owner's choice on 2026-12-12
         * (MVP-142). MVP-105 used 1.75, after the 1.78 measured on inkOS.
         */
        const val ROW_PITCH = 1.3f

        private val bySize = TextSize.entries.associateWith { EInkSpacing(it) }

        /** The gaps for text size [size]. */
        fun forTextSize(size: TextSize): EInkSpacing = bySize.getValue(size)
    }
}

/** Component sizes, the same at every text size. Multiples of 4 dp, except the 2 dp [Hairline] divider. */
object EInkSizes {
    /** Minimum touch target for every interactive element. */
    val MinTouchTarget = 48.dp
    val Icon = 24.dp
    val FocusBorder = 4.dp

    /**
     * The margin between content and the screen's edges. It does not scale with the text size, so the page dots and the
     * A–Z index, which sit inside it, keep their place.
     */
    val Margin = 16.dp

    /** How far a pop-up's box stays in from the screen's left and right edges (screen 8). */
    val PopUpMargin = 24.dp

    /** Divider thickness; the only token off the 4 dp grid. */
    val Hairline = 2.dp
}

/** Corner radii. Kept small for a calm, flat, monochrome look. */
object EInkRadii {
    val None = 0.dp
    val S = 4.dp
    val M = 8.dp
}
