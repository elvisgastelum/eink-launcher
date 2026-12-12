package com.elvisgastelum.einklauncher.ui.tasks.checklist

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.checklist.ChecklistRules
import com.elvisgastelum.einklauncher.ui.components.MAX_POP_UP_CHOICES
import com.elvisgastelum.einklauncher.ui.components.PopUpState
import com.elvisgastelum.einklauncher.ui.tasks.TaskMenuItem
import com.elvisgastelum.einklauncher.ui.tasks.showConfirmation
import com.elvisgastelum.einklauncher.ui.tasks.showDateChoice
import java.time.LocalDate

/**
 * A Checklist's own items of its ⋯ menu, which go between Change type and Delete: "Set date" opens the Date choice
 * pop-up for [project]'s one date, counted from [today] ([onDate] gets the date, null for No date; Pick a date… calls
 * [onPickDate] for the month page); "Groups" opens [showGroupChoice] ([onUseGroup], [onNewGroup]), or the New group
 * page at once while the project has no group; "Reset" asks first ([showReset]) and then calls [onReset].
 */
internal fun PopUpState.checklistMenuItems(
    project: Project,
    today: LocalDate,
    onDate: (LocalDate?) -> Unit,
    onPickDate: () -> Unit,
    onUseGroup: (String) -> Unit,
    onNewGroup: () -> Unit,
    onReset: () -> Unit,
): List<TaskMenuItem> = listOf(
    TaskMenuItem("Set date") { showDateChoice("Date", project.date, today, onDate, onPickDate) },
    TaskMenuItem("Groups") {
        if (project.groups.isEmpty()) onNewGroup() else showGroupChoice(project, onUseGroup, onNewGroup)
    },
    TaskMenuItem("Reset") { showReset(project, onReset) },
)

/** One option of the Groups pop-up. */
internal sealed class GroupChoice(val label: String) {
    class Group(val name: String) : GroupChoice(name)

    data object More : GroupChoice("More")

    data object New : GroupChoice("New group…")
}

/** How many groups a page of the Groups pop-up shows when they do not all fit beside New group…; More shows the rest. */
internal const val GROUPS_PER_PAGE = MAX_POP_UP_CHOICES - 2

/** How many pages the Groups pop-up has for [groups]. */
internal fun groupPageCount(groups: List<String>): Int =
    if (groups.size < MAX_POP_UP_CHOICES) 1 else (groups.size + GROUPS_PER_PAGE - 1) / GROUPS_PER_PAGE

/** The page of the Groups pop-up that lists [name]; the first page when [groups] does not list it. */
internal fun groupPageOf(groups: List<String>, name: String?): Int =
    if (groupPageCount(groups) == 1) 0 else groups.indexOf(name).coerceAtLeast(0) / GROUPS_PER_PAGE

/**
 * The options of [page] of the Groups pop-up: every group, then New group…, while they fit in one choice pop-up;
 * otherwise [GROUPS_PER_PAGE] groups of [page], More (the next page, after the last the first) and New group….
 */
internal fun groupChoices(groups: List<String>, page: Int): List<GroupChoice> {
    if (groupPageCount(groups) == 1) return groups.map(GroupChoice::Group) + GroupChoice.New
    val shown = groups.chunked(GROUPS_PER_PAGE)[page.coerceIn(0, groupPageCount(groups) - 1)]
    return shown.map(GroupChoice::Group) + GroupChoice.More + GroupChoice.New
}

/**
 * The Groups pop-up, titled "Add steps to": [project]'s groups in order with the group used last underlined, then
 * "New group…". Choosing a group calls [onGroup] with it (the group Add uses next); New group… calls [onNew]. With more
 * groups than fit, it opens on the page of the group used last and More shows the next page.
 */
internal fun PopUpState.showGroupChoice(project: Project, onGroup: (String) -> Unit, onNew: () -> Unit, page: Int? = null) {
    val current = ChecklistRules.addTarget(project)
    val shown = page ?: groupPageOf(project.groups, current)
    val choices = groupChoices(project.groups, shown)
    showChoice(
        title = "Add steps to",
        options = choices.map { it.label },
        current = choices.indexOfFirst { it is GroupChoice.Group && it.name == current }.takeIf { it >= 0 },
        onChoose = { index ->
            when (val choice = choices[index]) {
                is GroupChoice.Group -> onGroup(choice.name)
                GroupChoice.More -> showGroupChoice(project, onGroup, onNew, (shown + 1) % groupPageCount(project.groups))
                GroupChoice.New -> onNew()
            }
        },
    )
}

/** Asks before every step of [project] is unticked; [onReset] runs only after Reset. Nothing is deleted. */
internal fun PopUpState.showReset(project: Project, onReset: () -> Unit) = showConfirmation(
    question = "Reset this checklist?",
    message = "Every step of \"${project.name}\" is unticked. Nothing is deleted.",
    action = "Reset",
    onConfirm = onReset,
)
