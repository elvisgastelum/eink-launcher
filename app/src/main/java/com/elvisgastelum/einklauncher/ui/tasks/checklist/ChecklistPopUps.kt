package com.elvisgastelum.einklauncher.ui.tasks.checklist

import android.icu.text.BreakIterator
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

/**
 * The most characters of a group name the Groups pop-up shows; a longer one is cut with "…". At the pop-up's 28 sp
 * that keeps a name to one line on the phone, so long names never push More and Cancel down. Very wide letters or a
 * large font setting can still wrap, as every choice pop-up's options do.
 */
internal const val GROUP_LABEL_MAX = 16

/** One option of the Groups pop-up. */
internal sealed class GroupChoice(val label: String) {
    /** The group [name], shown cut to [GROUP_LABEL_MAX] characters (never inside one); choosing it passes the whole name. */
    class Group(val name: String) : GroupChoice(cutGroupName(name))

    data object More : GroupChoice("More")

    data object New : GroupChoice("New group…")
}

/**
 * [name] as the Groups pop-up shows it: whole up to [GROUP_LABEL_MAX] characters, else cut with "…". Characters are the
 * ones on screen (a flag or an emoji family is one), so the cut never splits one. The Epic pop-up cuts names the same way.
 */
internal fun cutGroupName(name: String): String {
    val characters = BreakIterator.getCharacterInstance().apply { setText(name) }
    val afterMax = characters.next(GROUP_LABEL_MAX)
    if (afterMax == BreakIterator.DONE || afterMax == name.length) return name
    characters.first()
    return name.substring(0, characters.next(GROUP_LABEL_MAX - 1)).trimEnd() + "…"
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
