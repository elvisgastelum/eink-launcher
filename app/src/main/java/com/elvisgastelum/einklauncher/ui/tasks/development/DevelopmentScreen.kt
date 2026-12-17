package com.elvisgastelum.einklauncher.ui.tasks.development

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.EffortRules
import com.elvisgastelum.einklauncher.domain.tasks.EffortStats
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.StateChange
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TimerRules
import com.elvisgastelum.einklauncher.ui.components.LocalPopUps
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.tasks.TaskMenuItem
import com.elvisgastelum.einklauncher.ui.tasks.TasksScreen
import com.elvisgastelum.einklauncher.ui.tasks.dueLabel
import com.elvisgastelum.einklauncher.ui.tasks.launchWrite
import com.elvisgastelum.einklauncher.ui.tasks.showTaskMenu
import com.elvisgastelum.einklauncher.ui.tasks.taskTitle
import com.elvisgastelum.einklauncher.ui.tasks.timer.rememberMinuteReading
import com.elvisgastelum.einklauncher.ui.tasks.timer.runningSinceText
import com.elvisgastelum.einklauncher.ui.tasks.timer.spentTag
import com.elvisgastelum.einklauncher.ui.tasks.timer.spentText
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * A Development project (design page 02): the Tasks screen with its title, ⋯ and add field, showing the project's
 * [tasks] in the sections In progress, In review, To do and Done, priority order in each, then "Backlog · n ›". While
 * [backlogOpen] it is the Backlog page instead: "Backlog" with Back (which, as the system Back the caller handles, calls
 * [onBacklogOpenChange] with false), the Backlog tasks by epic, and a field that adds to the Backlog.
 *
 * Epics (MVP-131): the list has the tabs All, Epics, Today and This week ([DevelopmentTab], not stored). Today and This
 * week show the open tasks due by then, and Add there gives the new task that day. Epics lists the [project]'s epics; a tap
 * on one opens its page, whose "Backlog · n ›" opens the Backlog page with only its tasks, where Add puts a task in it.
 * [epicPages] holds the tab, the open epic and the New epic or Edit epic page. The task menu's "Epic…" sets or clears the
 * task's epic. An edit started on an epic's page shows the All list with the field until it ends.
 *
 * Tapping a box moves its task one state forward (Done stays Done) and long-pressing it picks any state in the "Move
 * to" pop-up; each change is one write through [repository]. Tapping a task's text opens its page
 * ([DevelopmentTaskPage], while [taskPageId] is that task's id; [onTaskPageChange] sets it, null closes it, and the page
 * closes by itself when its task is deleted): its state boxes set the state like the box does, its chips set the planned
 * effort, and its due date and priority values call [onPickDueDate] and [onPickPriority]. Long-pressing the text opens
 * the task menu: "Move to…" (the same pop-up), "Effort…" (a pop-up of the planned effort; choosing the current one clears
 * it), "Epic…", then the caller's [menuItems]. After a change the Undo bar, on the list or on the page it was made on, names the
 * task and its new state; Undo puts back what the task held. The bar stays until the next action: another change, Add
 * or Save, starting to type, a menu, the title, ⋯, or opening or leaving the Backlog page or a task page (by Back or the
 * system Back). Every action also calls [onAction], so the caller stops keeping a new task in view, as a tap on a To-do
 * task does.
 *
 * Time spent (MVP-129): the task menu starts with "Start task", or "Pause" for the running task; the task page has
 * the total with Start task or Pause, −5, +5 and Set…, which opens the Time spent page ([TimeSpentPage]); the running
 * task's row shows its minutes as a black tag. The minutes are worked out at [repository]'s clock, read again once a minute
 * with the clock in [zone] ([rememberMinuteReading]). These writes bring no Undo bar.
 *
 * Add and Save pass the field's text to [onSubmit] with the state a new task gets: To do on the list, Backlog on the
 * Backlog page. The caller owns the field ([text], [editingId]), the task to keep in view ([followId]) and the writes of
 * the field, as for the other types.
 */
