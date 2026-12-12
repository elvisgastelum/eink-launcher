package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.gestures.GestureScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.ScreenGestures
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the [AllProjectsScreen] column. */
internal const val ALL_PROJECTS_SCREEN_TAG = "allProjectsScreen"

/**
 * All projects: the title "All projects ▾" (a button that calls [onTitleClick], no ⋯) with Close, and every open item
 * of [tasks] (already in the order of `TaskRules.allProjectsOpen` for [projects]) in pages. Each row shows the item and,
 * under it, the name of its project (nothing when its project is missing); a tap calls [onToggleDone] to mark it done.
 * There is no long-press menu and no add field. Right to left goes home through [onGoHome], as on the Tasks list. With
 * no items the note says "Nothing open." or, with no [projects], "No projects yet.".
 */
@Composable
internal fun AllProjectsScreen(
    tasks: List<Task>,
    projects: List<Project>,
    onToggleDone: (Task) -> Unit,
    onTitleClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onGoHome: () -> Unit = {},
) {
    val space = EInkTheme.sizes.Margin
    var page by rememberSaveable { mutableIntStateOf(0) }
    val names = projects.associate { it.id to it.name }
    val types = projects.associate { it.id to it.type }
    // Each item reads as in its own project: the "! " of High only for To-do items (and those whose project is missing).
    val rowTitle: (Task) -> String = { task ->
        if ((types[task.projectId] ?: ProjectType.TO_DO) == ProjectType.TO_DO) taskTitle(task) else task.text
    }
    Column(
        modifier
            .fillMaxSize()
            .testTag(ALL_PROJECTS_SCREEN_TAG)
            .padding(top = space, bottom = space),
    ) {
        TasksTitleRow(projectTitle(ALL_PROJECTS_NAME), "Close", onClose, onTitleClick = onTitleClick)
        ProvideScreenGestures(ScreenGestures(GestureScreen.Tasks, onGoHome = onGoHome, onFocusField = null)) {
            TaskPagedList(
                tasks = tasks,
                title = rowTitle,
                subtitle = { names[it.projectId] },
                page = page,
                onPageChange = { page = it },
                modifier = Modifier.weight(1f).padding(start = space),
                empty = {
                    val note = if (projects.isEmpty()) "No projects yet." else "Nothing open."
                    val prompt = if (projects.isEmpty()) "Tap the title to make one." else "Tap the title to switch projects."
                    Text(note, style = EInkTheme.typography.body, color = EInkTheme.colors.content)
                    Text(prompt, style = EInkTheme.typography.body, color = EInkTheme.colors.divider)
                },
            ) { task ->
                TaskRow(
                    title = rowTitle(task),
                    subtitle = names[task.projectId],
                    checked = false,
                    onToggle = { onToggleDone(task) },
                )
            }
        }
    }
}
