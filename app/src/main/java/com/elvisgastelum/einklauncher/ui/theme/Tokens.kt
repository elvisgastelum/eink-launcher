package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.unit.dp

/** Spacing scale. Every value is a multiple of 4 dp. */
object EInkSpacing {
    val None = 0.dp
    val XS = 4.dp
    val S = 8.dp
    val M = 16.dp
    val L = 24.dp
    val XL = 32.dp
    val XXL = 48.dp
}

/** Component sizes. Multiples of 4 dp, except the 2 dp [Hairline] divider. */
object EInkSizes {
    /** Minimum touch target for every interactive element. */
    val MinTouchTarget = 48.dp
    val Icon = 24.dp
    val FocusBorder = 4.dp

    /** Divider thickness; the only token off the 4 dp grid. */
    val Hairline = 2.dp
}

/** Corner radii. Kept small for a calm, flat, monochrome look. */
object EInkRadii {
    val None = 0.dp
    val S = 4.dp
    val M = 8.dp
}
