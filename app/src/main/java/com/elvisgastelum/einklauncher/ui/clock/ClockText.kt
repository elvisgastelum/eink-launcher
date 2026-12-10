package com.elvisgastelum.einklauncher.ui.clock

import android.icu.text.DateFormat
import android.icu.util.TimeZone
import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale

/** Resolves the 12/24 hour choice: AUTOMATIC follows the system setting. */
internal fun use24Hour(format: ClockFormat, systemIs24Hour: Boolean): Boolean = when (format) {
    ClockFormat.AUTOMATIC -> systemIs24Hour
    ClockFormat.H12 -> false
    ClockFormat.H24 -> true
}

internal fun formatClockTime(time: ZonedDateTime, use24Hour: Boolean, locale: Locale): String =
    format(time, if (use24Hour) "Hm" else "hm", locale)

internal fun formatClockDate(time: ZonedDateTime, locale: Locale): String =
    format(time, "EEEEMMMMd", locale)

/** ICU formats any locale's best pattern, including letters java.time may not accept. */
private fun format(time: ZonedDateTime, skeleton: String, locale: Locale): String {
    val formatter = DateFormat.getInstanceForSkeleton(skeleton, locale)
    // ICU maps offset ids such as "+05:30" to GMT; java.util normalizes them to "GMT+05:30".
    formatter.timeZone = TimeZone.getTimeZone(java.util.TimeZone.getTimeZone(time.zone).id)
    return formatter.format(Date.from(time.toInstant()))
}
