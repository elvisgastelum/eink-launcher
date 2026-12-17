package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.ui.components.MAX_POP_UP_CHOICES
import com.elvisgastelum.einklauncher.ui.components.PopUpState
import com.elvisgastelum.einklauncher.ui.tasks.TaskMenuItem
import com.elvisgastelum.einklauncher.ui.tasks.checklist.cutGroupName
import com.elvisgastelum.einklauncher.ui.tasks.showConfirmation
import com.elvisgastelum.einklauncher.ui.tasks.showTaskMenu

/** One option of the Epic pop-up. */
internal sealed class EpicChoice(val label: String) {
    data object None : EpicChoice(NO_EPIC)

    /** [epic], its name cut as the Groups pop-up cuts a group's, so a long one never pushes Cancel down. */
    class Existing(val epic: Epic) : EpicChoice(cutGroupName(epic.name))

    data object More : EpicChoice("More")

    data object New : EpicChoice("New epic…")
}

/** How many epics a page of the pop-up shows when they do not all fit beside No epic and New epic…; More shows the rest. */
internal const val EPICS_PER_PAGE = MAX_POP_UP_CHOICES - 3

/** How many pages the pop-up has for [count] epics. */
internal fun epicPageCount(count: Int): Int =
    if (count <= MAX_POP_UP_CHOICES - 2) 1 else (count + EPICS_PER_PAGE - 1) / EPICS_PER_PAGE

/** The options of [page]: No epic, the page's epics, More (only with more than one page) and New epic…. */
internal fun epicChoices(epics: List<Epic>, page: Int): List<EpicChoice> {
    val pages = epicPageCount(epics.size)
    val shown = if (pages == 1) epics else epics.chunked(EPICS_PER_PAGE)[page.coerceIn(0, pages - 1)]
    return listOf(EpicChoice.None) + shown.map(EpicChoice::Existing) +
        listOfNotNull(EpicChoice.More.takeIf { pages > 1 }) + EpicChoice.New
}

/**
 * The Epic pop-up of a task in [current] (null for none), which is underlined: No epic calls [onEpic] with null, one of
 * [epics] with it, and New epic… calls [onNew]. With more epics than fit it opens on [current]'s page, and More shows the
 * next one, wrapping to the first.
 */
internal fun PopUpState.showEpicChoice(
    epics: List<Epic>,
    current: Epic?,
    onEpic: (Epic?) -> Unit,
    onNew: () -> Unit,
    page: Int? = null,
) {
    val pages = epicPageCount(epics.size)
    val shown = page ?: if (pages == 1) 0 else epics.indexOf(current).coerceAtLeast(0) / EPICS_PER_PAGE
    val choices = epicChoices(epics, shown)
    showChoice(
        title = EPIC_TITLE,
        options = choices.map { it.label },
        current = choices.indexOfFirst {
            if (current == null) it == EpicChoice.None else it is EpicChoice.Existing && it.epic == current
        }.takeIf { it >= 0 },
        onChoose = { index ->
            when (val choice = choices[index]) {
                EpicChoice.None -> onEpic(null)
                is EpicChoice.Existing -> onEpic(choice.epic)
                EpicChoice.More -> showEpicChoice(epics, current, onEpic, onNew, page = (shown + 1) % pages)
                EpicChoice.New -> onNew()
            }
        },
    )
}

/** An epic's ⋯ menu: Edit ([onEdit]) and Delete, which asks first, naming its [taskCount] tasks, and then calls [onDelete]. */
internal fun PopUpState.showEpicMenu(epic: Epic, taskCount: Int, onEdit: () -> Unit, onDelete: () -> Unit) = showTaskMenu(
    title = epic.name,
    items = listOf(
        TaskMenuItem("Edit", onEdit),
        TaskMenuItem("Delete") { showDeleteEpic(epic, taskCount, onDelete) },
    ),
)

/** Asks before [epic] is deleted; the question cuts its name, so what happens to its [taskCount] tasks always shows. */
private fun PopUpState.showDeleteEpic(epic: Epic, taskCount: Int, onDelete: () -> Unit) {
    val name = cutGroupName(epic.name)
    showConfirmation(
        question = "Delete this epic?",
        message = when (taskCount) {
            0 -> "\"$name\" is deleted from the phone. It holds no tasks."
            1 -> "\"$name\" is deleted from the phone. Its 1 task stays, with no epic."
            else -> "\"$name\" is deleted from the phone. Its $taskCount tasks stay, with no epic."
        },
        action = "Delete",
        onConfirm = onDelete,
    )
}
