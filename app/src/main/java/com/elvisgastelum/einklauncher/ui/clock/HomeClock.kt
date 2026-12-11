package com.elvisgastelum.einklauncher.ui.clock

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

const val HOME_CLOCK_TIME_TAG = "home_clock_time"

/**
 * Room kept beside the widest time when deciding whether it fits, so a time a little wider than the measured
 * candidates (kerning) still never reaches the edge.
 */
private const val FIT_SLACK = 1.02f

/** At most this many measurements refine a shrunken size; each one only ever lowers it. */
private const val FIT_PASSES = 4

/**
 * The home clock (the date lives in the status line). The time is drawn in the clock role and a 12-hour AM/PM
 * marker in the clockPeriod role, on one line that never wraps. When the widest time of the day does not fit the
 * width it is given (home keeps the top-right corner free for an icon), both shrink together just enough to fit;
 * the size then stays the same all day.
 *
 * It updates from minute ticks (a receiver held only while the screen is started) and calls [onMinuteChange] only
 * when the displayed minute really changes, never on first composition or on a format toggle; home forwards it to
 * the refresh controller as CLOCK_MINUTE. [now] is a seam for tests.
 */
@Composable
fun HomeClock(
    clockFormat: ClockFormat,
    onMinuteChange: () -> Unit,
    modifier: Modifier = Modifier,
    now: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    val reading = rememberClockReading(now)
    val locale = LocalConfiguration.current.locales[0]
    val use24Hour = use24Hour(clockFormat, reading.systemIs24Hour)

    val latestOnMinuteChange by rememberUpdatedState(onMinuteChange)
    val lastMinute = remember { arrayOfNulls<LocalDateTime>(1) }
    val minute = reading.time.toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
    SideEffect {
        val previous = lastMinute[0]
        if (previous != null && previous != minute) latestOnMinuteChange()
        lastMinute[0] = minute
    }

    val clock = EInkTheme.typography.clock
    val period = EInkTheme.typography.clockPeriod
    val measurer = rememberTextMeasurer(cacheSize = 0)
    BoxWithConstraints(modifier) {
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val scale = remember(measurer, clock, period, use24Hour, locale, maxWidth) {
            clockScale(measurer, clock, period, use24Hour, locale, maxWidth)
        }
        Text(
            text = clockTime(reading.time, use24Hour, locale).styled(period.toPeriodSpan(scale)),
            style = clock.scaledBy(scale),
            color = EInkTheme.colors.content,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.testTag(HOME_CLOCK_TIME_TAG),
        )
    }
}

/** 1 when [widest] fits [available] with [FIT_SLACK] to spare, otherwise the factor that makes it fit. */
internal fun fitScale(widest: Int, available: Int): Float {
    if (widest <= 0 || available == Int.MAX_VALUE) return 1f
    val needed = widest * FIT_SLACK
    return if (needed <= available) 1f else available / needed
}

/**
 * The factor for the clock and period roles that fits the widest time of the day into [available] px: 1 when it
 * fits at the role sizes. A system font scale enlarges small sp sizes more than large ones, so a shrunken time is
 * not exactly proportional; the factor is checked by measuring the widest time again and lowered until it fits.
 */
private fun clockScale(
    measurer: TextMeasurer,
    clock: TextStyle,
    period: TextStyle,
    use24Hour: Boolean,
    locale: Locale,
    available: Int,
): Float {
    fun width(time: ClockTime, scale: Float): Int = measurer.measure(
        time.styled(period.toPeriodSpan(scale)),
        clock.scaledBy(scale),
        overflow = TextOverflow.Clip,
        softWrap = false,
        maxLines = 1,
    ).size.width

    // Digit widths add up, so the widest hour at minute 0 and then the widest minute at that hour find the widest
    // time in 84 measurements instead of 1440.
    fun at(hour: Int, minute: Int) =
        clockTime(ZonedDateTime.of(2000, 1, 1, hour, minute, 0, 0, ZoneOffset.UTC), use24Hour, locale)
    val hour = (0..23).maxBy { width(at(it, 0), 1f) }
    val widest = (0..59).map { at(hour, it) }.maxBy { width(it, 1f) }

    var scale = fitScale(width(widest, 1f), available)
    repeat(FIT_PASSES) {
        if (scale >= 1f) return scale
        val correction = fitScale(width(widest, scale), available)
        if (correction >= 1f) return scale
        scale *= correction
    }
    return scale
}

private fun ClockTime.styled(periodStyle: SpanStyle): AnnotatedString = buildAnnotatedString {
    append(text)
    period?.let { addStyle(periodStyle, it.start, it.end) }
}

/** The clockPeriod role as a span inside the clock's line, at [scale]; untracked like the role itself. */
private fun TextStyle.toPeriodSpan(scale: Float) = SpanStyle(
    fontFamily = fontFamily,
    fontWeight = fontWeight,
    fontSize = fontSize * scale,
    letterSpacing = if (letterSpacing.isSpecified) letterSpacing else 0.sp,
)

private fun TextStyle.scaledBy(scale: Float): TextStyle =
    if (scale >= 1f) this else copy(fontSize = fontSize * scale, lineHeight = lineHeight * scale)
