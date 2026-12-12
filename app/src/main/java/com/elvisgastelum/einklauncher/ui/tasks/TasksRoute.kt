package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import com.elvisgastelum.einklauncher.ui.components.LocalPopUps
import com.elvisgastelum.einklauncher.ui.gestures.GestureScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.ScreenGestures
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
 * Nothing but an empty box is drawn until the tab, the tasks, the calendar and the auto clear setting are loaded,
 * so there is no flash of the empty state, of the wrong tab or of the wrong auto clear box. The tab chosen during
 * this visit wins over the stored one (and is stored), and a value that is not a Tasks tab shows All. A task added on a tab is due on that tab's
 * last day: today on Today, the last day of the week (by the phone's week rule) on This week, and no date on All;
 * after Add the page that holds the new task is shown until the user taps a tab, a row or a menu, opens the
 * Completed page or starts another add. The Completed page is opened by the bar, on its first page, and closed by its
 * Back or the system Back; Back on the Tasks list itself is left to the caller, and Close calls [onClose]. A
 * right-to-left swipe on the list, the Completed page or the month page calls [onGoHome], home from anywhere; a
 * left-to-right swipe there is Android's Back, so it closes the Completed or month page and leaves the list to the
 * caller; on the list's first page a swipe down puts the cursor in the Add field (`resolveSwipe` holds these rules
 * for every screen).
 *
 * Long-pressing an open task opens its menu (screen C) in the shell's pop-up, so the route must sit inside a
 * PopUpHost. Edit puts the task's text in the field and Add reads Save; the text typed before comes back after
 * Save or Back. Move (C1) moves the task within its priority group among the tasks the tab shows, saving each
 * step, until Done, Back or a tap on a row. Set date (C2) and Priority (C4) open choice pop-ups, and Pick a date…
 * opens the month page (C3), which Back closes without a change. Delete asks first. An edit or month page whose
 * task was deleted, and a move whose task left the list, end by themselves; an edit of a task that was ticked or
 * left the tab still saves to it.
 *
 * Long-pressing a completed task opens its menu (screen F2): Restore, Edit and Delete (which asks first). Edit
 * opens the Tasks field with the task's text and returns to the Completed page, on the page it was on, after Save
 * or Back, unless the Completed page was opened and left again during the edit. At the bottom of the Completed
 * page the auto clear box turns auto clear on or off, the text next to it opens the delay pop-up (screen G, which
 * also turns it on), and Clear list asks before deleting every done task (screen F1). Ticking the box, or picking a
 * delay, clears at once the done tasks older than the delay; unticking deletes nothing. Auto clear also still runs when
 * the app starts and when Tasks opens.
 */
