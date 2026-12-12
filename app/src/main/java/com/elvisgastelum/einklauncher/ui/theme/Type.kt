package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import kotlin.math.roundToInt

/**
 * Text roles from the approved type scale (docs/design/redesign/README.md, "Type scale"). Font sizes
 * and line heights are multiples of 4 sp; no role is lighter than normal weight. Styles cannot change
 * case: the roles the design draws in uppercase ([label], [sectionHeader]) are uppercased by the caller.
 */
@Immutable
data class EInkTypography(
    /** Screen titles: 32 ExtraBold at M. */
    val title: TextStyle,
    /** Body text and the home status line: 20 SemiBold at M. */
    val body: TextStyle,
    /** A–Z letters and small labels, drawn uppercase: 16 Bold at M. */
    val label: TextStyle,
    /** The home clock: 96 Black at M, tightly tracked. */
    val clock: TextStyle,
    /** App list rows, choices and menu items: 28 Bold at M. */
    val appRow: TextStyle,
    /** Button text, in sentence case and untracked: 20 Bold at M. */
    val action: TextStyle,
    /** Favorites on home: 32 Bold at M. */
    val favorites: TextStyle,
    /** A setting's name: 24 Bold at M. */
    val settingName: TextStyle,
    /** A setting's value, shown below its name: 20 SemiBold at M. */
    val value: TextStyle,
    /** Section headers, drawn uppercase and tracked: 16 Bold at M. */
    val sectionHeader: TextStyle,
    /** The AM/PM marker beside a 12-hour clock: 36 Black at M, scaled with the clock. */
    val clockPeriod: TextStyle,
    /** Typed text and placeholders in text fields: 24 Bold at M, the setting-name size (screens.html `.field`). */
    val field: TextStyle,
) {
    /** Every role by name, for iteration in tests and previews. */
    fun styles(): Map<String, TextStyle> = mapOf(
        "title" to title,
        "body" to body,
        "label" to label,
        "clock" to clock,
        "appRow" to appRow,
        "action" to action,
        "favorites" to favorites,
        "settingName" to settingName,
        "value" to value,
        "sectionHeader" to sectionHeader,
        "clockPeriod" to clockPeriod,
        "field" to field,
    )
}

/** One role at text size M: font size and line height in sp, weight and tracking. */
private data class Role(
    val size: Int,
    val line: Int,
    val weight: FontWeight,
    val letterSpacing: TextUnit = TextUnit.Unspecified,
)

// Text size M, from the approved type scale. Line heights follow the design's screens.html.
private val Title = Role(32, 40, FontWeight.ExtraBold)
private val Body = Role(20, 28, FontWeight.SemiBold)
private val Label = Role(16, 24, FontWeight.Bold)
private val Clock = Role(96, 100, FontWeight.Black, letterSpacing = (-0.03).em)
private val AppRow = Role(28, 36, FontWeight.Bold)
private val Action = Role(20, 24, FontWeight.Bold)
private val Favorites = Role(32, 40, FontWeight.Bold)
private val SettingName = Role(24, 32, FontWeight.Bold)
private val Value = Role(20, 24, FontWeight.SemiBold)
private val SectionHeader = Role(16, 20, FontWeight.Bold, letterSpacing = 0.16.em)
private val ClockPeriod = Role(36, 44, FontWeight.Black)
private val Field = Role(24, 32, FontWeight.Bold)

/**
 * How [size] scales the M sizes: S, L and XL are 6/7, 8/7 and 10/7 of M, the steps the launcher already
 * used (24, 28, 32 and 40 sp for a 28 sp row). The gaps in [EInkSpacing] scale by the same factors.
 */
internal fun textSizeFactor(size: TextSize): Float = when (size) {
    TextSize.S -> 6f / 7f
    TextSize.M -> 1f
    TextSize.L -> 8f / 7f
    TextSize.XL -> 10f / 7f
}

/**
 * The clock's scale. At XL it grows by 6/5 (116 sp) instead of 10/7 (136 sp): at 136 sp the widest Inter
 * time, "00:00", would be as wide as the whole 417 dp HiBreak screen, while 116 sp fits home's 385 dp content
 * width. The home header still has to make room for anything it places beside the clock.
 */
private fun clockFactor(size: TextSize): Float = if (size == TextSize.XL) 6f / 5f else textSizeFactor(size)

/** [sp] times [factor], rounded to the nearest multiple of 4 sp. */
private fun scaled(sp: Int, factor: Float): Int = (sp * factor / 4f).roundToInt() * 4

private fun Role.style(family: FontFamily, factor: Float) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = scaled(size, factor).sp,
    lineHeight = scaled(line, factor).sp,
    letterSpacing = letterSpacing,
)

/** Builds the type scale for [typeface] at [size]. */
fun einkTypography(typeface: LauncherTypeface, size: TextSize): EInkTypography {
    val family = typeface.fontFamily
    val text = textSizeFactor(size)
    val clock = clockFactor(size)
    return EInkTypography(
        title = Title.style(family, text),
        body = Body.style(family, text),
        label = Label.style(family, text),
        clock = Clock.style(family, clock),
        appRow = AppRow.style(family, text),
        action = Action.style(family, text),
        favorites = Favorites.style(family, text),
        settingName = SettingName.style(family, text),
        value = Value.style(family, text),
        sectionHeader = SectionHeader.style(family, text),
        clockPeriod = ClockPeriod.style(family, clock),
        field = Field.style(family, text),
    )
}
