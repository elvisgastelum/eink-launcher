package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import com.elvisgastelum.einklauncher.R
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.settings.about.LICENCES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TypefaceTest {

    private val bundled = LauncherTypeface.entries.filter { it != LauncherTypeface.SYSTEM }

    private fun fonts(typeface: LauncherTypeface): List<ResourceFont> =
        (typeface.fontFamily as FontListFontFamily).fonts.filterIsInstance<ResourceFont>()

    /** Weight to resource id for a bundled typeface. */
    private fun weights(typeface: LauncherTypeface): Map<FontWeight, Int> =
        fonts(typeface).associate { it.weight to it.resId }

    private fun fontId(name: String): Int = R.font::class.java.getField(name).getInt(null)

    @Test
    fun bundledTypefacesDeclareEveryWeightTheScaleUses() {
        val used = LauncherTypeface.entries.flatMap { typeface ->
            TextSize.entries.flatMap { size ->
                einkTypography(typeface, size).styles().values.map { it.fontWeight }
            }
        }.toSet()
        bundled.forEach { typeface ->
            val declared = weights(typeface).keys
            assertTrue("$typeface declares $declared but the scale uses $used", declared.containsAll(used))
        }
    }

    @Test
    fun interHasItsOwnFileForEveryWeight() {
        val expected = mapOf(
            FontWeight.Normal to "inter_regular",
            FontWeight.SemiBold to "inter_semibold",
            FontWeight.Bold to "inter_bold",
            FontWeight.ExtraBold to "inter_extrabold",
            FontWeight.Black to "inter_black",
        )
        val actual = weights(LauncherTypeface.INTER)
        expected.forEach { (weight, name) ->
            assertEquals("Inter $weight", fontId(name), actual[weight])
        }
    }

    @Test
    fun fontsWithoutAWeightFallBackToTheirBold() {
        mapOf(
            LauncherTypeface.PUBLIC_SANS to "public_sans",
            LauncherTypeface.ATKINSON_HYPERLEGIBLE to "atkinson_hyperlegible",
        ).forEach { (typeface, face) ->
            val actual = weights(typeface)
            assertEquals("$typeface Normal", fontId("${face}_regular"), actual[FontWeight.Normal])
            listOf(FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black).forEach { weight ->
                assertEquals("$typeface $weight", fontId("${face}_bold"), actual[weight])
            }
        }
    }

    @Test
    fun everyBundledFontFileHasALicence() {
        val files = LICENCES.map { it.file }
        R.font::class.java.fields.filter { !it.isSynthetic }.forEach { field ->
            val licence = field.name.replace(Regex("_(regular|semibold|bold|extrabold|black)$"), "")
                .replace('_', '-') + "-OFL.txt"
            assertTrue("${field.name} needs $licence in LICENCES $files", files.contains(licence))
        }
    }
}
