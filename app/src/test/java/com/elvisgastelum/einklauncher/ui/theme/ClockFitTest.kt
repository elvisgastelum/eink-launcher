package com.elvisgastelum.einklauncher.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Home's content width on the HiBreak S: 417 dp less home's 16 dp padding on each side. */
private val ClockBudget = 385.dp

/** Every 24-hour time of day, "00:00" to "23:59". */
private val AllTimes = (0 until 24 * 60).map { "%02d:%02d".format(it / 60, it % 60) }

/**
 * The clock role alone keeps each bundled typeface's widest 24-hour time within home's content width at
 * every text size ("00:00" is not always the widest: in Public Sans, 5 is wider than 0). Fitting the
 * corner button beside it and drawing the 12-hour AM/PM marker with the clockPeriod role is the home
 * header's job, not the type scale's.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w417dp-h835dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClockFitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun widestTimeFitsOneLineAtEveryTextSize() {
        val failures = mutableListOf<String>()
        var measured = 0
        var proportionalXlWidth = 0
        var budget = 0f
        compose.setContent {
            // Start over on every composition, so a recomposition cannot double the counts.
            failures.clear()
            measured = 0
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val budgetPx = with(density) { ClockBudget.toPx() }
            budget = budgetPx
            LauncherTypeface.entries.filter { it != LauncherTypeface.SYSTEM }.forEach { typeface ->
                // The budget binds at XL, the largest clock; S, M and L are at least 7% smaller, so XL's widest time is the one to check.
                val atXl = einkTypography(typeface, TextSize.XL).styles().getValue("clock")
                val widest = AllTimes.maxBy { measurer.measure(it, atXl).size.width }
                TextSize.entries.forEach { size ->
                    val style = einkTypography(typeface, size).styles().getValue("clock")
                    val width = measurer.measure(widest, style).size.width
                    measured++
                    if (width > budgetPx) failures += "$typeface $size \"$widest\": ${width}px > ${budgetPx}px"
                }
            }
            // Control: at a plain 10/7 of M (136 sp) the Inter clock would not fit, which is why XL stops at 116 sp.
            val clockXl = einkTypography(LauncherTypeface.INTER, TextSize.XL).styles().getValue("clock")
            proportionalXlWidth = measurer.measure("00:00", clockXl.copy(fontSize = 136.sp)).size.width
        }
        compose.waitForIdle()
        assertEquals("every bundled typeface at every size is measured", 12, measured)
        assertTrue("a 136 sp clock must overflow ($proportionalXlWidth px)", proportionalXlWidth > budget)
        assertTrue("Clock overflows:\n${failures.joinToString("\n")}", failures.isEmpty())
    }
}
