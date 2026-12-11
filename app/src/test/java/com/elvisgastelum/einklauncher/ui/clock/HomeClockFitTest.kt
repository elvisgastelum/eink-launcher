package com.elvisgastelum.einklauncher.ui.clock

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import com.elvisgastelum.einklauncher.ui.theme.EInkTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * Home's clock row on the 417 dp wide HiBreak: 385 dp of content (16 dp margins) less the 48 dp top-right icon and
 * its 8 dp gap leaves 329 dp for the clock.
 */
private const val CLOCK_WIDTH_DP = 329f

/** The clock fits its row at every text size in 12- and 24-hour time, and draws AM/PM in the clockPeriod role. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS-w417dp-h835dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeClockFitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val utc = ZoneId.of("UTC")
    private var size by mutableStateOf(TextSize.M)
    private var format by mutableStateOf(ClockFormat.H24)
    private var time by mutableStateOf(at(13, 5))
    private var typography: EInkTypography? = null
    private var scaling: Density? = null

    private fun at(hour: Int, minute: Int) = ZonedDateTime.of(2026, 12, 10, hour, minute, 0, 0, utc)

    private fun show() {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = size) {
                typography = EInkTheme.typography
                scaling = LocalDensity.current
                Box(Modifier.width(CLOCK_WIDTH_DP.dp)) {
                    HomeClock(format, onMinuteChange = {}, now = { time })
                }
            }
        }
        compose.waitForIdle()
    }

    private fun layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(HOME_CLOCK_TIME_TAG).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }

    private fun dp(px: Float) = px / compose.density.density

    /** The clock reads [time] only on a clock broadcast, as it does on the phone each minute. */
    private fun tick(to: ZonedDateTime) {
        time = to
        ApplicationProvider.getApplicationContext<Context>().sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    @Test
    fun amPmIsDrawnInTheClockPeriodRoleBesideTheTime() {
        format = ClockFormat.H12
        time = at(19, 7)
        show()
        val result = layout()
        val text = result.layoutInput.text
        assertEquals("7:07 PM", text.text.replace(' ', ' '))
        val span = text.spanStyles.single()
        assertEquals("PM", text.text.substring(span.start, span.end).trim { it.isWhitespace() || Character.isSpaceChar(it) })
        assertEquals("7:07", text.text.substring(0, span.start))
        val roles = typography!!
        assertEquals(roles.clockPeriod.fontWeight, span.item.fontWeight)
        assertEquals(FontWeight.Black, span.item.fontWeight)
        // The marker keeps the roles' proportion even if the row is too narrow for the role sizes.
        val scale = result.layoutInput.style.fontSize.value / roles.clock.fontSize.value
        assertEquals(roles.clockPeriod.fontSize.value * scale, span.item.fontSize.value, 0.01f)
    }

    @Test
    fun aTwentyFourHourClockHasNoMarker() {
        show()
        assertTrue(layout().layoutInput.text.spanStyles.isEmpty())
    }

    @Test
    fun theMarkerIsFoundWhereverTheLocalePutsIt() {
        val korean = clockTime(at(19, 7), use24Hour = false, Locale.KOREA)
        val period = korean.period
        assertNotNull(period)
        assertEquals(0, period!!.start)
        assertTrue(korean.text, korean.text.substring(period.end).startsWith("7:07"))

        val english = clockTime(at(7, 7), use24Hour = false, Locale.US)
        val am = english.period!!
        assertEquals("AM", english.text.substring(am.start, am.end).trim { Character.isSpaceChar(it) })
        assertEquals("7:07", english.text.substring(0, am.start))

        // Traditional Chinese names the part of the day before the time.
        val chinese = clockTime(at(19, 7), use24Hour = false, Locale.TRADITIONAL_CHINESE)
        val dayPeriod = chinese.period
        assertNotNull(chinese.text, dayPeriod)
        assertEquals(chinese.text, 0, dayPeriod!!.start)
        assertTrue(chinese.text, chinese.text.substring(dayPeriod.end).startsWith("7:07"))

        assertNull(clockTime(at(19, 7), use24Hour = true, Locale.US).period)
        assertEquals("19:07", clockTime(at(19, 7), use24Hour = true, Locale.US).text)
    }

    @Test
    fun theClockNeverWrapsAndShrinksOnlyAsMuchAsItMust() {
        val hours = (0..23).flatMap { listOf(at(it, 0), at(it, 58)) }
        val minutes = listOf(0, 10, 12, 20).flatMap { h -> (0..59).map { at(h, it) } }
        checkFit(hours + minutes, minShown = 200)
    }

    /** Android 14 enlarges small sp sizes more than large ones, so a shrunken clock is not simply proportional. */
    @Test
    @Config(fontScale = 2f)
    fun theClockFitsAtTheLargestSystemFontScale() {
        val times = (0..23).flatMap { listOf(at(it, 0), at(it, 8), at(it, 58)) }
        checkFit(times, minShown = 60)
        // The premise: at this scale small sizes grow more than large ones.
        val density = scaling!!
        assertEquals(2f, density.fontScale)
        with(density) { assertTrue(36.sp.toPx() / 96.sp.toPx() > 36f / 96f * 1.1f) }
    }

    private fun checkFit(times: List<ZonedDateTime>, minShown: Int) {
        show()
        val failures = mutableListOf<String>()
        for (textSize in TextSize.entries) for (clockFormat in listOf(ClockFormat.H24, ClockFormat.H12)) {
            size = textSize
            format = clockFormat
            var widest = 0f
            var fontSize: TextUnit = TextUnit.Unspecified
            val shown = mutableSetOf<String>()
            for (t in times) {
                tick(t)
                val result = layout()
                shown += result.layoutInput.text.text
                val line = dp(result.getLineRight(0))
                widest = maxOf(widest, line)
                fontSize = result.layoutInput.style.fontSize
                if (result.lineCount != 1 || result.didOverflowWidth || line > CLOCK_WIDTH_DP + 0.5f) {
                    failures += "$textSize/$clockFormat ${result.layoutInput.text.text}: lines=${result.lineCount} " +
                        "overflow=${result.didOverflowWidth} width=${line}dp"
                }
            }
            assertTrue("$textSize/$clockFormat showed only $shown", shown.size >= minShown)
            val role = typography!!.clock.fontSize
            if (fontSize.value < role.value - 0.01f && widest < CLOCK_WIDTH_DP * 0.95f) {
                failures += "$textSize/$clockFormat shrank to $fontSize from $role but its widest time is only ${widest}dp"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun aClockThatFitsKeepsItsRoleSize() {
        show()
        assertEquals(typography!!.clock.fontSize, layout().layoutInput.style.fontSize)
        assertEquals(typography!!.clock.lineHeight, layout().layoutInput.style.lineHeight)
    }
}
