package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.Task

/** One entry of a Development project's list or of its Backlog page. */
internal sealed interface DevelopmentEntry {
    /** A section header, drawn uppercase: a state's label on the list, an epic (today only [NO_EPIC]) on the Backlog. */
    data class Header(val label: String) : DevelopmentEntry

    /**
     * A task in [state], with the [title] and [subtitle] its row shows (and is measured with), and the running task's
     * minutes as its [timerTag] (MVP-129), null for every other task.
     */
    data class Item(
        val task: Task,
        val state: DevelopmentState,
        val title: String,
        val subtitle: String?,
        val timerTag: String? = null,
    ) : DevelopmentEntry

    /** The note shown when there is nothing to list: [note], then the [prompt] in grey. */
    data class Note(val note: String, val prompt: String) : DevelopmentEntry

    /** The "Backlog · n ›" row that opens the Backlog page. */
    data class BacklogLink(val count: Int) : DevelopmentEntry
}

/**
 * The list of a Development project's [tasks]: In progress, In review, To do and Done
 * ([DevelopmentStateRules.LIST_SECTIONS]), each under its header when it has tasks, in priority order; "Nothing to do."
 * when all four are empty; then "Backlog · n ›", always, so the Backlog page can be reached even when it is empty.
 */
internal fun listEntries(
    tasks: List<Task>,
    title: (Task) -> String,
    subtitle: (Task) -> String?,
    timerTag: (Task) -> String? = { null },
): List<DevelopmentEntry> {
    val sections = DevelopmentStateRules.LIST_SECTIONS.associateWith { DevelopmentStateRules.section(tasks, it) }
    val entries = sections.flatMap { (state, inState) ->
        if (inState.isEmpty()) {
            emptyList()
        } else {
            listOf(DevelopmentEntry.Header(state.label())) + inState.map { item(it, state, title, subtitle, timerTag) }
        }
    }.ifEmpty { listOf(DevelopmentEntry.Note("Nothing to do.", "Type above to add a task.")) }
    return entries + DevelopmentEntry.BacklogLink(DevelopmentStateRules.section(tasks, DevelopmentState.BACKLOG).size)
}

/**
 * The Backlog page of a Development project's [tasks]: its Backlog tasks grouped by epic with "No epic" last, in priority
 * order. Epics come later (MVP-131), so today every task is under "No epic". "Nothing in the Backlog." when it is empty.
 */
internal fun backlogEntries(
    tasks: List<Task>,
    title: (Task) -> String,
    subtitle: (Task) -> String?,
    timerTag: (Task) -> String? = { null },
): List<DevelopmentEntry> {
    val backlog = DevelopmentStateRules.section(tasks, DevelopmentState.BACKLOG)
    if (backlog.isEmpty()) return listOf(DevelopmentEntry.Note("Nothing in the Backlog.", "Type above to add a task."))
    return listOf(DevelopmentEntry.Header(NO_EPIC)) +
        backlog.map { item(it, DevelopmentState.BACKLOG, title, subtitle, timerTag) }
}

/** The entries' indexes in blocks that stay on one page: a header goes with the entry under it. */
internal fun entryBlocks(entries: List<DevelopmentEntry>): List<List<Int>> =
    headerBlocks(entries) { it is DevelopmentEntry.Header }

/**
 * The indexes of [entries] in blocks that stay on one page: each entry [isHeader] takes goes with the entry right under
 * it (a header with nothing under it is a block of its own); every other entry is a block of its own. Used by the
 * Development list and by the Stats page.
 */
internal fun <T> headerBlocks(entries: List<T>, isHeader: (T) -> Boolean): List<List<Int>> {
    val blocks = mutableListOf<List<Int>>()
    var index = 0
    while (index < entries.size) {
        val end = if (isHeader(entries[index]) && index + 1 < entries.size) index + 2 else index + 1
        blocks += (index until end).toList()
        index = end
    }
    return blocks
}

private fun item(
    task: Task,
    state: DevelopmentState,
    title: (Task) -> String,
    subtitle: (Task) -> String?,
    timerTag: (Task) -> String?,
) = DevelopmentEntry.Item(
    task = task,
    state = state,
    title = title(task),
    subtitle = subtitle(task),
    timerTag = timerTag(task),
)
