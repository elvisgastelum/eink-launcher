package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.EffortRate
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.EpicTotals
import com.elvisgastelum.einklauncher.domain.tasks.Task
import java.time.Instant

/** One entry of a Development project's list or of its Backlog page. */
internal sealed interface DevelopmentEntry {
    /**
     * A section header, drawn uppercase: a state's label on the list; an epic, or [NO_EPIC], on the Backlog, with its
     * points there as [value] at the right end.
     */
    data class Header(val label: String, val value: String? = null) : DevelopmentEntry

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

    // Epics (MVP-131).
    /** An epic on the Epics tab: its name, its progress and its [summary] line. */
    data class EpicRow(val epic: Epic, val summary: String, val progress: Progress) : DevelopmentEntry

    /** The "+ New epic" row that ends the Epics tab. */
    data object NewEpic : DevelopmentEntry

    /** An epic's goal on its page, already worded. */
    data class Goal(val text: String) : DevelopmentEntry

    /** How many of an epic's [planned] points are [done], drawn as a bar. */
    data class Progress(val done: Int, val planned: Int) : DevelopmentEntry {
        /** The part of the bar that is filled, from 0 to 1; 0 while nothing is planned. */
        val fraction: Float get() = if (planned == 0) 0f else done.toFloat() / planned
    }

    /** One of an epic's numbers on its page: its [label], and its [value] at the right end. */
    data class Value(val label: String, val value: String) : DevelopmentEntry
}

/**
 * The list of a Development project's [tasks]: In progress, In review, To do and Done
 * ([DevelopmentStateRules.LIST_SECTIONS]), each under its header when it has tasks, in priority order; "Nothing to do."
 * when all four are empty; then "Backlog · n ›", always, so the Backlog page can be reached even when it is empty. The
 * Today and This week tabs (MVP-131) pass the tasks due by then, with the whole [backlogCount] the page they open holds.
 */
internal fun listEntries(
    tasks: List<Task>,
    title: (Task) -> String,
    subtitle: (Task) -> String?,
    timerTag: (Task) -> String? = { null },
    backlogCount: Int = DevelopmentStateRules.section(tasks, DevelopmentState.BACKLOG).size,
): List<DevelopmentEntry> = sectionEntries(tasks, title = title, subtitle = subtitle, timerTag = timerTag)
    .ifEmpty { listOf(DevelopmentEntry.Note(note = "Nothing to do.", prompt = "Type above to add a task.")) } +
    DevelopmentEntry.BacklogLink(backlogCount)

/** The list's sections of [tasks] that have tasks, each under its header. */
private fun sectionEntries(
    tasks: List<Task>,
    title: (Task) -> String,
    subtitle: (Task) -> String?,
    timerTag: (Task) -> String?,
): List<DevelopmentEntry> {
    val sections = DevelopmentStateRules.LIST_SECTIONS.associateWith { DevelopmentStateRules.section(tasks, it) }
    return sections.flatMap { (state, inState) ->
        if (inState.isEmpty()) {
            emptyList()
        } else {
            listOf(DevelopmentEntry.Header(state.label())) +
                inState.map { item(it, state, title = title, subtitle = subtitle, timerTag = timerTag) }
        }
    }
}

/**
 * The Epics tab (MVP-131) of a project with [epics] and [tasks]: each epic, in the order made, with what its tasks add up
 * to at [now] and the project's [rate] ([EpicRules.totals]), or a note that there are none; then "+ New epic".
 */
internal fun epicListEntries(epics: List<Epic>, tasks: List<Task>, rate: EffortRate, now: Instant): List<DevelopmentEntry> {
    val byEpic = tasks.groupBy { EpicRules.epicOf(it, epics)?.id }
    return epics.map { epic ->
        val totals = EpicRules.totals(byEpic[epic.id].orEmpty(), rate, now)
        DevelopmentEntry.EpicRow(epic, epicSummary(totals), progress(totals))
    }.ifEmpty {
        listOf(DevelopmentEntry.Note(note = "No epics yet.", prompt = "An epic groups tasks toward one goal."))
    } + DevelopmentEntry.NewEpic
}

/**
 * The page of [epic] (MVP-131): its goal if it has one, its progress and its [totals], then [tasks], the epic's, by state
 * as the list shows them, and "Backlog · n ›" for its own Backlog tasks.
 */
internal fun epicPageEntries(
    epic: Epic,
    tasks: List<Task>,
    totals: EpicTotals,
    title: (Task) -> String,
    subtitle: (Task) -> String?,
    timerTag: (Task) -> String?,
): List<DevelopmentEntry> =
    listOfNotNull(epic.goal?.let { DevelopmentEntry.Goal("Goal: $it") }, progress(totals)) +
        epicValues(totals).map { (label, value) -> DevelopmentEntry.Value(label = label, value = value) } +
        sectionEntries(tasks, title = title, subtitle = subtitle, timerTag = timerTag).ifEmpty {
            listOf(DevelopmentEntry.Note(note = "Nothing to do.", prompt = "Pick this epic in a task's menu, under $EPIC_TITLE…"))
        } +
        DevelopmentEntry.BacklogLink(DevelopmentStateRules.section(tasks, DevelopmentState.BACKLOG).size)

private fun progress(totals: EpicTotals) = DevelopmentEntry.Progress(done = totals.done, planned = totals.planned)

/**
 * The Backlog page of a Development project's [tasks]: its Backlog tasks grouped by epic, in the order of [epics] with
 * "No epic" last, each group in priority order under its name and its points (left out while it has none). Epics without
 * Backlog tasks are left out, and a task whose epic is not listed has none. "Nothing in the Backlog." when it is empty.
 */
internal fun backlogEntries(
    tasks: List<Task>,
    title: (Task) -> String,
    subtitle: (Task) -> String?,
    timerTag: (Task) -> String? = { null },
    epics: List<Epic> = emptyList(),
): List<DevelopmentEntry> {
    val backlog = DevelopmentStateRules.section(tasks, DevelopmentState.BACKLOG)
    if (backlog.isEmpty()) return listOf(DevelopmentEntry.Note(note = "Nothing in the Backlog.", prompt = "Type above to add a task."))
    val groups = backlog.groupBy { EpicRules.epicOf(it, epics) }
    return (epics + null).filter { it in groups }.flatMap { epic ->
        val inEpic = groups.getValue(epic)
        val points = EpicRules.points(inEpic).takeIf { it > 0 }?.let(::effortLabel)
        listOf(DevelopmentEntry.Header(label = epic?.name ?: NO_EPIC, value = points)) +
            inEpic.map { item(it, DevelopmentState.BACKLOG, title = title, subtitle = subtitle, timerTag = timerTag) }
    }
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
