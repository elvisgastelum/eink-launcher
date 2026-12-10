package com.elvisgastelum.einklauncher.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class EInkThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun defaultsAreLightInterMedium() {
        var colors: EInkColors? = null
        var typography: EInkTypography? = null
        compose.setContent {
            EInkTheme {
                colors = EInkTheme.colors
                typography = EInkTheme.typography
            }
        }
        compose.waitForIdle()
        assertEquals(einkColors(ThemeMode.Light), colors)
        assertEquals(einkTypography(AppTypeface.Inter, TextSize.M), typography)
    }

    @Test
    fun exposesRequestedTokensAndMapsMaterialToThem() {
        var colors: EInkColors? = null
        var typography: EInkTypography? = null
        var materialBackground: Color? = null
        compose.setContent {
            EInkTheme(theme = ThemeMode.Dark, typeface = AppTypeface.AtkinsonHyperlegible, textSize = TextSize.XL) {
                colors = EInkTheme.colors
                typography = EInkTheme.typography
                materialBackground = MaterialTheme.colorScheme.background
            }
        }
        compose.waitForIdle()
        assertEquals(einkColors(ThemeMode.Dark), colors)
        assertEquals(einkTypography(AppTypeface.AtkinsonHyperlegible, TextSize.XL), typography)
        assertEquals(Color.Black, materialBackground)
    }

    @Test
    fun systemTypefaceMapsToDeviceFont() {
        assertEquals(FontFamily.Default, AppTypeface.System.fontFamily)
        AppTypeface.entries.filter { it != AppTypeface.System }.forEach {
            assertNotEquals(FontFamily.Default, it.fontFamily)
        }
    }

    @Test
    fun bundledFontsAndLicencesArePackaged() {
        listOf(
            "inter_regular", "inter_bold",
            "public_sans_regular", "public_sans_bold",
            "atkinson_hyperlegible_regular", "atkinson_hyperlegible_bold",
        ).forEach { name ->
            assertNotEquals("missing res/font/$name", 0, context.resources.getIdentifier(name, "font", context.packageName))
        }
        listOf("inter-OFL.txt", "public-sans-OFL.txt", "atkinson-hyperlegible-OFL.txt").forEach { file ->
            val text = context.assets.open("licenses/$file").bufferedReader().use { it.readText() }
            assertTrue("$file is not the OFL", text.contains("SIL Open Font License, Version 1.1"))
        }
    }
}
