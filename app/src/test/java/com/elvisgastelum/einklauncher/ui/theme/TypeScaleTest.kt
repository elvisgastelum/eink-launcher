package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TypeScaleTest {

    private data class Spec(
        val size: Float,
        val line: Float,
        val weight: FontWeight,
        val tracking: TextUnit = TextUnit.Unspecified,
    )

    private fun styles(size: TextSize): Map<String, TextStyle> =
        einkTypography(LauncherTypeface.INTER, size).styles()

    private fun TextStyle.sizeOf() = fontSize.value
    private fun TextStyle.lineOf() = lineHeight.value

    @Test
    fun stylesListEveryRole() {
        TextSize.entries.forEach { size ->
            assertEquals("$size roles", MEDIUM.keys, styles(size).keys)
        }
    }

    @Test
    fun mediumMatchesTheApprovedTypeScale() {
        val actual = styles(TextSize.M)
        MEDIUM.forEach { (role, spec) ->
            val style = actual.getValue(role)
            assertEquals("$role fontSize", spec.size.sp, style.fontSize)
            assertEquals("$role lineHeight", spec.line.sp, style.lineHeight)
            assertEquals("$role fontWeight", spec.weight, style.fontWeight)
            assertEquals("$role letterSpacing", spec.tracking, style.letterSpacing)
        }
    }

    @Test
    fun otherTextSizesScaleInProportionToMedium() {
        val medium = styles(TextSize.M)
        val factors = mapOf(
            TextSize.S to 6f / 7f,
            TextSize.L to 8f / 7f,
            TextSize.XL to 10f / 7f,
        )
        factors.forEach { (size, factor) ->
            styles(size).forEach { (role, style) ->
                val base = medium.getValue(role)
                val f = if (size == TextSize.XL && (role == "clock" || role == "clockPeriod")) 6f / 5f else factor
                assertTrue(
                    "$size.$role fontSize ${style.sizeOf()} vs ${base.sizeOf() * f}",
                    abs(style.sizeOf() - base.sizeOf() * f) <= 2f,
                )
                assertTrue(
                    "$size.$role lineHeight ${style.lineOf()} vs ${base.lineOf() * f}",
                    abs(style.lineOf() - base.lineOf() * f) <= 2f,
                )
                assertEquals("$size.$role letterSpacing", base.letterSpacing, style.letterSpacing)
                assertEquals("$size.$role fontWeight", base.fontWeight, style.fontWeight)
            }
        }
    }

    @Test
    fun clockStaysWithinTheScreenAtXl() {
        val xl = styles(TextSize.XL)
        assertEquals(116f, xl.getValue("clock").sizeOf(), 0f)
        assertEquals(120f, xl.getValue("clock").lineOf(), 0f)
        assertEquals(44f, xl.getValue("clockPeriod").sizeOf(), 0f)
        assertEquals(52f, xl.getValue("clockPeriod").lineOf(), 0f)
        val clocks = listOf(TextSize.S, TextSize.M, TextSize.L, TextSize.XL).map { styles(it).getValue("clock").sizeOf() }
        clocks.zipWithNext().forEach { (a, b) -> assertTrue("clock sizes must strictly grow: $clocks", a < b) }
    }

    @Test
    fun textSizesKeepTodaysBodyAppRowAndLabelSizes() {
        val expected = mapOf(
            "body" to listOf(16f, 24f, 28f),
            "appRow" to listOf(24f, 32f, 40f),
            "label" to listOf(12f, 20f, 24f),
        )
        val sizes = listOf(TextSize.S, TextSize.L, TextSize.XL)
        expected.forEach { (role, values) ->
            assertEquals("$role sizes at S, L, XL", values, sizes.map { styles(it).getValue(role).sizeOf() })
        }
    }

    @Test
    fun rolesKeepTheirOrderAtEveryTextSize() {
        TextSize.entries.forEach { size ->
            val s = styles(size).mapValues { it.value.sizeOf() }
            fun v(role: String) = s.getValue(role)
            assertTrue("$size clock > title", v("clock") > v("title"))
            assertEquals("$size title == favorites", v("title"), v("favorites"), 0f)
            assertTrue("$size favorites > appRow", v("favorites") > v("appRow"))
            assertTrue("$size appRow > settingName", v("appRow") > v("settingName"))
            assertTrue("$size settingName > body", v("settingName") > v("body"))
            assertEquals("$size field == settingName", v("settingName"), v("field"), 0f)
            assertEquals("$size body == value", v("body"), v("value"), 0f)
            assertEquals("$size body == action", v("body"), v("action"), 0f)
            assertTrue("$size action > label", v("action") > v("label"))
            assertEquals("$size label == sectionHeader", v("label"), v("sectionHeader"), 0f)
        }
    }

    private companion object {
        /** The approved scale at text size M. */
        val MEDIUM = mapOf(
            "clock" to Spec(96f, 100f, FontWeight.Black, (-0.03).em),
            "clockPeriod" to Spec(36f, 44f, FontWeight.Black),
            "title" to Spec(32f, 40f, FontWeight.ExtraBold),
            "favorites" to Spec(32f, 40f, FontWeight.Bold),
            "appRow" to Spec(28f, 36f, FontWeight.Bold),
            "settingName" to Spec(24f, 32f, FontWeight.Bold),
            // screens.html `.field`: typed text and placeholder, 17 px bold, the setting-name size.
            "field" to Spec(24f, 32f, FontWeight.Bold),
            "value" to Spec(20f, 24f, FontWeight.SemiBold),
            "body" to Spec(20f, 28f, FontWeight.SemiBold),
            "action" to Spec(20f, 24f, FontWeight.Bold),
            "label" to Spec(16f, 24f, FontWeight.Bold),
            "sectionHeader" to Spec(16f, 20f, FontWeight.Bold, 0.16.em),
        )
    }
}
