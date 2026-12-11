package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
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
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * A screen title with a plain text action at its end, as the settings screens have. Without [actionLabel] only the
 * title shows, at the same height.
 */
@Composable
internal fun TasksTitleRow(title: String, actionLabel: String?, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .padding(horizontal = EInkTheme.spacing.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = EInkTheme.typography.title,
            color = EInkTheme.colors.content,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null) TextAction(text = actionLabel, onClick = onAction)
    }
}

/**
 * A move in progress on the Tasks screen (screen C1): [task] is underlined, and Up, Down and Done call [onUp],
 * [onDown] and [onDone].
 */
internal class TaskMove(val task: Task, val onUp: () -> Unit, val onDown: () -> Unit, val onDone: () -> Unit)

/**
 * The Tasks screen: title with Close, the add field with its Add action, the [TASK_TABS] tabs, the open
 * [tasks] of [tab] (list order) in pages, and the Completed bar showing [doneCount]. Tapping a row calls
 * [onToggleDone] and long-pressing it calls [onTaskLongPress] (the task menu). The typed [text] is owned by the
 * caller (so it can outlive this screen): Add and the keyboard's Done pass it to [onSubmit], which updates it. While
 * [editingId] is set the action reads Save, and the field takes the focus when the edit starts. The page returns to
 * the first one when [tab] changes. A task whose page is shown whenever it lands on another page is named by
 * [followId] (for example the task just added).
 *
 * While the field has a focus it got in touch mode (design B, with the on-screen keyboard up) the screen is in adding
 * mode: the tabs, Close and the Completed bar are not composed (the title keeps its height) and the list takes the
 * space under the field; [onAddingStart] is called when it starts. Add, Save, the keyboard's Done and Back end it by
 * clearing the focus, which closes the keyboard; text typed stays in the field when it ends without Add. During an
 * edit Back is left to the caller, which cancels the edit. Outside touch mode (a hardware keyboard or D-pad, with no
 * on-screen keyboard to make room for) nothing hides: there Android hands the focus straight back to the field
 * whenever it is cleared, so focus alone could never end adding mode. A switch between touch and keys while the
 * field keeps the focus changes nothing until the focus leaves.
 *
 * During a [move] (screen C1) the field, the tabs, Close and the Completed bar hide; a "Moving" line names the task,
 * its text is underlined and its page stays shown, and Up, Down and Done sit at the bottom. Up and Down are greyed at
 * the ends of the task's priority group. A tap on any row ends the move like Done, and long-presses do nothing.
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
    onSubmit: (String) -> Unit,
    onToggleDone: (Task) -> Unit,
    onOpenCompleted: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onTaskLongPress: ((Task) -> Unit)? = null,
    editingId: Long? = null,
    move: TaskMove? = null,
    followId: Long? = null,
    onAddingStart: () -> Unit = {},
) {
    val space = EInkTheme.spacing.M
    var page by rememberSaveable(tab) { mutableIntStateOf(0) }
    val field = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val inputModes = LocalInputModeManager.current
    // True while the field has the focus it got in touch mode. Read when the focus arrives, so a later switch between
    // touch and keys leaves the layout as it is, and the focus Android hands back outside touch mode counts as not adding.
    var focusedByTouch by remember { mutableStateOf(false) }
    val adding = focusedByTouch && move == null
    LaunchedEffect(adding) { if (adding) onAddingStart() }
    // The field is not composed during a move, so the focus waits until it is back.
    LaunchedEffect(editingId, move == null) {
        if (editingId != null && move == null) field.requestFocus()
        if (editingId == null) focusManager.clearFocus(force = true)
    }
    BackHandler(enabled = adding && editingId == null) { focusManager.clearFocus(force = true) }
    Column(
        modifier
            .fillMaxSize()
            .testTag(TASKS_SCREEN_TAG)
            .padding(top = space, bottom = space),
    ) {
        if (move == null) {
            TasksTitleRow("Tasks", if (adding) null else "Close", onClose)
            AddTaskRow(
                text = text,
                onTextChange = onTextChange,
                onSubmit = {
                    onSubmit(it)
                    focusManager.clearFocus(force = true)
                },
                onBlankDone = { focusManager.clearFocus(force = true) },
                onFocusChange = { focused -> focusedByTouch = focused && inputModes.inputMode == InputMode.Touch },
                actionLabel = if (editingId != null) "Save" else "Add",
                focus = field,
                modifier = Modifier.padding(horizontal = space),
            )
            if (!adding) TaskTabs(tab, onTabChange, Modifier.padding(horizontal = space))
        } else {
            TasksTitleRow("Tasks", actionLabel = null, onAction = {})
            Text(
                text = "Moving \"${move.task.text}\"",
                style = EInkTheme.typography.value,
                color = EInkTheme.colors.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = space, vertical = EInkTheme.spacing.XS),
            )
        }
        TaskPagedList(
            tasks = tasks,
            title = ::taskTitle,
            subtitle = { dueLabel(it, calendar, locale) },
            page = page,
            onPageChange = { page = it },
            modifier = Modifier.weight(1f).padding(start = space),
            // Not while adding: the list resizes then, and must not jump to the last new task (see onAddingStart).
            followId = move?.task?.id ?: followId.takeUnless { adding },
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
                onToggle = { if (move != null) move.onDone() else onToggleDone(task) },
                // Stays set during a move (see TaskRow), but does nothing then.
                onLongPress = onTaskLongPress?.let { open -> { if (move == null) open(task) } },
                underlined = task.id == move?.task?.id,
            )
        }
        if (move != null) {
            MoveControls(move, tasks)
        } else if (!adding) {
            CompletedBar(doneCount, onOpenCompleted)
        }
    }
}

/** Up and Down (greyed at the ends of the moved task's priority group within [tasks]) and Done, at the bottom centre. */
@Composable
private fun MoveControls(move: TaskMove, tasks: List<Task>) {
    val index = tasks.indexOfFirst { it.id == move.task.id }
    val priority = move.task.priority
    val canUp = index > 0 && tasks[index - 1].priority == priority
    val canDown = index >= 0 && index < tasks.lastIndex && tasks[index + 1].priority == priority
    Row(
        Modifier.fillMaxWidth().padding(top = EInkTheme.spacing.S),
        horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextAction("Up", onClick = move.onUp, enabled = canUp)
        TextAction("Down", onClick = move.onDown, enabled = canDown)
        TextAction("Done", onClick = move.onDone, style = TextActionStyle.Main)
    }
}

