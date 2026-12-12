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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.TasksOnHome
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.notifications.NotificationStatus
import com.elvisgastelum.einklauncher.ui.clock.rememberBatteryPercent
import com.elvisgastelum.einklauncher.ui.clock.formatClockDate
import com.elvisgastelum.einklauncher.ui.clock.rememberClockReading
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.ZonedDateTime

const val HOME_STATUS_DATE_TAG = "home_status_date"
const val HOME_STATUS_BATTERY_TAG = "home_status_battery"
const val HOME_STATUS_NOTIFICATIONS_TAG = "home_status_notifications"
const val HOME_STATUS_TASKS_TAG = "home_status_tasks"
const val HOME_STATUS_HABITS_TAG = "home_status_habits"
const val HOME_STATUS_MOVING_TAG = "home_status_moving"

private const val SEPARATOR = " · "

/**
 * The status line under the home clock: date (when Date is on), battery percent, when the notification
 * count is on and access is available the total with a bell, then the open task count of the period chosen
 * in Tasks on home, and last the habits left today ([taskCounts]; null while it loads; neither shows with
 * Off). Segments that are absent are skipped; with none the line renders nothing and takes no space. It reads
 * only state, so it never triggers a refresh by itself. Any spacing it needs goes inside itself. Tapping the
 * task count or the habits calls [onOpenTasks] with the Tasks tab it opens. [now] is a seam for tests.
 *
 * Nothing on the line is cut. The segments flow like words: one that does not fit beside the segment before it
 * starts a second line at the left edge, in the same order and without its separator (at text size XL on a phone
 * the date stays whole and the rest goes below it). A segment wraps inside itself only when it alone is wider than
 * the line.
 */
@Composable
fun HomeStatusLine(
    settings: LauncherSettings,
    modifier: Modifier = Modifier,
    now: () -> ZonedDateTime = { ZonedDateTime.now() },
    taskCounts: TaskCounts? = null,
    onOpenTasks: (TaskFilter) -> Unit = {},
) {
    val battery by rememberBatteryPercent()
    val total by rememberNotificationTotal()

    val showDate = settings.showDate
    val batteryText = battery?.let { "$it%" }
    val count = if (settings.showNotificationCount && total > 0) total else null
    val period = settings.tasksOnHome
    val taskCount = period.filter?.let { taskCounts?.get(it) } ?: 0
    val tasksText = homeTaskCountText(period, taskCount)
    val habitsLeft = if (period == TasksOnHome.OFF) 0 else taskCounts?.habitsLeft ?: 0
    val habitsText = homeHabitsLeftText(habitsLeft)

    if (!showDate && batteryText == null && count == null && tasksText == null && habitsText == null) return

    val style = EInkTheme.typography.body
    val color = EInkTheme.colors.content
    StatusLineFlow(modifier) {
        if (showDate) StatusDate(now, style, color)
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
        if (tasksText != null) {
            if (showDate || batteryText != null || count != null) Separator(style, color)
            val description = homeTaskCountDescription(period, taskCount)
            Text(
                tasksText,
                style = style,
                color = color,
                modifier = Modifier
                    .testTag(HOME_STATUS_TASKS_TAG)
                    .noMotionClickable(onClickLabel = "Open Tasks", role = Role.Button) { onOpenTasks(period.tab) }
                    .semantics { contentDescription = description },
            )
        }
        if (habitsText != null) {
            if (showDate || batteryText != null || count != null || tasksText != null) Separator(style, color)
            val description = if (habitsLeft == 1) "1 habit left today" else "$habitsLeft habits left today"
            Text(
                habitsText,
                style = style,
                color = color,
                modifier = Modifier
                    .testTag(HOME_STATUS_HABITS_TAG)
                    .noMotionClickable(onClickLabel = "Open Tasks", role = Role.Button) { onOpenTasks(period.tab) }
                    .semantics { contentDescription = description },
            )
        }
    }
}

/**
 * The status line while a favorite moves on home (screen 5a): "Moving <label>" in the status line's style,
 * on one line, in place of every other segment.
 */
@Composable
fun HomeMovingLine(label: String, modifier: Modifier = Modifier) {
    Text(
        "Moving $label",
        style = EInkTheme.typography.body,
        color = EInkTheme.colors.content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.testTag(HOME_STATUS_MOVING_TAG),
    )
}

