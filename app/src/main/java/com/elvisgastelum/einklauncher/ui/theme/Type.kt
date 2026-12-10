package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize

/**
 * Text roles. Font sizes and line heights are multiples of 4 sp; no role is lighter than normal weight.
 */
@Immutable
data class EInkTypography(
    val title: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    /** Very large bold clock on the home screen. */
    val clock: TextStyle,
    /** Large normal-weight app row text. */
    val appRow: TextStyle,
    /** Uppercase text actions, tracked. */
    val action: TextStyle,
) {
    /** Every role by name, for iteration in tests and previews. */
    fun styles(): Map<String, TextStyle> = mapOf(
        "title" to title,
        "body" to body,
        "label" to label,
        "clock" to clock,
        "appRow" to appRow,
        "action" to action,
    )
}

private data class Scale(
    val title: Int,
    val titleLine: Int,
    val body: Int,
    val bodyLine: Int,
    val label: Int,
    val labelLine: Int,
    val clock: Int,
    val clockLine: Int,
    val appRow: Int,
    val appRowLine: Int,
)

private fun scaleFor(size: TextSize): Scale = when (size) {
    TextSize.S -> Scale(24, 32, 16, 24, 12, 16, 48, 56, 24, 32)
    TextSize.M -> Scale(28, 36, 20, 28, 16, 24, 56, 64, 28, 36)
    TextSize.L -> Scale(32, 40, 24, 32, 20, 28, 64, 72, 32, 40)
    TextSize.XL -> Scale(40, 48, 28, 36, 24, 32, 72, 80, 40, 48)
}

/** Builds the type scale for [typeface] at [size]. */
fun einkTypography(typeface: LauncherTypeface, size: TextSize): EInkTypography {
    val s = scaleFor(size)
    val family = typeface.fontFamily
    return EInkTypography(
        title = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = s.title.sp, lineHeight = s.titleLine.sp),
        body = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = s.body.sp, lineHeight = s.bodyLine.sp),
        label = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = s.label.sp, lineHeight = s.labelLine.sp),
        clock = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = s.clock.sp, lineHeight = s.clockLine.sp),
        appRow = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = s.appRow.sp, lineHeight = s.appRowLine.sp),
        action = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = s.label.sp,
            lineHeight = s.labelLine.sp,
            letterSpacing = 2.sp,
        ),
    )
}
