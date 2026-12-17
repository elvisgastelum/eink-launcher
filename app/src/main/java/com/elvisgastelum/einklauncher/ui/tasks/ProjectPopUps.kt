package com.elvisgastelum.einklauncher.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectRules
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import com.elvisgastelum.einklauncher.ui.components.HeavyLine
import com.elvisgastelum.einklauncher.ui.components.PopUpState
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** One row of the project pop-up: its [label], the open [count] after it (none when null) and what choosing it does. */
private class SwitcherRow(val label: String, val count: Int?, val selected: Boolean, val onChoose: () -> Unit)

/**
 * Shows the project pop-up (design 01, "PROJECT") in the shared framed pop-up: "All projects" with every open item, one
 * row per project of [projects] in their order with its open (not done) items among [tasks], and "+ New project". The
 * row of [currentId] (null for All projects) is underlined and selected. The rows sit in a slot that takes the height
 * left; they split into pages of as many rows as fit, the pop-up opens on the page that holds the current row, and
 * "More" (only when there is more than one page) shows the next page, wrapping to the first. Choosing a row closes the
 * pop-up first, then calls [onAll], [onProject] or [onNew]. Cancel, Back or a tap on the veil closes it without one.
 */
internal fun PopUpState.showProjectSwitcher(
    projects: List<Project>,
    tasks: List<Task>,
    currentId: Long?,
    onAll: () -> Unit,
    onProject: (Project) -> Unit,
    onNew: () -> Unit,
) {
    val rows = buildList {
        add(SwitcherRow(ALL_PROJECTS_NAME, TaskRules.allProjectsOpen(tasks, projects).size, currentId == null, onAll))
        ProjectRules.sorted(projects).forEach { project ->
            val open = tasks.count { it.projectId == project.id && !it.isDone }
            add(SwitcherRow(project.name, open, project.id == currentId) { onProject(project) })
        }
        add(SwitcherRow("+ New project", count = null, selected = false, onChoose = onNew))
    }
    show {
        ProjectSwitcher(rows, onChoose = { row -> dismiss(); row.onChoose() }, onCancel = ::dismiss)
    }
}

@Composable
private fun ColumnScope.ProjectSwitcher(rows: List<SwitcherRow>, onChoose: (SwitcherRow) -> Unit, onCancel: () -> Unit) {
    val rowHeight = EInkTheme.spacing.MenuRow
    val current = rows.indexOfFirst { it.selected }.coerceAtLeast(0)
    // How many rows the slot holds, known after its first measure; until then everything counts as one page.
    var perPage by remember { mutableIntStateOf(Int.MAX_VALUE) }
    // The page More chose; null until it is used, which keeps the page of the current row.
    var chosenPage by remember { mutableStateOf<Int?>(null) }
    val pageCount = pageCount(rows.size, perPage)
    Text(
        text = "Project".uppercase(),
        style = EInkTheme.typography.sectionHeader,
        color = EInkTheme.colors.content,
        modifier = Modifier.semantics { heading() }.padding(bottom = EInkTheme.spacing.XS),
    )
    BoxWithConstraints(Modifier.weight(1f, fill = false)) {
        val fit = ((maxHeight / rowHeight).toInt()).coerceAtLeast(1)
        SideEffect { perPage = fit }
        val shown = shownPage(chosenPage, current, fit, pageCount(rows.size, fit))
        Column {
            rows.drop(shown * fit).take(fit).forEach { row -> SwitcherRowView(row, rowHeight) { onChoose(row) } }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        if (pageCount > 1) {
            TextAction("More", onClick = {
                chosenPage = (shownPage(chosenPage, current, perPage, pageCount) + 1) % pageCount
            })
        }
        TextAction("Cancel", onClick = onCancel)
    }
}

/** How many pages [rows] rows make at [perPage] rows each; the task menu pages with it too. */
internal fun pageCount(rows: Int, perPage: Int): Int = ((rows + perPage - 1) / perPage).coerceAtLeast(1)

/** The page to show: the [chosen] one, else the page holding the [current] row, kept inside [pages]. */
private fun shownPage(chosen: Int?, current: Int, perPage: Int, pages: Int): Int =
    (chosen ?: (current / perPage)).coerceIn(0, pages - 1)

/** A row exactly [height] high: the name (appRow, one line), then its open count in grey; the current row is underlined. */
@Composable
private fun SwitcherRowView(row: SwitcherRow, height: Dp, onClick: () -> Unit) {
    val colors = EInkTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .noMotionClickable(role = Role.Button, onClick = onClick)
            .semantics { selected = row.selected },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.label,
            style = EInkTheme.typography.appRow,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Every row keeps room for the underline, so the current one does not shift the others.
            modifier = Modifier.weight(1f, fill = false).underline(if (row.selected) colors.content else null),
        )
        if (row.count != null) {
            Spacer(Modifier.width(EInkTheme.spacing.M))
            Text(text = row.count.toString(), style = EInkTheme.typography.value, color = colors.divider)
        }
    }
}

/** Leaves a gap and a [HeavyLine] bar below the text, drawing the bar in [color] (none when null), as the choice pop-up does. */
@Composable
private fun Modifier.underline(color: Color?): Modifier {
    val gap = EInkTheme.spacing.XS
    return drawBehind {
        if (color != null) {
            val bar = HeavyLine.toPx()
            drawRect(color, topLeft = Offset(0f, size.height - bar), size = Size(size.width, bar))
        }
    }.padding(bottom = gap + HeavyLine)
}

/**
 * Shows a project's ⋯ menu as the task menu sheet titled with the project's name: Rename ([onRename]), Change type,
 * the type's own [typeItems] (a Checklist's Set date, Groups and Reset) and Delete, in that order. Change type opens
 * the Type choice pop-up with the project's type underlined and calls [onType]
 * with the one picked. Delete asks first ([showDeleteProject], naming [itemCount] items) and calls [onDelete] only
 * after its Delete.
 */
internal fun PopUpState.showProjectMenu(
    project: Project,
    itemCount: Int,
    onRename: () -> Unit,
    onType: (ProjectType) -> Unit,
    onDelete: () -> Unit,
    typeItems: List<TaskMenuItem> = emptyList(),
) {
    showTaskMenu(
        title = project.name,
        items = listOf(
            TaskMenuItem("Rename", onRename),
            TaskMenuItem("Change type") { showProjectTypeChoice(project.type, onType) },
        ) + typeItems + TaskMenuItem("Delete") { showDeleteProject(project, itemCount, onDelete) },
    )
}

/** The Type choice pop-up: the six types in enum order with [current] underlined; [onType] gets the one chosen. */
internal fun PopUpState.showProjectTypeChoice(current: ProjectType, onType: (ProjectType) -> Unit) {
    val types = ProjectType.entries
    showChoice(
        title = "Type",
        options = types.map { it.label() },
        current = current.ordinal,
        onChoose = { onType(types[it]) },
    )
}

/** Asks before [project] and its [itemCount] items, open and done, are deleted from the phone; [onDelete] runs only after Delete. */
internal fun PopUpState.showDeleteProject(project: Project, itemCount: Int, onDelete: () -> Unit) = showConfirmation(
    question = "Delete this project?",
    message = when (itemCount) {
        0 -> "\"${project.name}\" is deleted from the phone. It holds no items."
        1 -> "\"${project.name}\" and its 1 item are deleted from the phone."
        else -> "\"${project.name}\" and its $itemCount items are deleted from the phone."
    },
    action = "Delete",
    onConfirm = onDelete,
)
