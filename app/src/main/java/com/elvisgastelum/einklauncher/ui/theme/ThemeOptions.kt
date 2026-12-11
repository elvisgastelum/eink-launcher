package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.elvisgastelum.einklauncher.R
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface

/** Inter 4.1 static faces from the official rsms/inter release, one file per weight the type scale uses. */
private val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    Font(R.font.inter_black, FontWeight.Black),
)

/**
 * A face that ships only Regular and Bold: every heavier weight the type scale uses (SemiBold,
 * ExtraBold, Black) draws with its Bold file, so no weight is synthesized or left to platform matching.
 */
private fun regularAndBoldFamily(regular: Int, bold: Int) = FontFamily(
    Font(regular, FontWeight.Normal),
    Font(bold, FontWeight.SemiBold),
    Font(bold, FontWeight.Bold),
    Font(bold, FontWeight.ExtraBold),
    Font(bold, FontWeight.Black),
)

private val PublicSansFamily = regularAndBoldFamily(R.font.public_sans_regular, R.font.public_sans_bold)

private val AtkinsonHyperlegibleFamily =
    regularAndBoldFamily(R.font.atkinson_hyperlegible_regular, R.font.atkinson_hyperlegible_bold)

/**
 * Font family for this typeface choice. Bundled faces are SIL OFL 1.1 (licences in About);
 * [LauncherTypeface.SYSTEM] uses the device font.
 */
val LauncherTypeface.fontFamily: FontFamily
    get() = when (this) {
        LauncherTypeface.INTER -> InterFamily
        LauncherTypeface.PUBLIC_SANS -> PublicSansFamily
        LauncherTypeface.ATKINSON_HYPERLEGIBLE -> AtkinsonHyperlegibleFamily
        LauncherTypeface.SYSTEM -> FontFamily.Default
    }
