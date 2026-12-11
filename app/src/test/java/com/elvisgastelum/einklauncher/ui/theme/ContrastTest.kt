package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.graphics.Color
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {

    private fun assertAtLeast(name: String, ratio: Double, minimum: Double) {
        assertTrue("$name contrast $ratio < $minimum", ratio >= minimum)
    }

    @Test
    fun contrastRatioMatchesWcagReferenceValues() {
        assertEquals(21.0, contrastRatio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, contrastRatio(Color.White, Color.White), 0.01)
        // #767676 on white is the canonical 4.54:1 WCAG AA grey.
        assertEquals(4.54, contrastRatio(Color(0xFF767676), Color.White), 0.01)
    }

    @Test
    fun lightSchemeIsBlackOnWhite() {
        val colors = einkColors(ThemeMode.LIGHT)
        assertEquals(Color.White, colors.background)
        assertEquals(Color.Black, colors.content)
    }

    @Test
    fun darkSchemeIsWhiteOnBlack() {
        val colors = einkColors(ThemeMode.DARK)
        assertEquals(Color.Black, colors.background)
        assertEquals(Color.White, colors.content)
    }

    @Test
    fun everySchemeMeetsWcag22Contrast() {
        ThemeMode.entries.forEach { mode ->
            val c = einkColors(mode)
            assertAtLeast("$mode content", contrastRatio(c.content, c.background), 4.5)
            assertAtLeast("$mode secondaryContent", contrastRatio(c.secondaryContent, c.background), 4.5)
            assertAtLeast("$mode divider", contrastRatio(c.divider, c.background), 3.0)
            assertAtLeast("$mode focus", contrastRatio(c.focus, c.background), 3.0)
        }
    }

    @Test
    fun dividerGreyIsReadableAsText() {
        // Hints and notes draw text in the divider grey, so it must meet the 4.5:1 text minimum too.
        ThemeMode.entries.forEach { mode ->
            val c = einkColors(mode)
            assertAtLeast("$mode divider as text", contrastRatio(c.divider, c.background), 4.5)
        }
    }

    @Test
    fun everyTextRoleIsSolidBlackOrWhite() {
        ThemeMode.entries.forEach { mode ->
            val c = einkColors(mode)
            assertTrue("$mode background must be Black or White", c.background == Color.Black || c.background == Color.White)
            val opposite = if (c.background == Color.White) Color.Black else Color.White
            assertEquals("$mode content", opposite, c.content)
            assertEquals("$mode secondaryContent", opposite, c.secondaryContent)
        }
    }

    @Test
    fun materialSchemeIsMonochromeWithBlackScrim() {
        ThemeMode.entries.forEach { mode ->
            val scheme = einkColors(mode).toMaterial(mode)
            val roles = scheme.javaClass.methods.filter {
                it.name.startsWith("get") && it.parameterCount == 0 && it.returnType == Long::class.javaPrimitiveType
            }
            assertTrue("expected Material colour roles", roles.size >= 30)
            roles.forEach { getter ->
                val color = Color((getter.invoke(scheme) as Long).toULong())
                assertTrue("$mode ${getter.name} = $color is not grey", color.red == color.green && color.green == color.blue)
            }
            assertEquals(Color.Black, scheme.scrim)
        }
    }
}
