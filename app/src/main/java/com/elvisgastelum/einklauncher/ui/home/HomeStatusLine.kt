package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.notifications.NotificationStatus
import com.elvisgastelum.einklauncher.ui.clock.rememberBatteryPercent
import com.elvisgastelum.einklauncher.ui.clock.formatClockDate
import com.elvisgastelum.einklauncher.ui.clock.rememberClockReading
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.ZonedDateTime

const val HOME_STATUS_DATE_TAG = "home_status_date"
const val HOME_STATUS_BATTERY_TAG = "home_status_battery"
const val HOME_STATUS_NOTIFICATIONS_TAG = "home_status_notifications"

private const val SEPARATOR = " · "

/**
 * The status line under the home clock: date (when Date is on), battery percent and, when the
 * notification count is on and access is available, the total with a bell. Segments that are absent are
 * skipped; with none the line renders nothing and takes no space. It reads only state, so it never
 * triggers a refresh by itself. Any spacing it needs goes inside itself. [now] is a seam for tests.
 */
@Composable
fun HomeStatusLine(
    settings: LauncherSettings,
    modifier: Modifier = Modifier,
    now: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    val battery by rememberBatteryPercent()
    val total by rememberNotificationTotal()

    val showDate = settings.showDate
    val batteryText = battery?.let { "$it%" }
    val count = if (settings.showNotificationCount && total > 0) total else null

    if (!showDate && batteryText == null && count == null) return

    val style = EInkTheme.typography.body
    val color = EInkTheme.colors.content
    // One row, one text line high whichever segments show; only the date gives way when space runs out.
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (showDate) StatusDate(now, style, color, Modifier.weight(1f, fill = false))
        if (batteryText != null) {
            if (showDate) Separator(style, color)
            Text(
                batteryText,
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag(HOME_STATUS_BATTERY_TAG),
            )
        }
        if (count != null) {
            if (showDate || batteryText != null) Separator(style, color)
            val description = if (count == 1) "1 notification" else "$count notifications"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .testTag(HOME_STATUS_NOTIFICATIONS_TAG)
                    .clearAndSetSemantics { contentDescription = description },
            ) {
                Text(count.toString() + " ", style = style, color = color, maxLines = 1, softWrap = false)
                Bell(color)
            }
        }
    }
}

/**
 * The total of notifications, as state. Only the total matters: a change in the app set with the same
 * total must not redraw the reader.
 */
@Composable
internal fun rememberNotificationTotal(): State<Int> {
    val statusFlow = LocalOptInServices.current.notificationStatus.status
    val status by statusFlow.collectAsState()
    return remember(statusFlow) {
        derivedStateOf { (status as? NotificationStatus.Available)?.total ?: 0 }
    }
}

/** The dot between segments; silent for TalkBack. */
@Composable
private fun Separator(style: TextStyle, color: Color) {
    Text(SEPARATOR, style = style, color = color, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics {})
}

/** The date; composed only while Date is on, so the minute receiver is held only then. */
@Composable
private fun StatusDate(now: () -> ZonedDateTime, style: TextStyle, color: Color, modifier: Modifier) {
    val reading = rememberClockReading(now)
    val locale = LocalConfiguration.current.locales[0]
    Text(
        formatClockDate(reading.time, locale),
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.testTag(HOME_STATUS_DATE_TAG),
    )
}

/** A small outlined bell about one text line tall. */
@Composable
private fun Bell(color: Color) {
    val size = with(LocalDensity.current) { EInkTheme.typography.body.fontSize.toDp() }
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(w * 0.18f, h * 0.76f)
            lineTo(w * 0.18f, h * 0.72f)
            cubicTo(w * 0.28f, h * 0.62f, w * 0.28f, h * 0.50f, w * 0.28f, h * 0.42f)
            cubicTo(w * 0.28f, h * 0.22f, w * 0.72f, h * 0.22f, w * 0.72f, h * 0.42f)
            cubicTo(w * 0.72f, h * 0.50f, w * 0.72f, h * 0.62f, w * 0.82f, h * 0.72f)
            lineTo(w * 0.82f, h * 0.76f)
            close()
        }
        drawPath(body, color, style = stroke)
        drawLine(color, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.22f), stroke.width, StrokeCap.Round)
        drawLine(color, Offset(w * 0.42f, h * 0.86f), Offset(w * 0.58f, h * 0.86f), stroke.width, StrokeCap.Round)
    }
}
