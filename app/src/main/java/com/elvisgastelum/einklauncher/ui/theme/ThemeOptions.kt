package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.elvisgastelum.einklauncher.R

/** Colour scheme choice. [Light] (black on white) is the default. */
enum class ThemeMode { Light, Dark }

/** Typeface choice. Bundled faces are SIL OFL 1.1; [System] uses the device font. */
enum class AppTypeface(val fontFamily: FontFamily) {
    Inter(
        FontFamily(
            Font(R.font.inter_regular, FontWeight.Normal),
            Font(R.font.inter_bold, FontWeight.Bold),
        ),
    ),
    PublicSans(
        FontFamily(
            Font(R.font.public_sans_regular, FontWeight.Normal),
            Font(R.font.public_sans_bold, FontWeight.Bold),
        ),
    ),
    AtkinsonHyperlegible(
        FontFamily(
            Font(R.font.atkinson_hyperlegible_regular, FontWeight.Normal),
            Font(R.font.atkinson_hyperlegible_bold, FontWeight.Bold),
        ),
    ),
    System(FontFamily.Default),
}

/** Text size choice on the 4 px type scale, from small to extra large. */
enum class TextSize { S, M, L, XL }
