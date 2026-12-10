package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class DesignTokensTest {

    /** Reads every Dp token declared on a token object; Dp compiles to a float field. */
    private fun dpTokens(owner: Any): Map<String, Float> =
        owner.javaClass.declaredFields
            .filter { it.type == Float::class.javaPrimitiveType && Modifier.isStatic(it.modifiers) }
            .associate { field ->
                field.isAccessible = true
                "${owner.javaClass.simpleName}.${field.name}" to field.getFloat(null)
            }

    private fun assertOnGrid(name: String, value: Float) {
        assertTrue("$name = $value is not a multiple of 4", value % 4f == 0f)
    }

    @Test
    fun everySpacingSizeAndRadiusTokenIsOnTheFourPxGrid() {
        val tokens = dpTokens(EInkSpacing) + dpTokens(EInkSizes) + dpTokens(EInkRadii)
        assertEquals(EXPECTED_TOKENS, tokens.keys)
        tokens.filterKeys { it != "EInkSizes.Hairline" }.forEach { (name, value) -> assertOnGrid(name, value) }
    }

    @Test
    fun hairlineIsTheOnlyTwoPxException() {
        assertEquals(2.dp, EInkSizes.Hairline)
        assertTrue(dpTokens(EInkSizes).containsKey("EInkSizes.Hairline"))
    }

    @Test
    fun minTouchTargetIs48dp() {
        assertEquals(48.dp, EInkSizes.MinTouchTarget)
    }

    @Test
    fun everyTypeTokenIsOnTheFourPxGridForEveryTextSize() {
        TextSize.entries.forEach { size ->
            einkTypography(LauncherTypeface.INTER, size).styles().forEach { (role, style) ->
                assertTrue("$size.$role fontSize must be sp", style.fontSize.isSp)
                assertTrue("$size.$role lineHeight must be sp", style.lineHeight.isSp)
                assertOnGrid("$size.$role.fontSize", style.fontSize.value)
                assertOnGrid("$size.$role.lineHeight", style.lineHeight.value)
                assertTrue("$size.$role lineHeight >= fontSize", style.lineHeight.value >= style.fontSize.value)
            }
        }
    }

    @Test
    fun textSizesGrowFromSToXl() {
        val bodies = TextSize.entries.map { einkTypography(LauncherTypeface.INTER, it).body.fontSize.value }
        assertEquals(listOf(TextSize.S, TextSize.M, TextSize.L, TextSize.XL), TextSize.entries)
        assertEquals(bodies.sorted().distinct(), bodies)
    }

    private companion object {
        /** Update when adding a token, so the grid check provably covers it. */
        val EXPECTED_TOKENS = setOf(
            "EInkSpacing.None", "EInkSpacing.XS", "EInkSpacing.S", "EInkSpacing.M",
            "EInkSpacing.L", "EInkSpacing.XL", "EInkSpacing.XXL",
            "EInkSizes.MinTouchTarget", "EInkSizes.Icon", "EInkSizes.FocusBorder", "EInkSizes.Hairline",
            "EInkRadii.None", "EInkRadii.S", "EInkRadii.M",
        )
    }
}
