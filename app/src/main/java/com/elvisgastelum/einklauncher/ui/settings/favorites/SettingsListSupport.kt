package com.elvisgastelum.einklauncher.ui.settings.favorites

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.isSpecified
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlin.math.ceil

/** Pixel height of one single-line settings row: one title line plus S padding above and below, at least the touch target. */
@Composable
internal fun settingsRowHeightPx(): Int {
    val titleStyle = EInkTheme.typography.title
    val density = LocalDensity.current
    val lineHeightPx = with(density) {
        if (titleStyle.lineHeight.isSpecified) titleStyle.lineHeight.toPx() else titleStyle.fontSize.toPx() * 1.25f
    }
    return with(density) {
        maxOf(
            EInkTheme.sizes.MinTouchTarget.roundToPx(),
            ceil(lineHeightPx).toInt() + 2 * EInkTheme.spacing.S.roundToPx(),
        )
    }
}

/** The label of [key] in [apps], or "<package> (not installed)" when the app is gone, so the entry can still be removed. */
internal fun settingsEntryLabel(key: AppKey, apps: List<AppEntry>): String {
    apps.firstOrNull { it.key == key }?.let { return it.label }
    val name = key.componentName()?.packageName ?: key.flattenedComponent
    return "$name (not installed)"
}