@Composable
fun TasksRoute(
    repository: TasksRepository,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onGoHome: () -> Unit = onClose,
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    LaunchedEffect(repository) { repository.runAutoClear() }
    val storedTab by repository.lastTab.collectAsState(initial = null)
    val allTasks by repository.tasks.collectAsState(initial = null)
    val currentCalendar by repository.calendars.collectAsState(initial = null)
    val currentAutoClear by repository.autoClear.collectAsState(initial = null)
    var chosenTab by rememberSaveable { mutableStateOf<String?>(null) }
    // Lives here, not in TasksScreen, so unsent text survives a visit to the Completed page.
    var fieldText by rememberSaveable { mutableStateOf("") }
    var showingCompleted by rememberSaveable { mutableStateOf(false) }
    // Lives here, not in CompletedTasksScreen, so an edit from the Completed page comes back to the same page.
    var completedPage by rememberSaveable { mutableIntStateOf(0) }
    // The task whose text is in the field, and the text the field held before the edit started.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    // The task just added, whose page the list keeps shown until the user does something else.
    var addedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var movingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var datePageFor by rememberSaveable { mutableStateOf<Long?>(null) }
    // True while the edit was started from the Completed page, which Save or Back then returns to.
    var editReturnsToCompleted by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val popUps = LocalPopUps.current
    fun endEdit() {
        fieldText = draft
        draft = ""
        editingId = null
        if (editReturnsToCompleted) {
            editReturnsToCompleted = false
            showingCompleted = true
        }
    }
    fun leaveCompleted() {
        showingCompleted = false
        // Leaving the Completed page by hand means an edit started there no longer returns to it.
        editReturnsToCompleted = false
    }
    fun startEdit(task: Task, fromCompleted: Boolean) {
        if (editingId == null) draft = fieldText
        editingId = task.id
        fieldText = task.text
        editReturnsToCompleted = fromCompleted
        if (fromCompleted) showingCompleted = false
    }
    // A later handler wins, so Back first closes a page, then ends a move, then cancels an edit.
    BackHandler(enabled = editingId != null) { endEdit() }
    BackHandler(enabled = movingId != null) { movingId = null }
    BackHandler(enabled = showingCompleted) { leaveCompleted() }
    BackHandler(enabled = datePageFor != null) { datePageFor = null }

    val stored = storedTab
    val all = allTasks
    val calendar = currentCalendar
    val autoClear = currentAutoClear
    if (stored == null || all == null || calendar == null || autoClear == null) {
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
    // Looked up among every open task, not only the tab's, so the check below can see a task the tab hides.
    val addedTask = addedId?.let { id -> all.firstOrNull { it.id == id && !it.isDone } }
    // Safety net, once per new task: if the tab does not show it (the date changed since Add), show All, as a tab
    // tap would, but keep following it so its page is shown there.
    LaunchedEffect(addedTask?.id) {
        val added = addedTask ?: return@LaunchedEffect
        val next = tabShowingNewTask(added, tab, calendar)
        if (next != tab) {
            chosenTab = next.storageId
            scope.launchWrite { repository.setLastTab(next) }
        }
    }
    val openMenu: (Task) -> Unit = { task ->
        addedId = null
        popUps.showTaskMenu(
            title = task.text,
            items = listOf(
                TaskMenuItem("Edit") { startEdit(task, fromCompleted = false) },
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
    val openCompletedMenu: (Task) -> Unit = { task ->
        addedId = null
        popUps.showTaskMenu(
            title = task.text,
            items = listOf(
                TaskMenuItem("Restore") { scope.launchWrite { repository.setDone(task.id, false) } },
                TaskMenuItem("Edit") { startEdit(task, fromCompleted = true) },
                TaskMenuItem("Delete") {
                    popUps.showDeleteTask(task) { scope.launchWrite { repository.delete(task.id) } }
                },
            ),
        )
    }
    // Completed and the due date page are Tasks' sub-pages: their gestures are the list's, without its Add field.
    ProvideScreenGestures(ScreenGestures(GestureScreen.TaskSubPage, onGoHome = onGoHome)) {
        if (showingCompleted) {
            CompletedTasksScreen(
                tasks = doneTasks,
                today = calendar.today,
                zone = zone,
                locale = locale,
                autoClear = autoClear,
                page = completedPage,
                onPageChange = { completedPage = it },
                onRestore = { task -> scope.launchWrite { repository.setDone(task.id, false) } },
                onTaskLongPress = openCompletedMenu,
                onAutoClearChange = { on -> scope.launchWrite { repository.setAutoClearEnabled(on) } },
                onChooseAutoClearDelay = {
                    popUps.showAutoClearDelayChoice(autoClear.delay) { delay ->
                        scope.launchWrite { repository.setAutoClearDelay(delay) }
                    }
                },
                onClearList = {
                    popUps.showClearList(doneTasks.size) { scope.launchWrite { repository.clearDone() } }
                },
                onBack = { leaveCompleted() },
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
                    addedId = null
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
                        scope.launchWrite { repository.add(text, calendar.lastDueDate(tab))?.let { addedId = it } }
                        fieldText = ""
                    }
                },
                onToggleDone = { task ->
                    addedId = null
                    scope.launchWrite { repository.setDone(task.id, true) }
                },
                onOpenCompleted = {
                    addedId = null
                    completedPage = 0
                    showingCompleted = true
                },
                onClose = onClose,
                modifier = modifier,
                onGoHome = onGoHome,
                onTaskLongPress = openMenu,
                editingId = editingId,
                followId = addedId,
                // Starting another add stops keeping the last new task in view.
                onAddingStart = { addedId = null },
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
}

/**
 * Launches a repository [write] that survives the screen leaving composition. It starts at once, even on a
 * scope that is already cancelled, and runs under [NonCancellable]: DataStore runs an edit's transform in the
 * caller's context, so a plain launch that is queued or not yet dispatched when the route closes (Close, Back,
 * Home) would be cancelled and a ticked task would come back open.
 */
internal fun CoroutineScope.launchWrite(write: suspend () -> Unit): Job =
    launch(start = CoroutineStart.UNDISPATCHED) { withContext(NonCancellable) { write() } }

/** The tab to show a task just added on [tab]: that tab when it shows the task, otherwise All, which shows every open task. */
internal fun tabShowingNewTask(task: Task, tab: TaskFilter, calendar: TaskCalendar): TaskFilter =
    if (calendar.matches(task, tab)) tab else TaskFilter.ALL