/**
 * The task count as the status line shows it: "4 tasks" ("1 task") for All, then "2 today", "3 this week",
 * "4 this sprint" or "9 this month". Null with Off or with nothing to do, so the line shows nothing.
 */
internal fun homeTaskCountText(period: TasksOnHome, count: Int): String? {
    if (count <= 0) return null
    return when (period) {
        TasksOnHome.OFF -> null
        TasksOnHome.ALL -> if (count == 1) "1 task" else "$count tasks"
        TasksOnHome.TODAY -> "$count today"
        TasksOnHome.THIS_WEEK -> "$count this week"
        TasksOnHome.THIS_SPRINT -> "$count this sprint"
        TasksOnHome.THIS_MONTH -> "$count this month"
    }
}

/** The habits left today as the status line shows them: "2 habits left" ("1 habit left"); null with none left. */
internal fun homeHabitsLeftText(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> "1 habit left"
    else -> "$count habits left"
}

/** What TalkBack says for the count, which alone would not say what is counted: "3 open tasks this week". */
private fun homeTaskCountDescription(period: TasksOnHome, count: Int): String {
    val tasks = if (count == 1) "1 open task" else "$count open tasks"
    return when (period) {
        TasksOnHome.OFF, TasksOnHome.ALL -> tasks
        TasksOnHome.TODAY -> "$tasks today"
        TasksOnHome.THIS_WEEK -> "$tasks this week"
        TasksOnHome.THIS_SPRINT -> "$tasks this sprint"
        TasksOnHome.THIS_MONTH -> "$tasks this month"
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

/** The dot between segments; silent for TalkBack. It is dropped where its segment starts a new line. */
@Composable
private fun Separator(style: TextStyle, color: Color) {
    Text(
        SEPARATOR,
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.layoutId(SeparatorSlot).clearAndSetSemantics {},
    )
}

/** Marks a [Separator] for [StatusLineFlow]: it belongs to the segment after it. */
private object SeparatorSlot

/**
 * Lays the status line's segments out in reading order, each after its separator, on as many lines as they need
 * (one at text size M on a phone): a segment that does not fit beside the one before it starts the next line at the
 * left edge and its separator is left out. Items on a line are centred on it. As wide as its longest line.
 */
@Composable
private fun StatusLineFlow(modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        // Each segment with the separator measured just before it (none for the first).
        val pieces = mutableListOf<Pair<Placeable?, Placeable>>()
        var separator: Placeable? = null
        measurables.forEach { measurable ->
            val placeable = measurable.measure(loose)
            if (measurable.layoutId == SeparatorSlot) {
                separator = placeable
            } else {
                pieces += separator to placeable
                separator = null
            }
        }
        // Lines of (separator shown or null, segment).
        val lines = mutableListOf<MutableList<Pair<Placeable?, Placeable>>>()
        var lineWidth = 0
        pieces.forEach { (before, segment) ->
            val line = lines.lastOrNull()
            val joined = lineWidth + (before?.width ?: 0) + segment.width
            if (line != null && joined <= constraints.maxWidth) {
                line += before to segment
                lineWidth = joined
            } else {
                lines += mutableListOf<Pair<Placeable?, Placeable>>(null to segment)
                lineWidth = segment.width
            }
        }
        val heights = lines.map { line -> line.maxOf { (before, segment) -> maxOf(before?.height ?: 0, segment.height) } }
        val widths = lines.map { line -> line.sumOf { (before, segment) -> (before?.width ?: 0) + segment.width } }
        val width = (widths.maxOrNull() ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = heights.sum().coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var y = 0
            lines.forEachIndexed { index, line ->
                val lineHeight = heights[index]
                var x = 0
                line.forEach { (before, segment) ->
                    if (before != null) {
                        before.place(x, y + (lineHeight - before.height) / 2)
                        x += before.width
                    }
                    segment.place(x, y + (lineHeight - segment.height) / 2)
                    x += segment.width
                }
                y += lineHeight
            }
        }
    }
}

/**
 * The date; composed only while Date is on, so the minute receiver is held only then. Never cut: it wraps inside
 * itself only if it alone is wider than the line.
 */
@Composable
private fun StatusDate(now: () -> ZonedDateTime, style: TextStyle, color: Color) {
    val reading = rememberClockReading(now)
    val locale = LocalConfiguration.current.locales[0]
    Text(
        formatClockDate(reading.time, locale),
        style = style,
        color = color,
        modifier = Modifier.testTag(HOME_STATUS_DATE_TAG),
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
