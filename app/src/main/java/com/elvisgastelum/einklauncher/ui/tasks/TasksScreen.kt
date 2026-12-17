package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.ui.components.NoMotionTextField
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.gestures.GestureScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.ScreenGestures
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.util.Locale

/** Test tag of the [TasksScreen] column. */
internal const val TASKS_SCREEN_TAG = "tasksScreen"

/** Test tag of the add-a-task text field. */
internal const val TASK_FIELD_TAG = "taskField"

/** Test tag of the "▾" after the project's name in a switchable title, drawn apart so a long name never cuts it off. */
internal const val PROJECT_TITLE_MARKER_TAG = "projectTitleMarker"

/** Test tag of the line under the title of [TasksScreen] (a Checklist's date and done steps). */
internal const val TASKS_STATUS_LINE_TAG = "tasksStatusLine"

/** Test tag of the Completed bar at the bottom of [TasksScreen]. */
internal const val COMPLETED_BAR_TAG = "completedBar"

/**
 * A screen title with a plain text action at its end, as the settings screens have. Without [actionLabel] only the
 * title shows, at the same height. The title is one line, cut with an ellipsis. With [onTitleClick] the title is a
 * button (at least 48 dp high, "Switch project" as its click label) that opens the project pop-up. With [onMenu] a plain
 * "⋯" action, which opens the menu [menuDescription] names (the project's), sits before the end action.
 */
@Composable
internal fun TasksTitleRow(
    title: String,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    onTitleClick: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
    menuDescription: String = "Project menu",
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .padding(horizontal = EInkTheme.sizes.Margin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val titleText: @Composable (String, Modifier) -> Unit = { text, textModifier ->
            Text(
                text = text,
                style = EInkTheme.typography.title,
                color = EInkTheme.colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = textModifier,
            )
        }
        if (onTitleClick != null) {
            // The name is cut before the marker, so a long name never hides the "▾"; read out as one text, the title.
            val name = title.removeSuffix(PROJECT_TITLE_MARKER)
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = EInkTheme.sizes.MinTouchTarget)
                    .noMotionClickable(onClickLabel = "Switch project", role = Role.Button, onClick = onTitleClick)
                    .clearAndSetSemantics { text = AnnotatedString(title) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                titleText(name, Modifier.weight(1f, fill = false))
                if (name != title) titleText(PROJECT_TITLE_MARKER, Modifier.testTag(PROJECT_TITLE_MARKER_TAG))
            }
        } else {
            // As before projects: the text itself fills the row up to the actions (the Completed and month pages).
            titleText(title, Modifier.weight(1f))
        }
        if (onMenu != null) {
            TextAction(text = "⋯", onClick = onMenu, modifier = Modifier.semantics { contentDescription = menuDescription })
        }
        if (actionLabel != null) TextAction(text = actionLabel, onClick = onAction)
    }
}

/** Test tag of a [FieldSuggestion] row under the add field. */
internal const val FIELD_SUGGESTION_TAG = "fieldSuggestion"

/** One suggestion under the add field: its [label], and [onPick] for a tap (the caller adds it and clears the field). */
internal class FieldSuggestion(val label: String, val onPick: () -> Unit)

/**
 * A move in progress on the Tasks screen (screen C1): [task] is underlined, and Up, Down and Done call [onUp],
 * [onDown] and [onDone].
 */
internal class TaskMove(val task: Task, val onUp: () -> Unit, val onDown: () -> Unit, val onDone: () -> Unit)

