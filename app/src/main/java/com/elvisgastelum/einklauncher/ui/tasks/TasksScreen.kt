package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.util.Locale

/** Test tag of the [TasksScreen] column. */
internal const val TASKS_SCREEN_TAG = "tasksScreen"

/** Test tag of the add-a-task text field. */
internal const val TASK_FIELD_TAG = "taskField"

/** Test tag of the Completed bar at the bottom of [TasksScreen]. */
internal const val COMPLETED_BAR_TAG = "completedBar"

/** A screen title with a plain text action at its end, as the settings screens have. */
@Composable
internal fun TasksTitleRow(title: String, actionLabel: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = EInkTheme.spacing.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = EInkTheme.typography.title,
            color = EInkTheme.colors.content,
            modifier = Modifier.weight(1f),
        )
        TextAction(text = actionLabel, onClick = onAction)
    }
}

/**
 * The Tasks screen: title with Close, the add field with its Add action, the [TASK_TABS] tabs, the open
 * [tasks] of [tab] (list order) in pages, and the Completed bar showing [doneCount]. Tapping a row calls
 * [onToggleDone]; [onTaskLongPress] is the hook for the open-task menu (MVP-84). The typed [text] is owned by the caller
 * (so it can outlive this screen), and the page returns to the first one when [tab] changes.
 */
@Composable
internal fun TasksScreen(
    tab: TaskFilter,
    onTabChange: (TaskFilter) -> Unit,
    text: String,
    onTextChange: (String) -> Unit,
    tasks: List<Task>,
    doneCount: Int,
    calendar: TaskCalendar,
    locale: Locale,
    onAdd: (String) -> Unit,
    onToggleDone: (Task) -> Unit,
    onOpenCompleted: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onTaskLongPress: ((Task) -> Unit)? = null,
) {
    val space = EInkTheme.spacing.M
    var page by rememberSaveable(tab) { mutableIntStateOf(0) }
    Column(
        modifier
            .fillMaxSize()
            .testTag(TASKS_SCREEN_TAG)
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow("Tasks", "Close", onClose)
        AddTaskRow(text, onTextChange, onAdd, Modifier.padding(horizontal = space))
        TaskTabs(tab, onTabChange, Modifier.padding(horizontal = space))
        TaskPagedList(
            tasks = tasks,
            title = ::taskTitle,
            subtitle = { dueLabel(it, calendar, locale) },
            page = page,
            onPageChange = { page = it },
            modifier = Modifier.weight(1f).padding(start = space),
            empty = {
                Text("Nothing to do.", style = EInkTheme.typography.body, color = EInkTheme.colors.content)
                Text("Type above to add a task.", style = EInkTheme.typography.body, color = EInkTheme.colors.divider)
            },
        ) { task ->
            TaskRow(
                title = taskTitle(task),
                subtitle = dueLabel(task, calendar, locale),
                checked = false,
                grey = task.priority == TaskPriority.LOW,
                onToggle = { onToggleDone(task) },
                onLongPress = onTaskLongPress?.let { { it(task) } },
            )
        }
        CompletedBar(doneCount, onOpenCompleted)
    }
}

/** The one-line field with its Add action; Add and the keyboard's Done share one submit and keep the keyboard open. */
@Composable
private fun AddTaskRow(
    text: String,
    onTextChange: (String) -> Unit,
    onAdd: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val submit = {
        if (text.isNotBlank()) {
            onAdd(text)
            onTextChange("")
        }
    }
    val underline = EInkTheme.colors.content
    val thickness = EInkTheme.sizes.FocusBorder
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NoMotionTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier
                .weight(1f)
                .testTag(TASK_FIELD_TAG)
                .drawBehind { drawUnderline(underline, thickness.toPx()) },
            placeholder = "Add a task",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        Spacer(Modifier.width(EInkTheme.spacing.M))
        TextAction("Add", onClick = { submit() }, style = TextActionStyle.Main, enabled = text.isNotBlank())
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawUnderline(color: Color, thicknessPx: Float) {
    drawRect(color, topLeft = Offset(0f, size.height - thicknessPx), size = Size(size.width, thicknessPx))
}

@Composable
private fun TaskTabs(selected: TaskFilter, onTabChange: (TaskFilter) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.L)) {
        TASK_TABS.forEach { tab ->
            val isSelected = tab == selected
            val min = EInkTheme.sizes.MinTouchTarget
            Box(
                Modifier
                    .sizeIn(minWidth = min, minHeight = min)
                    .noMotionClickable(role = Role.Tab) { onTabChange(tab) }
                    .semantics { this.selected = isSelected },
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.width(IntrinsicSize.Max)) {
                    Text(tab.tabLabel(), style = EInkTheme.typography.settingName, color = EInkTheme.colors.content)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(EInkTheme.sizes.FocusBorder)
                            .background(if (isSelected) EInkTheme.colors.content else Color.Transparent),
                    )
                }
            }
        }
    }
}

/** The heavy rule and the always-shown bar that opens the Completed page. */
@Composable
private fun CompletedBar(doneCount: Int, onOpen: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = EInkTheme.spacing.M)
            .height(EInkTheme.sizes.FocusBorder)
            .background(EInkTheme.colors.content),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Button, onClick = onOpen)
            .testTag(COMPLETED_BAR_TAG)
            .padding(horizontal = EInkTheme.spacing.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Completed · $doneCount",
            style = EInkTheme.typography.settingName,
            color = EInkTheme.colors.content,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "›",
            style = EInkTheme.typography.settingName,
            color = EInkTheme.colors.content,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
