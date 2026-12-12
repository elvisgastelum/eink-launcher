package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.ui.nomotion.ProvideNoMotion

val LocalEInkColors = staticCompositionLocalOf { einkColors(ThemeMode.DEFAULT) }
val LocalEInkTypography = staticCompositionLocalOf { einkTypography(LauncherTypeface.DEFAULT, TextSize.DEFAULT) }
val LocalEInkSpacing = staticCompositionLocalOf { EInkSpacing.forTextSize(TextSize.DEFAULT) }
val LocalEInkSizes = staticCompositionLocalOf { EInkSizes }
val LocalEInkRadii = staticCompositionLocalOf { EInkRadii }

/**
 * Root theme: provides colours, type, spacing, sizes and radii through CompositionLocals,
 * and maps them onto a static Material scheme (no dynamic colour). Type and spacing follow [textSize].
 */
@Composable
fun EInkTheme(
    theme: ThemeMode = ThemeMode.DEFAULT,
    typeface: LauncherTypeface = LauncherTypeface.DEFAULT,
    textSize: TextSize = TextSize.DEFAULT,
    content: @Composable () -> Unit,
) {
    val colors = einkColors(theme)
    val typography = remember(typeface, textSize) { einkTypography(typeface, textSize) }
    val materialColors = remember(theme) { colors.toMaterial(theme) }
    val materialTypography = remember(typography) { typography.toMaterial() }
    CompositionLocalProvider(
        LocalEInkColors provides colors,
        LocalEInkTypography provides typography,
        LocalEInkSpacing provides EInkSpacing.forTextSize(textSize),
        LocalEInkSizes provides EInkSizes,
        LocalEInkRadii provides EInkRadii,
    ) {
        MaterialTheme(colorScheme = materialColors, typography = materialTypography) {
            CompositionLocalProvider(
                LocalContentColor provides colors.content,
                LocalTextStyle provides typography.body,
            ) {
                ProvideNoMotion { content() }
            }
        }
    }
}

/** Accessors for the current theme tokens. */
object EInkTheme {
    val colors: EInkColors
        @Composable @ReadOnlyComposable get() = LocalEInkColors.current
    val typography: EInkTypography
        @Composable @ReadOnlyComposable get() = LocalEInkTypography.current
    val spacing: EInkSpacing
        @Composable @ReadOnlyComposable get() = LocalEInkSpacing.current
    val sizes: EInkSizes
        @Composable @ReadOnlyComposable get() = LocalEInkSizes.current
    val radii: EInkRadii
        @Composable @ReadOnlyComposable get() = LocalEInkRadii.current

    /** [EInkSpacing.rowPitch] for [style] at the current density. */
    @Composable
    @ReadOnlyComposable
    fun rowPitch(style: TextStyle): Dp = spacing.rowPitch(style, LocalDensity.current)

    /** [EInkSpacing.rowPadding] for [style] at the current density. */
    @Composable
    @ReadOnlyComposable
    fun rowPadding(style: TextStyle): Dp = spacing.rowPadding(style, LocalDensity.current)
}

internal fun EInkColors.toMaterial(mode: ThemeMode): ColorScheme {
    val base = if (mode == ThemeMode.DARK) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = content, onPrimary = background,
        primaryContainer = background, onPrimaryContainer = content,
        secondary = content, onSecondary = background,
        secondaryContainer = background, onSecondaryContainer = content,
        tertiary = content, onTertiary = background,
        tertiaryContainer = background, onTertiaryContainer = content,
        background = background, onBackground = content,
        surface = background, onSurface = content,
        surfaceVariant = background, onSurfaceVariant = secondaryContent,
        surfaceTint = background, inverseSurface = content, inverseOnSurface = background,
        inversePrimary = background,
        surfaceBright = background, surfaceDim = background,
        surfaceContainer = background, surfaceContainerLow = background,
        surfaceContainerLowest = background, surfaceContainerHigh = background,
        surfaceContainerHighest = background,
        outline = divider, outlineVariant = divider,
        scrim = Color.Black,
        error = content, onError = background,
        errorContainer = background, onErrorContainer = content,
        primaryFixed = background, primaryFixedDim = background,
        onPrimaryFixed = content, onPrimaryFixedVariant = secondaryContent,
        secondaryFixed = background, secondaryFixedDim = background,
        onSecondaryFixed = content, onSecondaryFixedVariant = secondaryContent,
        tertiaryFixed = background, tertiaryFixedDim = background,
        onTertiaryFixed = content, onTertiaryFixedVariant = secondaryContent,
    )
}

private fun EInkTypography.toMaterial(): Typography = Typography(
    displayLarge = title, displayMedium = title, displaySmall = title,
    headlineLarge = title, headlineMedium = title, headlineSmall = title,
    titleLarge = title, titleMedium = title, titleSmall = body,
    bodyLarge = body, bodyMedium = body, bodySmall = label,
    labelLarge = label, labelMedium = label, labelSmall = label,
)
