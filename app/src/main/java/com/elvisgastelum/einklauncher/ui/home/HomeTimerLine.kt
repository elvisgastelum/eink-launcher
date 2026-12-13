package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TimerRules
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.tasks.timer.rememberMinuteReading
import com.elvisgastelum.einklauncher.ui.tasks.timer.spentText
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.Instant
import java.time.ZoneOffset

/** Test tag of home's running timer line (MVP-129). */
const val HOME_TIMER_LINE_TAG = "homeTimerLine"

/** What a tap on home's running timer line says it does. */
internal const val OPEN_RUNNING_TASK_LABEL = "Open the task"

/**
 * The running task home shows (MVP-129): [task], its minutes worked out at [now] once a minute, and [onOpen], which
 * opens its page in Tasks.
 */
class HomeRunningTimer(val task: Task, val now: () -> Instant, val onOpen: () -> Unit)

/**
 * Home's running timer line (design page 03, "While a timer runs, a thin line shows it; tap it to open the task"): "▶"
 * and the task's text, cut to one line, then its minutes ("38 min") at the right end, between two thin rules. The whole
 * line is a 48 dp target that calls [HomeRunningTimer.onOpen]. The minutes change once a minute, with the clock.
 */
@Composable
internal fun HomeTimerLine(timer: HomeRunningTimer, modifier: Modifier = Modifier) {
    val reading = rememberMinuteReading(timer.now, ZoneOffset.UTC)
    val minutes = TimerRules.minutes(timer.task, reading.time.toInstant())
    val content = EInkTheme.colors.content
    val style = EInkTheme.typography.label
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(onClickLabel = OPEN_RUNNING_TASK_LABEL, role = Role.Button, onClick = timer.onOpen)
            .testTag(HOME_TIMER_LINE_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                // The rules above and below, drawn so they take no height of their own.
                .drawBehind {
                    val rule = EInkSizes.Hairline.toPx()
                    drawRect(content, Offset.Zero, Size(size.width, rule))
                    drawRect(content, Offset(0f, size.height - rule), Size(size.width, rule))
                }
                .padding(vertical = EInkTheme.spacing.XS),
            horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "▶", style = style, color = content)
            Text(
                text = timer.task.text,
                style = style,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(text = spentText(minutes), style = style, color = content, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * Keeps [into] holding the running task of a Development project ([TasksRepository.running]) while the screen is
 * started and [shown]; null otherwise. It outlives home, as the task counts do, so home has it on its first frame.
 */
@Composable
internal fun CollectRunningTask(tasksRepository: TasksRepository, shown: Boolean, into: MutableState<Task?>) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val started = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(tasksRepository, shown, started) {
        if (!shown) into.value = null
        if (shown && started) tasksRepository.running.collect { into.value = it }
    }
}