/**
 * The Tasks screen of one project: the [title] (a button when [onTitleClick] is set) with "⋯" ([onMenu]) and Close, the
 * add field (placeholder [hint]) with its Add action, the [TASK_TABS] tabs, the open
 * [tasks] of [tab] (list order) in pages, and the Completed bar showing [doneCount]. A null [tab] shows no tabs and a
 * null [doneCount] no Completed bar. With [simple] it is a Simple list instead: no due line, no grey for Low, checked
 * [tasks] kept in the list as checked, struck grey rows (a tap checks or unchecks, whichever the caller does in
 * [onToggleDone]), and its own empty note. Tapping a row calls
 * [onToggleDone] and long-pressing it calls [onTaskLongPress] (the task menu). The typed [text] is owned by the
 * caller (so it can outlive this screen): Add and the keyboard's Done pass it to [onSubmit], which updates it. While
 * [editingId] is set the action reads Save, and the field takes the focus when the edit starts. The page returns to
 * the first one when [tab] changes (the caller keys the screen on its project for the same). A task whose page is shown whenever it lands on another page is named by
 * [followId] (for example the task just added). A Checklist passes its [statusLine], shown under the title (not
 * while adding), and the group [header] over the first step of each group.
 *
 * The list's gestures are the Tasks ones (`resolveSwipe`): swipe down on its first page puts the cursor in the field
 * and opens the keyboard, ready for a new task (not during a move, when the field is hidden); right to left goes home
 * through [onGoHome].
 *
 * While the field has a focus it got in touch mode (design B, with the on-screen keyboard up) the screen is in adding
 * mode: the tabs, Close and the Completed bar are not composed (the title keeps its height) and the list takes the
 * space under the field; [onAddingStart] is called when it starts. Add, Save, the keyboard's Done and Back end it by
 * clearing the focus, which closes the keyboard; text typed stays in the field when it ends without Add. A hardware
 * Enter does what Done does, except that on blank text it does nothing; while adding it also closes the keyboard and
 * moves the focus to an invisible parking target, because a hardware key leaves touch mode and Android would hand a
 * cleared focus straight back to the field. During an edit Back is left to the caller, which cancels the edit.
 * Outside touch mode (a hardware keyboard or D-pad, with no on-screen keyboard to make room for) nothing hides: there
 * Android hands the focus straight back to the field whenever it is cleared, so focus alone could never end adding
 * mode. A switch between touch and keys while the field keeps the focus changes nothing until the focus leaves.
 *
 * During a [move] (screen C1) the field, the tabs, Close and the Completed bar hide; a "Moving" line names the task,
 * its text is underlined and its page stays shown, and Up, Down and Done sit at the bottom. Up and Down are greyed at
 * the ends of the task's priority group. A tap on any row ends the move like Done, and long-presses do nothing.
 *
 * [trailing] gives the text at a row's end ([TaskPagedList]), none by default: a Shopping list passes its amounts there,
 * and its aisle and In the cart headers through [header]. While adding (not editing) the [suggestions] show as rows
 * under the field, above the list; a tap calls its `onPick` and ends adding as Add does.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TasksScreen(
    tab: TaskFilter?,
    onTabChange: (TaskFilter) -> Unit,
    text: String,
    onTextChange: (String) -> Unit,
    tasks: List<Task>,
    doneCount: Int?,
    calendar: TaskCalendar,
    locale: Locale,
    onSubmit: (String) -> Unit,
    onToggleDone: (Task) -> Unit,
    onOpenCompleted: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onGoHome: () -> Unit = {},
    onTaskLongPress: ((Task) -> Unit)? = null,
    editingId: Long? = null,
    move: TaskMove? = null,
    followId: Long? = null,
    onAddingStart: () -> Unit = {},
    title: String = "Tasks",
    onTitleClick: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
    hint: String = "Add a task",
    simple: Boolean = false,
    // Another type's own list (MVP-127, Development): [list] replaces the paged tasks, getting the task to follow and
    // the list's modifier; [bottomBar] shows at the bottom while not adding; [closeLabel] names the title row's action;
    // [tabs] shows where the Tasks tabs do (MVP-131), also only while not adding.
    list: (@Composable (followId: Long?, modifier: Modifier) -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    closeLabel: String = "Close",
    tabs: (@Composable () -> Unit)? = null,
    statusLine: String? = null,
    header: (Task) -> String? = { null },
    trailing: (Task) -> String? = { null },
    suggestions: List<FieldSuggestion> = emptyList(),
) {
    val space = EInkTheme.sizes.Margin
    var page by rememberSaveable(tab) { mutableIntStateOf(0) }
    val field = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val inputModes = LocalInputModeManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val parking = remember { FocusRequester() }
    // True while a hardware Enter that ended adding has parked the focus on the parking target.
    var parked by remember { mutableStateOf(false) }
    // True while the field has the focus it got in touch mode. Read when the focus arrives, so a later switch between
    // touch and keys leaves the layout as it is, and the focus Android hands back outside touch mode counts as not adding.
    var focusedByTouch by remember { mutableStateOf(false) }
    val adding = focusedByTouch && move == null
    LaunchedEffect(adding) { if (adding) onAddingStart() }
    // The field is not composed during a move, so the focus waits until it is back.
    LaunchedEffect(editingId, move == null) {
        if (editingId != null && move == null) field.requestFocus()
        // A hardware Enter that saved an edit has parked the focus; clearing it there would hand it back to the field
        // outside touch mode.
        if (editingId == null && !parked) focusManager.clearFocus(force = true)
    }
    BackHandler(enabled = adding && editingId == null) { focusManager.clearFocus(force = true) }
    val submitAndEnd: (String) -> Unit = {
        onSubmit(it)
        focusManager.clearFocus(force = true)
    }
    // The keyboard is asked for too, as the field may already hold the focus with it hidden.
    val listGestures = ScreenGestures(
        GestureScreen.Tasks,
        onGoHome = onGoHome,
        onFocusField = if (move == null) {
            {
                field.requestFocus()
                keyboard?.show()
            }
        } else {
            null
        },
    )
    Column(
        modifier
            .fillMaxSize()
            .testTag(TASKS_SCREEN_TAG)
            // Outside touch mode Android hands a cleared focus to whatever it finds first: that stays the field, not the
            // title button that now sits above it.
            .focusProperties { enter = { if (move == null) field else FocusRequester.Default } }
            .focusGroup()
            .padding(top = space, bottom = space),
    ) {
        // Where a hardware Enter that ends adding puts the focus; it draws nothing and takes the focus only then.
        Box(
            Modifier
                .focusRequester(parking)
                .focusProperties { canFocus = parked }
                .onFocusChanged { if (!it.isFocused) parked = false }
                .focusTarget(),
        )
        if (move == null) {
            TasksTitleRow(
                title = title,
                actionLabel = if (adding) null else closeLabel,
                onAction = onClose,
                onTitleClick = onTitleClick,
                onMenu = if (adding) null else onMenu,
            )
            if (!adding && statusLine != null) {
                Text(
                    text = statusLine,
                    style = EInkTheme.typography.value,
                    color = EInkTheme.colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = space).testTag(TASKS_STATUS_LINE_TAG),
                )
            }
            AddTaskRow(
                text = text,
                onTextChange = onTextChange,
                onSubmit = submitAndEnd,
                onBlankDone = { focusManager.clearFocus(force = true) },
                onEnterKey = { submitted ->
                    if (adding) {
                        keyboard?.hide()
                        onSubmit(submitted)
                        parked = true
                        // Should the parking target refuse the focus, end adding as Done does.
                        if (!parking.requestFocus(FocusDirection.Enter)) {
                            parked = false
                            focusManager.clearFocus(force = true)
                        }
                    } else {
                        submitAndEnd(submitted)
                    }
                },
                onFocusChange = { focused -> focusedByTouch = focused && inputModes.inputMode == InputMode.Touch },
                actionLabel = if (editingId != null) "Save" else "Add",
                hint = hint,
                focus = field,
                modifier = Modifier.padding(horizontal = space),
            )
            if (!adding && tab != null) TaskTabs(tab, onTabChange, Modifier.padding(horizontal = space))
            if (!adding && tabs != null) tabs()
        } else {
            TasksTitleRow(title, actionLabel = null, onAction = {})
            Text(
                text = "Moving \"${move.task.text}\"",
                style = EInkTheme.typography.value,
                color = EInkTheme.colors.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = space, vertical = EInkTheme.spacing.XS),
            )
        }
        // Shopping (MVP-132): earlier items that match what is typed.
        if (adding && editingId == null) {
            suggestions.forEach { suggestion ->
                FieldSuggestionRow(suggestion.label) {
                    suggestion.onPick()
                    focusManager.clearFocus(force = true)
                }
            }
        }
        // Priority is a To-do field: a Simple list keeps it but never shows it, not even as the "! " of High.
        val rowTitle: (Task) -> String = if (simple) Task::text else ::taskTitle
        ProvideScreenGestures(listGestures) {
            if (list != null) {
                list(followId.takeUnless { adding }, Modifier.weight(1f).padding(start = space))
                return@ProvideScreenGestures
            }
            TaskPagedList(
                tasks = tasks,
                title = rowTitle,
                subtitle = { if (simple) null else dueLabel(it, calendar, locale) },
                page = page,
                onPageChange = { page = it },
                modifier = Modifier.weight(1f).padding(start = space),
                // Not while adding: the list resizes then, and must not jump to the last new task (see onAddingStart).
                followId = move?.task?.id ?: followId.takeUnless { adding },
                trailing = trailing,
                empty = {
                    val note = if (simple) "Nothing here yet." else "Nothing to do."
                    val prompt = if (simple) "Type above to add an item." else "Type above to add a task."
                    Text(note, style = EInkTheme.typography.body, color = EInkTheme.colors.content)
                    Text(prompt, style = EInkTheme.typography.body, color = EInkTheme.colors.divider)
                },
                header = header,
            ) { task ->
                TaskRow(
                    title = rowTitle(task),
                    subtitle = if (simple) null else dueLabel(task, calendar, locale),
                    checked = simple && task.isDone,
                    grey = if (simple) task.isDone else task.priority == TaskPriority.LOW,
                    struck = simple && task.isDone,
                    onToggle = { if (move != null) move.onDone() else onToggleDone(task) },
                    // Stays set during a move (see TaskRow), but does nothing then.
                    onLongPress = onTaskLongPress?.let { open -> { if (move == null) open(task) } },
                    underlined = task.id == move?.task?.id,
                    trailing = trailing(task),
                )
            }
        }
        if (move != null) {
            MoveControls(move, tasks)
        } else if (!adding && doneCount != null) {
            CompletedBar(doneCount, onOpenCompleted)
        } else if (!adding && bottomBar != null) {
            bottomBar()
        }
    }
}

/** One suggestion row: full width, at least a touch target high, its [label] in the value style. */
@Composable
private fun FieldSuggestionRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .noMotionClickable(role = Role.Button, onClick = onClick)
            .testTag(FIELD_SUGGESTION_TAG)
            .padding(horizontal = EInkTheme.sizes.Margin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = EInkTheme.typography.value, color = EInkTheme.colors.content)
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
 * A hardware Enter (or the number pad's) passes non-blank text to [onEnterKey] once, however long it is held, does
 * nothing on blank text, and never types a line break.
 * [hint] is the placeholder. [focus] focuses the field, and [onFocusChange] reports whether it has the focus (false when it leaves composition).
 */
@Composable
internal fun AddTaskRow(
    text: String,
    onTextChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onBlankDone: () -> Unit,
    onEnterKey: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    actionLabel: String,
    hint: String,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val submit = {
        if (text.isNotBlank()) onSubmit(text) else onBlankDone()
    }
    DisposableEffect(Unit) { onDispose { onFocusChange(false) } }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NoMotionTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .onFocusChanged { onFocusChange(it.isFocused) }
                .onPreviewKeyEvent { event ->
                    if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                    // A held Enter repeats its KeyDown; only the first one submits.
                    // Every Enter is consumed, so none types a line break.
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0 &&
                        text.isNotBlank()
                    ) {
                        onEnterKey(text)
                    }
                    true
                }
                .testTag(TASK_FIELD_TAG),
            placeholder = hint,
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

@Composable
private fun TaskTabs(selected: TaskFilter, onTabChange: (TaskFilter) -> Unit, modifier: Modifier = Modifier) {
    LabelTabs(
        labels = TASK_TABS.map { it.tabLabel() },
        selected = TASK_TABS.indexOf(selected),
        onSelect = { onTabChange(TASK_TABS[it]) },
        modifier = modifier,
    )
}

/**
 * A row of tabs with the given [labels], the one at index [selected] underlined; a tap on a tab calls [onSelect] with its
 * index. Each tab is a 48 dp target. The Tasks tabs, a Development project's and the Stats page's draw through this. The
 * gap between tabs narrows when they would not fit the width; where even a small gap does not fit, the tabs go on as
 * many lines as they need, so every tab stays whole.
 */
@Composable
internal fun LabelTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val gap = EInkTheme.spacing.L
    val leastGap = EInkTheme.spacing.S
    Layout(
        content = {
            labels.forEachIndexed { index, label -> LabelTab(label, isSelected = index == selected) { onSelect(index) } }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val tabs = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val places = tabPlaces(
            widths = tabs.map { it.width },
            maxWidth = constraints.maxWidth,
            gap = gap.roundToPx(),
            leastGap = leastGap.roundToPx(),
        )
        val lineHeight = tabs.maxOfOrNull { it.height } ?: 0
        val width = tabs.indices.maxOfOrNull { places[it].x + tabs[it].width } ?: 0
        val height = ((places.lastOrNull()?.line ?: -1) + 1) * lineHeight
        layout(constraints.constrainWidth(width), constraints.constrainHeight(height)) {
            tabs.forEachIndexed { index, tab -> tab.placeRelative(places[index].x, places[index].line * lineHeight) }
        }
    }
}

/** Where a tab goes: [x] pixels from the start of its [line]. */
internal data class TabPlace(val x: Int, val line: Int)

/**
 * The places of tabs [widths] wide within [maxWidth]: one line [gap] apart, or as far apart as the width leaves, down to
 * [leastGap]; when that does not fit either, lines of as many tabs as fit [gap] apart.
 */
internal fun tabPlaces(widths: List<Int>, maxWidth: Int, gap: Int, leastGap: Int): List<TabPlace> {
    val room = if (widths.size > 1) (maxWidth - widths.sum()) / (widths.size - 1) else gap
    val between = if (room >= leastGap) minOf(gap, room) else gap
    val places = mutableListOf<TabPlace>()
    var x = 0
    var line = 0
    widths.forEach { width ->
        if (x > 0 && x + width > maxWidth) {
            x = 0
            line++
        }
        places += TabPlace(x = x, line = line)
        x += width + between
    }
    return places
}

@Composable
private fun LabelTab(label: String, isSelected: Boolean, onSelect: () -> Unit) {
    val min = EInkTheme.sizes.MinTouchTarget
    Box(
        Modifier
            .sizeIn(minWidth = min, minHeight = min)
            .noMotionClickable(role = Role.Tab, onClick = onSelect)
            .semantics { this.selected = isSelected },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.width(IntrinsicSize.Max)) {
            Text(label, style = EInkTheme.typography.settingName, color = EInkTheme.colors.content)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(EInkTheme.sizes.FocusBorder)
                    .background(if (isSelected) EInkTheme.colors.content else Color.Transparent),
            )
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
            .padding(horizontal = EInkTheme.sizes.Margin),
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
            .padding(horizontal = EInkTheme.sizes.Margin)
            .height(EInkTheme.sizes.FocusBorder)
            .background(EInkTheme.colors.content),
    )
}
