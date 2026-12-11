package com.elvisgastelum.einklauncher.ui.clock

import android.icu.text.DateFormat
import android.icu.util.TimeZone
import androidx.compose.ui.text.TextRange
import com.elvisgastelum.einklauncher.data.settings.ClockFormat
import java.text.CharacterIterator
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
    clockTime(time, use24Hour, locale).text

/**
 * A formatted clock time and where its AM/PM marker sits: [period] covers the marker (AM/PM, or the day period some
 * locales use instead, such as "晚上") and the spaces between it and the digits, so both can be drawn at the
 * marker's size. It is null in 24-hour time and when the locale's pattern has no such field.
 */
internal data class ClockTime(val text: String, val period: TextRange?)

/** [time] in the locale's 12- or 24-hour pattern, with its AM/PM marker located wherever the locale puts it. */
internal fun clockTime(time: ZonedDateTime, use24Hour: Boolean, locale: Locale): ClockTime {
    val iterator = formatter(time, if (use24Hour) "Hm" else "hm", locale)
        .formatToCharacterIterator(Date.from(time.toInstant()))
    val text = StringBuilder()
    var start = -1
    var end = -1
    var c = iterator.first()
    while (c != CharacterIterator.DONE) {
        if (PERIOD_FIELDS.any { iterator.getAttribute(it) != null }) {
            if (start < 0) start = text.length
            end = text.length + 1
        }
        text.append(c)
        c = iterator.next()
    }
    if (start < 0) return ClockTime(text.toString(), null)
    while (start > 0 && text[start - 1].isClockSpace()) start--
    while (end < text.length && text[end].isClockSpace()) end++
    return ClockTime(text.toString(), TextRange(start, end))
}

private val PERIOD_FIELDS = listOf(
    DateFormat.Field.AM_PM,
    DateFormat.Field.AM_PM_MIDNIGHT_NOON,
    DateFormat.Field.FLEXIBLE_DAY_PERIOD,
)

/** Plain and no-break spaces; ICU puts a narrow no-break space before AM/PM in many locales. */
private fun Char.isClockSpace(): Boolean = isWhitespace() || Character.isSpaceChar(this)

internal fun formatClockDate(time: ZonedDateTime, locale: Locale): String =
    formatter(time, "EEEMMMd", locale).format(Date.from(time.toInstant()))

/** ICU formats any locale's best pattern, including letters java.time may not accept. */
private fun formatter(time: ZonedDateTime, skeleton: String, locale: Locale): DateFormat {
    val formatter = DateFormat.getInstanceForSkeleton(skeleton, locale)
    // ICU maps offset ids such as "+05:30" to GMT; java.util normalizes them to "GMT+05:30".
    formatter.timeZone = TimeZone.getTimeZone(java.util.TimeZone.getTimeZone(time.zone).id)
    return formatter
}
