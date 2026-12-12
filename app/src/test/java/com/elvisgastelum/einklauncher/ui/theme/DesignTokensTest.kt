package com.elvisgastelum.einklauncher.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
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

    /** Reads every Dp gap of the spacing for [size]; the gaps are instance fields, one set per text size. */
    private fun gaps(size: TextSize): Map<String, Float> {
        val spacing = EInkSpacing.forTextSize(size)
        return EInkSpacing::class.java.declaredFields
            .filter { it.type == Float::class.javaPrimitiveType && !Modifier.isStatic(it.modifiers) && it.name != "factor" }
            .associate { field ->
                field.isAccessible = true
                "EInkSpacing.${field.name}" to field.getFloat(spacing)
            }
    }

    private fun assertOnGrid(name: String, value: Float) {
        assertTrue("$name = $value is not a multiple of 4", value % 4f == 0f)
    }

    @Test
    fun everySizeAndRadiusTokenAndEveryGapAtMIsOnTheFourPxGrid() {
        val tokens = gaps(TextSize.M) + dpTokens(EInkSizes) + dpTokens(EInkRadii)
        assertEquals(EXPECTED_TOKENS, tokens.keys)
        tokens.filterKeys { it != "EInkSizes.Hairline" }.forEach { (name, value) -> assertOnGrid(name, value) }
    }

    @Test
    fun gapsScaleWithTheTextSizeByTheTypeScaleFactors() {
        // 6/7 at S, 1 at M, 8/7 at L and 10/7 at XL, rounded to whole dp (docs/design/redesign/README.md).
        val expected = mapOf(
            "EInkSpacing.None" to listOf(0f, 0f, 0f, 0f),
            "EInkSpacing.XS" to listOf(3f, 4f, 5f, 6f),
            "EInkSpacing.S" to listOf(7f, 8f, 9f, 11f),
            "EInkSpacing.M" to listOf(14f, 16f, 18f, 23f),
            "EInkSpacing.L" to listOf(21f, 24f, 27f, 34f),
            "EInkSpacing.XL" to listOf(27f, 32f, 37f, 46f),
            "EInkSpacing.XXL" to listOf(41f, 48f, 55f, 69f),
            // Menu and pop-up rows never go under the 48 dp touch target.
            "EInkSpacing.MenuRow" to listOf(48f, 48f, 55f, 69f),
        )
        val actual = expected.keys.associateWith { name -> TextSize.entries.map { gaps(it).getValue(name) } }
        assertEquals(expected, actual)
    }

    @Test
    fun theMarginsStayTheSameAtEveryTextSize() {
        assertEquals(16.dp, EInkSizes.Margin)
        assertEquals(24.dp, EInkSizes.PopUpMargin)
    }

    private fun assertPitches(label: String, expected: List<Float>, actual: List<Float>) {
        assertEquals(label, expected.size, actual.size)
        expected.zip(actual).forEachIndexed { i, (e, a) -> assertEquals("$label $i", e, a, 0.01f) }
    }

    @Test
    fun oneLineRowsAre13TimesTheirTextSizeAndAtLeastTheirLineHeight() {
        val density = Density(1f)
        fun pitch(role: (EInkTypography) -> TextStyle) = TextSize.entries.map { size ->
            EInkSpacing.forTextSize(size).rowPitch(role(einkTypography(LauncherTypeface.INTER, size)), density).value
        }
        assertPitches("favorites", listOf(36.4f, 41.6f, 46.8f, 57.2f), pitch { it.favorites })
        assertPitches("app list", listOf(32f, 36.4f, 41.6f, 52f), pitch { it.appRow })
        assertPitches("settings sections", listOf(28f, 32f, 36.4f, 46.8f), pitch { it.settingName })
    }

    @Test
    fun rowPaddingIsWhatThePitchAddsToOneLine() {
        val density = Density(1f)
        TextSize.entries.forEach { size ->
            val typography = einkTypography(LauncherTypeface.INTER, size)
            val spacing = EInkSpacing.forTextSize(size)
            val roles = mapOf(
                "favorites" to typography.favorites,
                "appRow" to typography.appRow,
                "settingName" to typography.settingName,
            )
            roles.forEach { (name, role) ->
                assertEquals(
                    "$size $name",
                    spacing.rowPitch(role, density).value,
                    role.lineHeight.value + 2 * spacing.rowPadding(role, density).value,
                    0.01f,
                )
            }
        }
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

    @Test
    fun noTextRoleIsLighterThanNormalWeight() {
        LauncherTypeface.entries.forEach { typeface ->
            TextSize.entries.forEach { size ->
                einkTypography(typeface, size).styles().forEach { (role, style) ->
                    val weight = style.fontWeight?.weight
                    assertTrue("$typeface.$size.$role must declare a font weight", weight != null)
                    assertTrue("$typeface.$size.$role weight $weight is lighter than normal", weight!! >= FontWeight.Normal.weight)
                }
            }
        }
    }

    @Test
    fun clockAndAppRowRolesExistForEveryTextSize() {
        TextSize.entries.forEach { size ->
            val typography = einkTypography(LauncherTypeface.INTER, size)
            val styles = typography.styles()
            assertTrue("$size must define clock", styles.containsKey("clock"))
            assertTrue("$size must define appRow", styles.containsKey("appRow"))
            val clock = typography.clock
            val appRow = typography.appRow
            assertEquals("$size clock weight", FontWeight.Black, clock.fontWeight)
            assertTrue("$size clock must be larger than appRow", clock.fontSize.value > appRow.fontSize.value)
            assertTrue("$size appRow must be larger than body", appRow.fontSize.value > typography.body.fontSize.value)
            assertEquals("$size appRow weight", FontWeight.Bold, appRow.fontWeight)
        }
    }

    @Test
    fun actionRoleIsBoldAndUntracked() {
        TextSize.entries.forEach { size ->
            val action = einkTypography(LauncherTypeface.INTER, size).action
            assertEquals("$size action weight", FontWeight.Bold, action.fontWeight)
            assertTrue(
                "$size action must not be tracked",
                action.letterSpacing == TextUnit.Unspecified || action.letterSpacing.value == 0f,
            )
        }
    }

    private companion object {
        /** Update when adding a token, so the grid check provably covers it. */
        val EXPECTED_TOKENS = setOf(
            "EInkSpacing.None", "EInkSpacing.XS", "EInkSpacing.S", "EInkSpacing.M",
            "EInkSpacing.L", "EInkSpacing.XL", "EInkSpacing.XXL", "EInkSpacing.MenuRow",
            "EInkSizes.MinTouchTarget", "EInkSizes.Icon", "EInkSizes.FocusBorder", "EInkSizes.Margin",
            "EInkSizes.PopUpMargin", "EInkSizes.Hairline",
            "EInkRadii.None", "EInkRadii.S", "EInkRadii.M",
        )
    }
}
