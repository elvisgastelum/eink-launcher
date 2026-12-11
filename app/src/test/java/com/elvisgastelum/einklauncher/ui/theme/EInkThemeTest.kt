package com.elvisgastelum.einklauncher.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontFamily
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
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
        assertEquals(einkColors(ThemeMode.LIGHT), colors)
        assertEquals(einkTypography(LauncherTypeface.INTER, TextSize.M), typography)
    }

    @Test
    fun exposesRequestedTokensAndMapsMaterialToThem() {
        var colors: EInkColors? = null
        var typography: EInkTypography? = null
        var materialBackground: Color? = null
        compose.setContent {
            EInkTheme(theme = ThemeMode.DARK, typeface = LauncherTypeface.ATKINSON_HYPERLEGIBLE, textSize = TextSize.XL) {
                colors = EInkTheme.colors
                typography = EInkTheme.typography
                materialBackground = MaterialTheme.colorScheme.background
            }
        }
        compose.waitForIdle()
        assertEquals(einkColors(ThemeMode.DARK), colors)
        assertEquals(einkTypography(LauncherTypeface.ATKINSON_HYPERLEGIBLE, TextSize.XL), typography)
        assertEquals(Color.Black, materialBackground)
    }

    @Test
    fun everyTypefaceMapsToItsFontFamily() {
        assertEquals(FontFamily.Default, LauncherTypeface.SYSTEM.fontFamily)
        val bundled = LauncherTypeface.entries.filter { it != LauncherTypeface.SYSTEM }
        bundled.forEach {
            assertNotEquals(FontFamily.Default, it.fontFamily)
        }
        assertEquals(bundled.size, bundled.map { it.fontFamily }.toSet().size)
    }

    @Test
    fun bundledFontsAndLicencesArePackaged() {
        listOf(
            "inter_regular", "inter_semibold", "inter_bold", "inter_extrabold", "inter_black",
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