/**
 * The one-line field with its action ([actionLabel]: Add, or Save while editing); the action and the keyboard's Done
 * share one submit, which passes non-blank text to [onSubmit]; the keyboard's Done on blank text calls [onBlankDone].
 * [focus] focuses the field, and [onFocusChange] reports whether it has the focus (false when it leaves composition).
 */
@Composable
private fun AddTaskRow(
    text: String,
    onTextChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onBlankDone: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    actionLabel: String,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val submit = {
        if (text.isNotBlank()) onSubmit(text) else onBlankDone()
    }
    DisposableEffect(Unit) { onDispose { onFocusChange(false) } }
    val underline = EInkTheme.colors.content
    val thickness = EInkTheme.sizes.FocusBorder
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NoMotionTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .onFocusChanged { onFocusChange(it.isFocused) }
                .testTag(TASK_FIELD_TAG)
                .drawBehind { drawUnderline(underline, thickness.toPx()) },
            placeholder = "Add a task",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            // Edit fills the field with the task's text; typing then continues after it.
            cursorAtEndWhenSet = true,
        )
        Spacer(Modifier.width(EInkTheme.spacing.M))
        TextAction(actionLabel, onClick = { submit() }, style = TextActionStyle.Main, enabled = text.isNotBlank())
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
    TasksHeavyRule()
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

/** The heavy rule above the Completed bar and the Completed page's footer: full width less the side margins. */
@Composable
internal fun TasksHeavyRule(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = EInkTheme.spacing.M)
            .height(EInkTheme.sizes.FocusBorder)
            .background(EInkTheme.colors.content),
    )
}
