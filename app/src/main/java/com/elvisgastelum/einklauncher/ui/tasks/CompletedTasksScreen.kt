package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Test tag of the [CompletedTasksScreen] column. */
internal const val COMPLETED_SCREEN_TAG = "completedScreen"

/**
 * The done tasks, [tasks] newest first, as struck grey rows with a "Done ..." line. Tapping a row calls
 * [onRestore]; "Back" calls [onBack]. [onTaskLongPress] (the completed-task menu) and [footer] (auto clear
 * and Clear list) are hooks for MVP-85 and stay unused until then. Keep [onTaskLongPress] always null or
 * always set (see [TaskRow]).
 */
@Composable
internal fun CompletedTasksScreen(
    tasks: List<Task>,
    today: LocalDate,
    zone: ZoneId,
    locale: Locale,
    onRestore: (Task) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onTaskLongPress: ((Task) -> Unit)? = null,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val space = EInkTheme.spacing.M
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
            onPageChange = { page = it },
            modifier = Modifier.weight(1f).padding(start = space),
        ) { task ->
            TaskRow(
                title = taskTitle(task),
                subtitle = doneLabel(task.doneAt!!, today, zone, locale),
                checked = true,
                grey = true,
                struck = true,
                onToggle = { onRestore(task) },
                onLongPress = onTaskLongPress?.let { { it(task) } },
            )
        }
        footer()
    }
}
