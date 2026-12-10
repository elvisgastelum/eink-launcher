package com.elvisgastelum.einklauncher.ui.clock

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS")
class ClockTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val utc = ZoneId.of("UTC")
    private var current: ZonedDateTime = ZonedDateTime.of(2026, 12, 10, 13, 5, 0, 0, utc)
    private var minutes = 0

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        setSystem24(true)
    }

    private fun setSystem24(on: Boolean) {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, if (on) "24" else "12")
    }

    private fun show(
        format: ClockFormat = ClockFormat.AUTOMATIC,
        showDate: Boolean = false,
    ) {
        compose.setContent {
            EInkTheme {
                HomeClock(format, showDate, onMinuteChange = { minutes++ }, now = { current })
            }
        }
        compose.waitForIdle()
    }

    private fun broadcast(action: String) {
        context.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun tickReceivers() = shadowOf(RuntimeEnvironment.getApplication()).registeredReceivers
        .count { it.intentFilter.hasAction(Intent.ACTION_TIME_TICK) }

    private fun timeText() = compose.onNodeWithTag(HOME_CLOCK_TIME_TAG)

    private fun move(state: Lifecycle.State) {
        compose.activityRule.scenario.moveToState(state)
        compose.waitForIdle()
    }

    @Test
    fun use24HourResolvesEveryFormat() {
        assertTrue(use24Hour(ClockFormat.AUTOMATIC, true))
        assertFalse(use24Hour(ClockFormat.AUTOMATIC, false))
        assertFalse(use24Hour(ClockFormat.H12, true))
        assertFalse(use24Hour(ClockFormat.H12, false))
        assertTrue(use24Hour(ClockFormat.H24, true))
        assertTrue(use24Hour(ClockFormat.H24, false))
    }

    @Test
    fun automaticFollowsSystem24Hour() {
        show()
        timeText().assertTextEquals("13:05")
    }

    @Test
    fun automaticFollowsSystem12Hour() {
        setSystem24(false)
        show()
        val text = timeText().fetchSemanticsNode().config[SemanticsProperties.Text]
            .joinToString("")
        assertTrue(text, text.contains("1:05"))
        assertTrue(text, text.contains("PM"))
    }

    @Test
    fun explicitFormatOverridesSystem() {
        setSystem24(false)
        show(ClockFormat.H24)
        timeText().assertTextEquals("13:05")
    }

    @Test
    fun explicitH12OverridesSystem24() {
        show(ClockFormat.H12)
        val text = timeText().fetchSemanticsNode().config[SemanticsProperties.Text]
            .joinToString("")
        assertTrue(text, text.contains("1:05"))
    }

    @Test
    fun showsDateOnlyWhenAsked() {
        show(showDate = true)
        val text = compose.onNodeWithTag(HOME_CLOCK_DATE_TAG).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString("")
        assertTrue(text, text.contains("December 10"))
    }

    @Test
    fun hidesDateWhenNotAsked() {
        show(showDate = false)
        compose.onNodeWithTag(HOME_CLOCK_DATE_TAG).assertDoesNotExist()
    }

    @Test
    fun receiverIsRegisteredOnlyWhileStarted() {
        show()
        assertEquals(1, tickReceivers())
        move(Lifecycle.State.CREATED)
        assertEquals(0, tickReceivers())
        move(Lifecycle.State.RESUMED)
        assertEquals(1, tickReceivers())
    }

    @Test
    fun returningToStartedRefreshesImmediately() {
        show()
        move(Lifecycle.State.CREATED)
        current = current.withMinute(42)
        move(Lifecycle.State.RESUMED)
        timeText().assertTextEquals("13:42")
        assertEquals(1, minutes)
    }

    @Test
    fun returningToStartedSameMinuteDoesNotReport() {
        show()
        move(Lifecycle.State.CREATED)
        move(Lifecycle.State.RESUMED)
        timeText().assertTextEquals("13:05")
        assertEquals(0, minutes)
    }

    @Test
    fun manualTimeChangeUpdatesAndReports() {
        show()
        current = current.withMinute(42)
        broadcast(Intent.ACTION_TIME_CHANGED)
        timeText().assertTextEquals("13:42")
        assertEquals(1, minutes)
    }

    @Test
    fun receiverListensForEveryClockChange() {
        show()
        val filter = shadowOf(RuntimeEnvironment.getApplication()).registeredReceivers
            .single { it.intentFilter.hasAction(Intent.ACTION_TIME_TICK) }.intentFilter
        listOf(
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
        ).forEach { assertTrue(it, filter.hasAction(it)) }
    }

    /** Covers configuration-driven reformatting: the clock reads the locale from LocalConfiguration. */
    @Test
    fun localeChangeReformats() {
        var locale by mutableStateOf(Locale.US)
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                EInkTheme {
                    HomeClock(ClockFormat.AUTOMATIC, true, onMinuteChange = { minutes++ }, now = { current })
                }
            }
        }
        compose.waitForIdle()
        locale = Locale.GERMANY
        compose.waitForIdle()
        val text = compose.onNodeWithTag(HOME_CLOCK_DATE_TAG).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString("")
        assertTrue(text, text.contains("Dezember"))
        assertEquals(0, minutes)
    }

    @Test
    fun formatsOffsetZoneAsLocalWallTime() {
        val time = ZonedDateTime.of(2026, 12, 10, 13, 5, 0, 0, ZoneOffset.UTC)
            .withZoneSameInstant(ZoneOffset.ofHoursMinutes(5, 30))
        assertEquals("18:35", formatClockTime(time, true, Locale.US))
    }

    @Test
    fun tickIntoNewMinuteUpdatesAndReportsOnce() {
        show()
        assertEquals(0, minutes)
        current = current.withSecond(30)
        broadcast(Intent.ACTION_TIME_TICK)
        assertEquals(0, minutes)
        current = current.withMinute(6).withSecond(0)
        broadcast(Intent.ACTION_TIME_TICK)
        timeText().assertTextEquals("13:06")
        assertEquals(1, minutes)
    }

    @Test
    fun recompositionDoesNotReportMinute() {
        var format by mutableStateOf(ClockFormat.AUTOMATIC)
        var date by mutableStateOf(false)
        compose.setContent {
            EInkTheme {
                HomeClock(format, date, onMinuteChange = { minutes++ }, now = { current })
            }
        }
        compose.waitForIdle()
        format = ClockFormat.H12
        compose.waitForIdle()
        date = true
        compose.waitForIdle()
        format = ClockFormat.H24
        compose.waitForIdle()
        assertEquals(0, minutes)
    }

    @Test
    fun timeZoneChangeUpdatesAndReports() {
        show()
        current = current.withZoneSameInstant(ZoneId.of("Asia/Kolkata"))
        broadcast(Intent.ACTION_TIMEZONE_CHANGED)
        timeText().assertTextEquals("18:35")
        assertEquals(1, minutes)
    }

    @Test
    fun leavingCompositionUnregistersReceiver() {
        var visible by mutableStateOf(true)
        compose.setContent {
            EInkTheme {
                if (visible) HomeClock(ClockFormat.AUTOMATIC, false, onMinuteChange = {}, now = { current })
            }
        }
        compose.waitForIdle()
        assertEquals(1, tickReceivers())
        visible = false
        compose.waitForIdle()
        assertEquals(0, tickReceivers())
    }
}
