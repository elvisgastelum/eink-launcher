package com.elvisgastelum.einklauncher.ui.tasks.timer

import androidx.compose.runtime.Composable
import com.elvisgastelum.einklauncher.ui.clock.ClockReading
import com.elvisgastelum.einklauncher.ui.clock.formatClockTime
import com.elvisgastelum.einklauncher.ui.clock.rememberClockReading
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

// A Development task's time spent (MVP-129), in whole minutes and never in seconds.

private const val MINUTES_PER_HOUR = 60

/** Time spent as the task page and home's running line write it: "0 min", "38 min", "1 h", "1 h 12 min". */
fun spentText(minutes: Int): String = hoursAndMinutes(minutes, hour = " h", minute = " min")

/** Time spent as the running task's row tag writes it: "0m", "38m", "1h", "1h 12m". */
fun spentTag(minutes: Int): String = hoursAndMinutes(minutes, hour = "h", minute = "m")

/** Time spent as an epic writes it, short enough for its one line of numbers: "0 m", "40 m", "9 h", "9 h 40 m". */
internal fun spentShort(minutes: Int): String = hoursAndMinutes(minutes, hour = " h", minute = " m")

private fun hoursAndMinutes(minutes: Int, hour: String, minute: String): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> "$rest$minute"
        rest == 0 -> "$hours$hour"
        else -> "$hours$hour $rest$minute"
    }
}

/** The task page's line under a running timer: "Running since 10:42", in the clock's 12- or 24-hour time. */
internal fun runningSinceText(startedAt: Instant, zone: ZoneId, use24Hour: Boolean, locale: Locale): String =
    "Running since " + formatClockTime(startedAt.atZone(zone), use24Hour, locale)

/**
 * The reading the minutes shown are worked out at: [now] in [zone], read again when the clock's minute changes
 * (ACTION_TIME_TICK) and when the screen starts, never in between, so the minutes change once a minute with the clock
 * ([rememberClockReading]: no timers, no service).
 */
@Composable
internal fun rememberMinuteReading(now: () -> Instant, zone: ZoneId): ClockReading =
    rememberClockReading { now().atZone(zone) }
