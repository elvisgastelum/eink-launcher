package com.elvisgastelum.einklauncher.ui.clock

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

const val HOME_CLOCK_TIME_TAG = "home_clock_time"
const val HOME_CLOCK_DATE_TAG = "home_clock_date"

/**
 * The home clock and optional date. It updates from minute ticks (a receiver held only while the
 * screen is started) and calls [onMinuteChange] only when the displayed minute really changes,
 * never on first composition or on a format or date toggle; home forwards it to the refresh
 * controller as CLOCK_MINUTE. [now] is a seam for tests.
 */
@Composable
fun HomeClock(
    clockFormat: ClockFormat,
    showDate: Boolean,
    onMinuteChange: () -> Unit,
    modifier: Modifier = Modifier,
    now: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    val reading = rememberClockReading(now)
    val locale = LocalConfiguration.current.locales[0]

    val latestOnMinuteChange by rememberUpdatedState(onMinuteChange)
    val lastMinute = remember { arrayOfNulls<LocalDateTime>(1) }
    val minute = reading.time.toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
    SideEffect {
        val previous = lastMinute[0]
        if (previous != null && previous != minute) latestOnMinuteChange()
        lastMinute[0] = minute
    }

    Column(modifier) {
        Text(
            text = formatClockTime(reading.time, use24Hour(clockFormat, reading.systemIs24Hour), locale),
            style = EInkTheme.typography.title,
            color = EInkTheme.colors.content,
            modifier = Modifier.testTag(HOME_CLOCK_TIME_TAG),
        )
        if (showDate) {
            Text(
                text = formatClockDate(reading.time, locale),
                style = EInkTheme.typography.body,
                color = EInkTheme.colors.secondaryContent,
                modifier = Modifier.testTag(HOME_CLOCK_DATE_TAG),
            )
        }
    }
}
