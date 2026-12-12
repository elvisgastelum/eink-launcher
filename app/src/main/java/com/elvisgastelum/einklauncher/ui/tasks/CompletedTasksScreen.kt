package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import com.elvisgastelum.einklauncher.domain.tasks.AutoClear
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Test tag of the [CompletedTasksScreen] column. */
internal const val COMPLETED_SCREEN_TAG = "completedScreen"

/** Test tag of the auto clear box at the bottom of [CompletedTasksScreen]. */
internal const val AUTO_CLEAR_BOX_TAG = "autoClearBox"

/** Test tag of the "Auto clear after N days ›" text that opens the delay pop-up (screen G). */
internal const val AUTO_CLEAR_DELAY_TAG = "autoClearDelay"

/**
 * The Completed page. The done tasks, [tasks] newest first, are struck grey rows with a "Done ..." line: tapping a row
 * calls [onRestore], long-pressing it calls [onTaskLongPress] (the Restore, Edit and Delete menu, screen F2). A heavy
 * rule and the footer sit at the very bottom: the box turns auto clear on or off ([onAutoClearChange]), the text
 * "Auto clear after N days ›" calls [onChooseAutoClearDelay] (screen G) and Clear list calls [onClearList] (screen F1;
 * greyed without tasks). "Back" calls [onBack]. The caller keeps the shown [page] ([onPageChange]). The screen only
 * reports intents; the caller opens the pop-ups and writes the changes.
 */
@Composable
internal fun CompletedTasksScreen(
    tasks: List<Task>,
    today: LocalDate,
    zone: ZoneId,
    locale: Locale,
    autoClear: AutoClear,
    page: Int,
    onPageChange: (Int) -> Unit,
    onRestore: (Task) -> Unit,
    onTaskLongPress: (Task) -> Unit,
    onAutoClearChange: (Boolean) -> Unit,
    onChooseAutoClearDelay: () -> Unit,
    onClearList: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = EInkTheme.sizes.Margin
    Column(
        modifier
            .fillMaxSize()
            .testTag(COMPLETED_SCREEN_TAG)
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow("Completed", "Back", onBack)
        TaskPagedList(
            tasks = tasks,
            title = ::taskTitle,
            subtitle = { doneLabel(it.doneAt!!, today, zone, locale) },
            page = page,
            onPageChange = onPageChange,
            modifier = Modifier.weight(1f).padding(start = space),
        ) { task ->
            TaskRow(
                title = taskTitle(task),
                subtitle = doneLabel(task.doneAt!!, today, zone, locale),
                checked = true,
                grey = true,
                struck = true,
                onToggle = { onRestore(task) },
                onLongPress = { onTaskLongPress(task) },
            )
        }
        TasksHeavyRule()
        AutoClearRow(autoClear, onAutoClearChange, onChooseAutoClearDelay)
        Box(Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S), contentAlignment = Alignment.Center) {
            TextAction("Clear list", onClick = onClearList, style = TextActionStyle.Main, enabled = tasks.isNotEmpty())
        }
    }
}

/** The box and the "Auto clear after N days ›" text: two separate touch targets in one row. */
@Composable
private fun AutoClearRow(autoClear: AutoClear, onChange: (Boolean) -> Unit, onChooseDelay: () -> Unit) {
    val touch = EInkTheme.sizes.MinTouchTarget
    val color = EInkTheme.colors.content
    val style = EInkTheme.typography.settingName
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = EInkTheme.sizes.Margin)
            .heightIn(min = touch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .heightIn(min = touch)
                .widthIn(min = touch)
                .noMotionClickable(role = Role.Checkbox) { onChange(!autoClear.enabled) }
                .semantics(mergeDescendants = true) {
                    toggleableState = ToggleableState(autoClear.enabled)
                    contentDescription = "Auto clear"
                }
                .testTag(AUTO_CLEAR_BOX_TAG),
            contentAlignment = Alignment.CenterStart,
        ) {
            TaskCheckbox(autoClear.enabled)
        }
        Row(
            Modifier
                .heightIn(min = touch)
                .noMotionClickable(role = Role.Button, onClick = onChooseDelay)
                .testTag(AUTO_CLEAR_DELAY_TAG),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = autoClearLabel(autoClear.delay), style = style, color = color)
            Text(text = " ›", style = style, color = color, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}
