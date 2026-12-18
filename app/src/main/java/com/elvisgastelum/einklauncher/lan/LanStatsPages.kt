package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.lan.LanPages.Companion.escape
import com.elvisgastelum.einklauncher.lan.LanTasks.Companion.listHref
import com.elvisgastelum.einklauncher.ui.tasks.development.FINISHED_LABEL
import com.elvisgastelum.einklauncher.ui.tasks.development.PLANNED_SPENT_LABEL
import com.elvisgastelum.einklauncher.ui.tasks.development.StatsEntry
import com.elvisgastelum.einklauncher.ui.tasks.development.StatsTab
import com.elvisgastelum.einklauncher.ui.tasks.development.statsEntries

/**
 * The Stats page of a Development project on the computer (MVP-138), under its tabs: the phone's own two tabs, This month
 * (the default) and By epic (`&by=epic`), and under them exactly the rows the phone's Stats page lists ([statsEntries]).
 * It only reads: it has no form. Epic names and task texts go through [escape].
 */
internal object LanStatsPages {
    private const val BY_EPIC = "epic"

    /** `?by=epic`; anything else, or none, is This month. */
    fun tabOf(raw: String?): StatsTab = if (raw == BY_EPIC) StatsTab.BY_EPIC else StatsTab.THIS_MONTH

    fun content(view: TasksView, project: Project, board: BoardView): String {
        val snapshot = view.snapshot
        val page = listHref(project.id, board = BoardPlace(BoardMode.STATS))
        val tabs = StatsTab.entries.joinToString("", prefix = """<nav class="tabs stats-tabs" aria-label="Stats">""", postfix = "</nav>") { tab ->
            val current = if (tab == board.stats) """ aria-current="page"""" else ""
            """<a href="${escape(if (tab == StatsTab.BY_EPIC) "$page&by=$BY_EPIC" else page)}"$current>${escape(tab.label)}</a>"""
        }
        val entries = statsEntries(
            tab = board.stats,
            tasks = snapshot.tasks.filter { it.projectId == project.id },
            projectId = project.id,
            epics = project.epics,
            calendar = snapshot.calendar,
            zone = snapshot.zone,
        )
        return tabs + "\n" + blocks(entries).joinToString("\n", transform = ::block)
    }

    /** [entries] in order, with the values that follow each other together, and the finished tasks under their header. */
    private fun blocks(entries: List<StatsEntry>): List<List<StatsEntry>> {
        val blocks = mutableListOf<MutableList<StatsEntry>>()
        entries.forEach { entry ->
            val last = blocks.lastOrNull()
            val joins = when (entry) {
                is StatsEntry.Value -> last?.last() is StatsEntry.Value
                is StatsEntry.Finished -> last != null
                else -> false
            }
            if (joins) last?.add(entry) else blocks += mutableListOf(entry)
        }
        return blocks
    }

    private fun block(entries: List<StatsEntry>): String = when (val first = entries.first()) {
        is StatsEntry.Group -> """<h2 class="section">${escape(first.name)}</h2>"""
        is StatsEntry.Note -> """<p class="stats-note">${escape(first.text)}</p>"""
        is StatsEntry.Value -> LanEpicPages.valueList(entries.filterIsInstance<StatsEntry.Value>().map { it.label to it.value })
        is StatsEntry.FinishedHeader, is StatsEntry.Finished ->
            entries.filterIsInstance<StatsEntry.Finished>().joinToString(
                "\n",
                prefix = """<table class="files tasks stats"><thead><tr><th scope="col">$FINISHED_LABEL</th>""" +
                    """<th class="v" scope="col">$PLANNED_SPENT_LABEL</th></tr></thead>""" + "\n<tbody>\n",
                postfix = "\n</tbody>\n</table>",
            ) { """<tr><td class="n">${escape(it.title)}</td><td class="v">${escape(it.value)}</td></tr>""" }
    }
}
