package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Monochrome colour roles. Contrast against [background] meets WCAG 2.2 (see ContrastTest). */
@Immutable
data class EInkColors(
    val background: Color,
    /** Primary text and icons: at least 4.5:1. */
    val content: Color,
    /** Secondary text: same solid colour as [content]; e-ink shows no grey text. */
    val secondaryContent: Color,
    /** Dividers and other non-text separators: at least 3:1. */
    val divider: Color,
    /** Focus indicator: at least 3:1. */
    val focus: Color,
)

private val LightColors = EInkColors(
    background = Color.White,
    content = Color.Black,
    secondaryContent = Color.Black,
    divider = Color(0xFF767676),
    focus = Color.Black,
)

private val DarkColors = EInkColors(
    background = Color.Black,
    content = Color.White,
    secondaryContent = Color.White,
    divider = Color(0xFF8C8C8C),
    focus = Color.White,
)

/** Returns the colour roles for [mode]. */
fun einkColors(mode: ThemeMode): EInkColors = when (mode) {
    ThemeMode.LIGHT -> LightColors
    ThemeMode.DARK -> DarkColors
}

/** WCAG 2.2 contrast ratio between two opaque colours, from 1.0 to 21.0. */
fun contrastRatio(a: Color, b: Color): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

private fun relativeLuminance(color: Color): Double {
    fun channel(c: Float): Double =
        if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
}