@Composable
internal fun DevelopmentScreen(
    repository: TasksRepository,
    project: Project,
    tasks: List<Task>,
    epicPages: EpicPagesState,
    backlogOpen: Boolean,
    onBacklogOpenChange: (Boolean) -> Unit,
    taskPageId: Long?,
    onTaskPageChange: (Long?) -> Unit,
    onPickDueDate: (Task) -> Unit,
    onPickPriority: (Task) -> Unit,
    calendar: TaskCalendar,
    locale: Locale,
    zone: ZoneId,
    text: String,
    onTextChange: (String) -> Unit,
    onSubmit: (text: String, state: DevelopmentState, dueDate: LocalDate?, epicId: Long?) -> Unit,
    editingId: Long?,
    onEndEdit: () -> Unit,
    followId: Long?,
    onAddingStart: () -> Unit,
    menuItems: (Task) -> List<TaskMenuItem>,
    onAction: () -> Unit,
    title: String,
    onTitleClick: (() -> Unit)?,
    onMenu: (() -> Unit)?,
    onClose: () -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val popUps = LocalPopUps.current
    var undo by rememberSaveable(stateSaver = StateChangeSaver) { mutableStateOf<StateChange?>(null) }
    // Counts actions, so a change whose write ends after the next action never brings its Undo back.
    var actions by remember { mutableIntStateOf(0) }
    // The state changes still being written, by task id and state.
    val writing = remember { mutableSetOf<Pair<Long, DevelopmentState>>() }
    // The tasks whose Undo is still being written: a box tap on one waits for it, so the task never jumps two states.
    val undoing = remember { mutableSetOf<Long>() }
    // The page the Undo belongs to: leaving or opening the Backlog or a task page by any way (the system Back included)
    // ends it. Saved, so a configuration change keeps it.
    val pageKey = "$backlogOpen/$taskPageId/${epicPages.tab}/${epicPages.openId}"
    var undoPage by rememberSaveable { mutableStateOf(pageKey) }
    val pageLeft = undoPage != pageKey
    LaunchedEffect(pageLeft) {
        if (pageLeft) {
            undoPage = pageKey
            undo = null
            // Leaving the page is an action, so a change still being written there brings no Undo to the other page.
            actions++
        }
    }
    val undoTask = undo?.takeUnless { pageLeft }?.let { change -> tasks.firstOrNull { it.id == change.taskId } }
    // A task deleted meanwhile takes its Undo with it.
    val undoGone = undo != null && !pageLeft && undoTask == null
    LaunchedEffect(undoGone) { if (undoGone) undo = null }

    // Every action ends the Undo bar's time first.
    fun act() {
        undo = null
        actions++
        onAction()
    }
    fun move(task: Task, state: DevelopmentState) {
        val target = task.id to state
        // A second tap before the list shows the first one's result (a double tap) is the same change: not an action.
        // It is the same change while it is being written, and after, while its Undo is up and the list not updated yet.
        val shownUndo = undo?.let { it.taskId == task.id && it.to == state } == true
        if (DevelopmentStateRules.stateOf(task) == state || target in writing || shownUndo || task.id in undoing) return
        act()
        val at = actions
        writing += target
        scope.launchWrite {
            try {
                repository.setState(task.id, state)?.let { if (actions == at) undo = it }
            } finally {
                writing -= target
            }
        }
    }
    val pickState: (Task) -> Unit = { task ->
        act()
        val states = DevelopmentState.entries
        popUps.showChoice(
            title = MOVE_TO_TITLE,
            options = states.map { it.label() },
            current = DevelopmentStateRules.stateOf(task).ordinal,
            onChoose = { move(task, states[it]) },
        )
    }
    val pickEffort: (Task) -> Unit = { task ->
        act()
        val scale = EffortRules.SCALE
        popUps.showChoice(
            title = EFFORT_TITLE,
            options = scale.map(::effortLabel),
            current = scale.indexOf(task.effort).takeIf { it >= 0 },
            onChoose = { index ->
                val points = scale[index]
                scope.launchWrite { repository.setEffort(task.id, if (task.effort == points) null else points) }
            },
        )
    }
    // Epics (MVP-131): New epic… opens the editor, whose epic the task then joins.
    val epics = project.epics
    val pickEpic: (Task) -> Unit = { task ->
        act()
        popUps.showEpicChoice(
            epics = epics,
            current = EpicRules.epicOf(task, epics),
            onEpic = { epic -> scope.launchWrite { repository.setEpic(taskId = task.id, epicId = epic?.id) } },
            onNew = { epicPages.openNew(taskId = task.id) },
        )
    }
    // Time spent (MVP-129): the minutes shown are worked out at this reading, which changes once a minute.
    val reading = rememberMinuteReading(repository::now, zone)
    val now = reading.time.toInstant()
    fun startOrPause(task: Task) {
        val running = TimerRules.isRunning(task)
        scope.launchWrite { if (running) repository.pauseTimer(task.id) else repository.startTimer(task.id) }
    }
    // Set…: the Time spent page of the open task page, and the minutes typed there.
    var minutesPageOpen by rememberSaveable(taskPageId) { mutableStateOf(false) }
    var minutesText by rememberSaveable { mutableStateOf("") }
    val openMenu: (Task) -> Unit = { task ->
        act()
        popUps.showTaskMenu(
            task.text,
            listOf(
                TaskMenuItem(if (TimerRules.isRunning(task)) PAUSE_TASK else START_TASK) { startOrPause(task) },
                TaskMenuItem("$MOVE_TO_TITLE…") { pickState(task) },
                TaskMenuItem("$EFFORT_TITLE…") { pickEffort(task) },
                TaskMenuItem("$EPIC_TITLE…", value = EpicRules.epicOf(task, epics)?.name) { pickEpic(task) },
            ) + menuItems(task),
        )
    }
    val undoBar: (@Composable () -> Unit)? = undo?.let { change ->
        undoTask?.let { task ->
            {
                UndoBar(undoLabel(task.text, change.to)) {
                    act()
                    undoing += change.taskId
                    scope.launchWrite {
                        try {
                            repository.undoState(change)
                        } finally {
                            undoing -= change.taskId
                        }
                    }
                }
            }
        }
    }
    // A Done row shows no due line: it is done.
    val subtitle: (Task) -> String? = {
        if (DevelopmentStateRules.stateOf(it) == DevelopmentState.DONE) null else dueLabel(it, calendar, locale)
    }
    // The running task's row shows its minutes (MVP-129).
    val timerTag: (Task) -> String? = { if (TimerRules.isRunning(it)) spentTag(TimerRules.minutes(it, now)) else null }
    val openEpic = epicPages.openId?.let { id -> epics.firstOrNull { it.id == id } }
    // A deleted epic closes its page.
    val epicGone = epicPages.openId != null && openEpic == null
    LaunchedEffect(epicGone) { if (epicGone) epicPages.closeEpic() }
    // An edit needs the add field, which the Epics tab and an epic's page do not have: the All list shows until it ends.
    val epicsShown = epicPages.tab == DevelopmentTab.EPICS && editingId == null
    val tab = if (epicPages.tab == DevelopmentTab.EPICS && !epicsShown) DevelopmentTab.ALL else epicPages.tab
    // The project's learned rate, worked out again only when the tasks or the project change.
    val rate = remember(tasks, project.id) { EffortStats.rate(tasks, project.id) }
    val epicTasks = remember(tasks, epics, openEpic) {
        if (openEpic == null) tasks else tasks.filter { EpicRules.epicOf(it, epics) == openEpic }
    }
    val entries = remember(tasks, epics, calendar, locale, backlogOpen, now, tab, openEpic, epicsShown) {
        when {
            // From an epic's page, only that epic's.
            backlogOpen -> backlogEntries(
                tasks = epicTasks,
                title = ::taskTitle,
                subtitle = subtitle,
                timerTag = timerTag,
                epics = epics,
            )
            epicsShown && openEpic != null -> epicPageEntries(
                epic = openEpic,
                tasks = epicTasks,
                totals = EpicRules.totals(epicTasks, rate, now),
                title = ::taskTitle,
                subtitle = subtitle,
                timerTag = timerTag,
            )
            epicsShown -> epicListEntries(epics, tasks, rate, now)
            else -> listEntries(
                tasks = tab.filter?.takeIf { it != TaskFilter.ALL }
                    ?.let { filter -> tasks.filter { calendar.matches(it, filter) } } ?: tasks,
                title = ::taskTitle,
                subtitle = subtitle,
                timerTag = timerTag,
                backlogCount = DevelopmentStateRules.section(tasks, DevelopmentState.BACKLOG).size,
            )
        }
    }
    val pageTask = taskPageId?.let { id -> tasks.firstOrNull { it.id == id } }
    // A deleted task closes its page.
    val pageGone = taskPageId != null && pageTask == null
    LaunchedEffect(pageGone) { if (pageGone) onTaskPageChange(null) }
    val newState = if (backlogOpen) DevelopmentState.BACKLOG else DevelopmentState.TO_DO
    // Back on an epic's page leaves it, after what opened over it has closed.
    BackHandler(enabled = openEpic != null && !backlogOpen && taskPageId == null && editingId == null) {
        act()
        epicPages.closeEpic()
    }
    BackHandler(enabled = epicPages.editor != EpicEditor.NONE) { epicPages.closeEditor() }
    if (epicPages.editor != EpicEditor.NONE) {
        EpicEditorPage(
            state = epicPages,
            onSubmit = {
                val name = epicPages.name
                val goal = epicPages.goal
                val edited = epicPages.editedEpicId
                val joining = epicPages.joiningTaskId
                val editor = epicPages.editor
                // The first tap closes the editor, so a second one before the page is drawn again finds it closed.
                epicPages.closeEditor()
                when (editor) {
                    EpicEditor.NONE -> Unit
                    EpicEditor.NEW -> scope.launchWrite {
                        repository.createEpic(projectId = project.id, name = name, goal = goal, taskId = joining)
                            ?.let(epicPages::showCreated)
                    }
                    EpicEditor.EDIT -> if (edited != null) {
                        scope.launchWrite { repository.editEpic(projectId = project.id, id = edited, name = name, goal = goal) }
                    }
                }
            },
            onBack = epicPages::closeEditor,
            modifier = modifier,
        )
        return
    }
    // Composed after the caller's Back handlers, so Back closes the Time spent page first.
    BackHandler(enabled = pageTask != null && minutesPageOpen) { minutesPageOpen = false }
    if (pageTask != null && minutesPageOpen) {
        TimeSpentPage(
            task = pageTask,
            text = minutesText,
            onTextChange = { minutesText = it },
            onSave = { minutes ->
                act()
                minutesPageOpen = false
                if (minutes != null) scope.launchWrite { repository.setMinutes(pageTask.id, minutes) }
            },
            onBack = {
                act()
                minutesPageOpen = false
            },
            modifier = modifier,
        )
        return
    }
    if (pageTask != null) {
        val running = TimerRules.isRunning(pageTask)
        val minutes = TimerRules.minutes(pageTask, now)
        DevelopmentTaskPage(
            task = pageTask,
            projectName = project.name,
            epicName = EpicRules.epicOf(pageTask, epics)?.name,
            calendar = calendar,
            locale = locale,
            onSetState = { state -> move(pageTask, state) },
            onSetEffort = { points ->
                act()
                scope.launchWrite { repository.setEffort(pageTask.id, points) }
            },
            onPickDueDate = {
                act()
                onPickDueDate(pageTask)
            },
            onPickPriority = {
                act()
                onPickPriority(pageTask)
            },
            timer = TaskPageTimer(
                spent = spentText(minutes),
                runningSince = TimerRules.runStart(pageTask, now)?.let { started ->
                    runningSinceText(
                        startedAt = started,
                        zone = zone,
                        use24Hour = reading.systemIs24Hour,
                        locale = locale,
                    )
                },
                running = running,
                spentEffort = EffortStats.spentEffort(minutes, rate)?.let(::spentEffortLabel),
            ),
            onStartOrPause = {
                act()
                startOrPause(pageTask)
            },
            onAddMinutes = { minutes ->
                act()
                scope.launchWrite { repository.addMinutes(pageTask.id, minutes) }
            },
            onSetMinutes = {
                act()
                minutesText = TimerRules.minutes(pageTask, now).toString()
                minutesPageOpen = true
            },
            onBack = {
                act()
                onTaskPageChange(null)
            },
            bottomBar = undoBar,
            modifier = modifier,
        )
        return
    }
    val list: @Composable (Long?, Modifier) -> Unit = { follow, listModifier ->
        DevelopmentPagedList(
            entries = entries,
            followId = follow,
            onTap = { task, item -> move(task, item.state.next()) },
            onPick = pickState,
            onOpen = openMenu,
            onOpenPage = { task ->
                act()
                onTaskPageChange(task.id)
            },
            onOpenBacklog = {
                act()
                // Only an epic's page opens that epic's Backlog; the list, also while it shows for an edit, opens the whole one.
                if (!epicsShown) epicPages.showTab(tab)
                onBacklogOpenChange(true)
            },
            modifier = listModifier,
            followEpicId = epicPages.shownId,
            onOpenEpic = { epic ->
                act()
                epicPages.openEpic(epic.id)
            },
            onNewEpic = {
                act()
                epicPages.openNew()
            },
        )
    }
    val tabs: @Composable () -> Unit = {
        DevelopmentTabs(tab) { next ->
            act()
            // The Epics tab has no field to edit in.
            if (next == DevelopmentTab.EPICS && editingId != null) onEndEdit()
            epicPages.showTab(next)
        }
    }
    val switchProject: (() -> Unit)? = onTitleClick?.let { click ->
        {
            act()
            click()
        }
    }
    val projectMenu: (() -> Unit)? = onMenu?.let { menu ->
        {
            act()
            menu()
        }
    }
    // The Epics tab and an epic's page (MVP-131); each epic's page starts on its first page.
    if (epicsShown && !backlogOpen) {
        key(openEpic?.id) {
            EpicsScreen(
                title = openEpic?.name ?: title,
                actionLabel = if (openEpic != null) "Back" else "Close",
                onAction = if (openEpic != null) {
                    {
                        act()
                        epicPages.closeEpic()
                    }
                } else {
                    onClose
                },
                onMenu = openEpic?.let { epic ->
                    {
                        act()
                        popUps.showEpicMenu(
                            epic = epic,
                            taskCount = epicTasks.size,
                            onEdit = { epicPages.openEdit(epic) },
                            onDelete = {
                                epicPages.closeEpic()
                                scope.launchWrite { repository.deleteEpic(projectId = project.id, id = epic.id) }
                            },
                        )
                    }
                } ?: projectMenu,
                modifier = modifier,
                crumb = project.name.takeIf { openEpic != null },
                onTitleClick = switchProject.takeIf { openEpic == null },
                menuDescription = if (openEpic != null) "Epic menu" else "Project menu",
                tabs = tabs.takeIf { openEpic == null },
                bottomBar = undoBar,
                list = { list(followId, Modifier.weight(1f).padding(start = EInkTheme.sizes.Margin)) },
            )
        }
        return
    }
    // The list, each of its tabs and the Backlog page each start on their first page with a fresh field focus.
    key(backlogOpen, tab) {
        TasksScreen(
            tab = null,
            onTabChange = {},
            text = text,
            onTextChange = onTextChange,
            tasks = emptyList(),
            doneCount = null,
            calendar = calendar,
            locale = locale,
            onSubmit = {
                act()
                val dueDate = if (backlogOpen) null else tab.filter?.let(calendar::lastDueDate)
                onSubmit(it, newState, dueDate, openEpic?.id?.takeIf { backlogOpen })
            },
            onToggleDone = {},
            onOpenCompleted = {},
            onClose = if (backlogOpen) {
                {
                    act()
                    onBacklogOpenChange(false)
                }
            } else {
                onClose
            },
            modifier = modifier,
            onGoHome = onGoHome,
            editingId = editingId,
            followId = followId,
            onAddingStart = {
                act()
                onAddingStart()
            },
            title = if (backlogOpen) "Backlog" else title,
            onTitleClick = switchProject.takeUnless { backlogOpen },
            onMenu = projectMenu.takeUnless { backlogOpen },
            hint = if (backlogOpen) "Add to Backlog" else "Add to ${project.name}",
            list = list,
            tabs = tabs.takeUnless { backlogOpen },
            bottomBar = undoBar,
            closeLabel = if (backlogOpen) "Back" else "Close",
        )
    }
}

