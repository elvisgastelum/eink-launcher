package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.elvisgastelum.einklauncher.R
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface

private val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private val PublicSansFamily = FontFamily(
    Font(R.font.public_sans_regular, FontWeight.Normal),
    Font(R.font.public_sans_bold, FontWeight.Bold),
)

private val AtkinsonHyperlegibleFamily = FontFamily(
    Font(R.font.atkinson_hyperlegible_regular, FontWeight.Normal),
    Font(R.font.atkinson_hyperlegible_bold, FontWeight.Bold),
)

/**
 * Font family for this typeface choice. Bundled faces are SIL OFL 1.1; [LauncherTypeface.SYSTEM]
 * uses the device font.
 */
val LauncherTypeface.fontFamily: FontFamily
    get() = when (this) {
        LauncherTypeface.INTER -> InterFamily
        LauncherTypeface.PUBLIC_SANS -> PublicSansFamily
        LauncherTypeface.ATKINSON_HYPERLEGIBLE -> AtkinsonHyperlegibleFamily
        LauncherTypeface.SYSTEM -> FontFamily.Default
    }
