package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import com.elvisgastelum.einklauncher.ui.components.LocalPopUps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.Locale

/**
 * Connects the Tasks screen and the Completed page to [repository]. Auto clear runs each time Tasks opens.
 * Nothing but an empty box is drawn until the tab, the tasks and the calendar are loaded, so there is no
 * flash of the empty state or of the wrong tab. The tab chosen during this visit wins over the stored one
 * (and is stored), and a value that is not a Tasks tab shows All. A task added on Today gets today's date;
 * on All and This week it gets none. The Completed page is opened by the bar and closed by its Back or the
 * system Back; Back on the Tasks list itself is left to the caller, and Close calls [onClose].
 *
 * Long-pressing an open task opens its menu (screen C) in the shell's pop-up, so the route must sit inside a
 * PopUpHost. Edit puts the task's text in the field and Add reads Save; the text typed before comes back after
 * Save or Back. Move (C1) moves the task within its priority group among the tasks the tab shows, saving each
 * step, until Done, Back or a tap on a row. Set date (C2) and Priority (C4) open choice pop-ups, and Pick a date…
 * opens the month page (C3), which Back closes without a change. Delete asks first. An edit or month page whose
 * task was deleted, and a move whose task left the list, end by themselves; an edit of a task that was ticked or
 * left the tab still saves to it.
 */
@Composable
fun TasksRoute(
    repository: TasksRepository,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    LaunchedEffect(repository) { repository.runAutoClear() }
    val storedTab by repository.lastTab.collectAsState(initial = null)
    val allTasks by repository.tasks.collectAsState(initial = null)
    val currentCalendar by repository.calendars.collectAsState(initial = null)
    var chosenTab by rememberSaveable { mutableStateOf<String?>(null) }
    // Lives here, not in TasksScreen, so unsent text survives a visit to the Completed page.
    var fieldText by rememberSaveable { mutableStateOf("") }
    var showingCompleted by rememberSaveable { mutableStateOf(false) }
    // The task whose text is in the field, and the text the field held before the edit started.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    var movingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var datePageFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    val popUps = LocalPopUps.current
    fun endEdit() {
        fieldText = draft
        draft = ""
        editingId = null
    }
    // A later handler wins, so Back first closes a page, then ends a move, then cancels an edit.
    BackHandler(enabled = editingId != null) { endEdit() }
    BackHandler(enabled = movingId != null) { movingId = null }
    BackHandler(enabled = showingCompleted) { showingCompleted = false }
    BackHandler(enabled = datePageFor != null) { datePageFor = null }

    val stored = storedTab
    val all = allTasks
    val calendar = currentCalendar
    if (stored == null || all == null || calendar == null) {
        Box(modifier.fillMaxSize())
        return
    }
    val tab = (chosenTab?.let(TaskFilter::fromStorageId) ?: stored).takeIf { it in TASK_TABS } ?: TaskFilter.ALL
    val doneTasks = remember(all) { TaskRules.sortedDone(all) }
    val doneCount = remember(all) { all.count { it.isDone } }
    val openTasks = remember(all, tab, calendar) { calendar.openTasks(all, tab) }
    val movingTask = movingId?.let { id -> openTasks.firstOrNull { it.id == id } }
    val datePageTask = datePageFor?.let { id -> all.firstOrNull { it.id == id } }
    val editingGone = editingId != null && all.none { it.id == editingId }
    val movingGone = movingId != null && movingTask == null
    val datePageGone = datePageFor != null && datePageTask == null
    LaunchedEffect(editingGone, movingGone, datePageGone) {
        if (editingGone) endEdit()
        if (movingGone) movingId = null
        if (datePageGone) datePageFor = null
    }
    val openMenu: (Task) -> Unit = { task ->
        popUps.showTaskMenu(
            title = task.text,
            items = listOf(
                TaskMenuItem("Edit") {
                    if (editingId == null) draft = fieldText
                    editingId = task.id
                    fieldText = task.text
                },
                TaskMenuItem("Move") { movingId = task.id },
                TaskMenuItem("Set date") {
                    popUps.showDueDateChoice(
                        task = task,
                        today = calendar.today,
                        onDate = { date -> scope.launchWrite { repository.setDueDate(task.id, date) } },
                        onPick = { datePageFor = task.id },
                    )
                },
                TaskMenuItem("Priority") {
                    popUps.showPriorityChoice(task) { priority ->
                        scope.launchWrite { repository.setPriority(task.id, priority) }
                    }
                },
                TaskMenuItem("Delete") {
                    popUps.showDeleteTask(task) { scope.launchWrite { repository.delete(task.id) } }
                },
            ),
        )
    }
    if (showingCompleted) {
        CompletedTasksScreen(
            tasks = doneTasks,
            today = calendar.today,
            zone = zone,
            locale = locale,
            onRestore = { task -> scope.launchWrite { repository.setDone(task.id, false) } },
            onBack = { showingCompleted = false },
            modifier = modifier,
        )
    } else if (datePageTask != null) {
        TaskDatePage(
            initial = datePageTask.dueDate ?: calendar.today,
            today = calendar.today,
            locale = locale,
            onSet = { date ->
                datePageFor = null
                scope.launchWrite { repository.setDueDate(datePageTask.id, date) }
            },
            onClear = {
                datePageFor = null
                scope.launchWrite { repository.setDueDate(datePageTask.id, null) }
            },
            onBack = { datePageFor = null },
            modifier = modifier,
        )
    } else {
        TasksScreen(
            tab = tab,
            onTabChange = { next ->
                chosenTab = next.storageId
                scope.launchWrite { repository.setLastTab(next) }
            },
            text = fieldText,
            onTextChange = { fieldText = it },
            tasks = openTasks,
            doneCount = doneCount,
            calendar = calendar,
            locale = locale,
            onSubmit = { text ->
                val id = editingId
                if (id != null) {
                    scope.launchWrite { repository.setText(id, text) }
                    endEdit()
                } else {
                    scope.launchWrite { repository.add(text, if (tab == TaskFilter.TODAY) calendar.today else null) }
                    fieldText = ""
                }
            },
            onToggleDone = { task -> scope.launchWrite { repository.setDone(task.id, true) } },
            onOpenCompleted = { showingCompleted = true },
            onClose = onClose,
            modifier = modifier,
            onTaskLongPress = openMenu,
            editingId = editingId,
            move = movingTask?.let { task ->
                TaskMove(
                    task = task,
                    onUp = { scope.launchWrite { repository.moveUp(task.id, tab) } },
                    onDown = { scope.launchWrite { repository.moveDown(task.id, tab) } },
                    onDone = { movingId = null },
                )
            },
        )
    }
}

/**
 * Launches a repository [write] that survives the screen leaving composition. It starts at once, even on a
 * scope that is already cancelled, and runs under [NonCancellable]: DataStore runs an edit's transform in the
 * caller's context, so a plain launch that is queued or not yet dispatched when the route closes (Close, Back,
 * Home) would be cancelled and a ticked task would come back open.
 */
internal fun CoroutineScope.launchWrite(write: suspend () -> Unit): Job =
    launch(start = CoroutineStart.UNDISPATCHED) { withContext(NonCancellable) { write() } }