/** The Undo bar: what changed ([label], on one line) and the Undo action. */
@Composable
internal fun UndoBar(label: String, onUndo: () -> Unit) {
    val space = EInkTheme.sizes.Margin
    Row(
        Modifier
            .fillMaxWidth()
            .testTag(UNDO_BAR_TAG)
            .padding(start = space, end = space, top = EInkTheme.spacing.S),
        horizontalArrangement = Arrangement.spacedBy(EInkTheme.spacing.S),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = EInkTheme.typography.value,
            color = EInkTheme.colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextAction("Undo", onClick = onUndo, style = TextActionStyle.Main)
    }
}

/**
 * Keeps a pending Undo across a configuration change: the task, what it held, its new state, as stored ids, and
 * whether the move stopped its minutes (MVP-129).
 */
private val StateChangeSaver = Saver<StateChange?, List<Any?>>(
    save = { change ->
        change?.let {
            listOf(
                it.taskId,
                it.fromState?.storageId,
                it.fromDoneAt?.toString(),
                it.to.storageId,
                it.stoppedTimer,
            )
        }
    },
    restore = { saved ->
        val to = DevelopmentState.fromStorageId(saved[3] as? String)
        val id = saved[0] as? Long
        if (to == null || id == null) {
            null
        } else {
            StateChange(
                taskId = id,
                fromState = DevelopmentState.fromStorageId(saved[1] as? String),
                fromDoneAt = (saved[2] as? String)?.let(Instant::parse),
                to = to,
                stoppedTimer = saved.getOrNull(4) == true,
            )
        }
    },
)
