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
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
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
 * system Back; Back on the Tasks list itself is left to the caller, and Close calls [onClose]. The
 * open-task long-press hook stays unset here (MVP-84 adds the menu).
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
    val scope = rememberCoroutineScope()
    BackHandler(enabled = showingCompleted) { showingCompleted = false }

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
            onAdd = { text ->
                scope.launchWrite { repository.add(text, if (tab == TaskFilter.TODAY) calendar.today else null) }
            },
            onToggleDone = { task -> scope.launchWrite { repository.setDone(task.id, true) } },
            onOpenCompleted = { showingCompleted = true },
            onClose = onClose,
            modifier = modifier,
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
