package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.domain.tasks.EffortStats
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.EpicTotals
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.lan.LanPages.Companion.escape
import com.elvisgastelum.einklauncher.lan.LanTasks.Companion.epicHref
import com.elvisgastelum.einklauncher.lan.LanTasks.Companion.listHref
import com.elvisgastelum.einklauncher.ui.tasks.development.EPIC_GOAL_LABEL
import com.elvisgastelum.einklauncher.ui.tasks.development.NEW_EPIC_TITLE
import com.elvisgastelum.einklauncher.ui.tasks.development.NO_EPICS_NOTE
import com.elvisgastelum.einklauncher.ui.tasks.development.NO_EPICS_PROMPT
import com.elvisgastelum.einklauncher.ui.tasks.development.epicValues
import com.elvisgastelum.einklauncher.ui.tasks.development.goalLine

/**
 * The Epics page of a Development project on the computer (MVP-138), under its tabs: New epic, then each epic in the order
 * made with its goal and numbers, in the phone's words and rounding ([EpicRules.totalsByEpic], [epicValues]). Its name
 * opens the board with only its tasks, and its ⋯ menu Edit and Delete. Those and New epic are dialogs that are their own
 * GET pages, so nothing needs a script. Names and goals go through [escape].
 */
internal object LanEpicPages {

    fun content(view: TasksView, project: Project, board: BoardView): String {
        val tasks = view.snapshot.tasks.filter { it.projectId == project.id }
        val epics = EpicRules.totalsByEpic(project.epics, tasks, EffortStats.rate(tasks, project.id), board.now)
        val new = """<p class="epics-bar"><a class="btn filled" href="${escape(epicHref(LanTasks.EPIC_NEW_PATH, project.id))}">$NEW_EPIC_TITLE</a></p>"""
        if (epics.isEmpty()) return new + "\n" + """<p class="empty">$NO_EPICS_NOTE</p><p class="sub">$NO_EPICS_PROMPT</p>"""
        return new + "\n" + epics.joinToString("\n") { (epic, totals) -> epic(project, epic, totals) }
    }

    private fun epic(project: Project, epic: Epic, totals: EpicTotals): String {
        val name = escape(epic.name)
        val href = { route: String -> escape(epicHref(route, project.id, epic.id)) }
        return """<section class="epic" aria-labelledby="epic-${epic.id}"><div class="epic-head"><h2 class="epic-name" id="epic-${epic.id}">""" +
            """<a href="${escape(listHref(project.id, board = BoardPlace(epicId = epic.id)))}">$name</a></h2>""" +
            """<details class="menu"><summary aria-label="Actions for $name"><span aria-hidden="true">⋯</span></summary>""" +
            """<div class="menu-list"><a href="${href(LanTasks.EPIC_EDIT_PATH)}">Edit</a>""" +
            """<a href="${href(LanTasks.EPIC_DELETE_PATH)}">Delete</a></div></details></div>""" + "\n" + numbers(epic, totals) + "</section>"
    }

    /** The epic's goal, progress, and Planned, Done, Spent, Left and Total, as on the phone's epic page; also over its board. */
    fun numbers(epic: Epic, totals: EpicTotals): String {
        val goal = epic.goal?.let { """<p class="goal">${escape(goalLine(it))}</p>""" + "\n" }.orEmpty()
        return goal + """<progress class="epic-progress" value="${totals.done}" max="${totals.planned.coerceAtLeast(1)}" """ +
            """aria-label="Points done"></progress>""" + "\n" + valueList(epicValues(totals))
    }

    /** Labels with their values, side by side. */
    fun valueList(values: List<Pair<String, String>>): String =
        values.joinToString("", prefix = """<dl class="totals">""", postfix = "</dl>") { (label, value) ->
            """<div><dt>${escape(label)}</dt><dd>${escape(value)}</dd></div>"""
        }

    /** The body of the New epic and Edit epic dialogs, as typed in [dialog]: a name, a goal that may stay empty, and [cancel]. */
    fun editor(project: Project, dialog: TasksDialog.EpicEditor, cancel: String): String {
        val route = if (dialog.epic == null) LanTasks.EPIC_NEW_PATH else LanTasks.EPIC_EDIT_PATH
        val invalid = if (dialog.error != null) """ aria-invalid="true" aria-describedby="dialog-msg"""" else ""
        val error = dialog.error?.let { """<p class="msg" id="dialog-msg" role="alert">${escape(it)}</p>""" }.orEmpty()
        return """<p class="vh" id="dialog-message">$NO_EPICS_PROMPT</p>""" +
            """<form method="post" action="${escape(epicHref(route, project.id, dialog.epic?.id))}">""" +
            """<label class="field-label" for="epic-name">Name</label>""" +
            """<input class="field" id="epic-name" name="name" type="text" value="${escape(dialog.name)}" autocomplete="off" required autofocus$invalid>""" +
            error + """<label class="field-label" for="epic-goal">$EPIC_GOAL_LABEL</label>""" +
            // A browser drops a line break right after the tag, so one that was typed is kept by this one.
            """<textarea class="field" id="epic-goal" name="goal" rows="3">""" + "\n" + escape(dialog.goal) + "</textarea>" +
            """<div class="actions">$cancel<button class="btn filled" type="submit">${if (dialog.epic == null) "Create" else "Save"}</button></div></form>"""
    }

    /** What the Epics and Stats pages add to the board's style ([LanAssets.BOARD_STYLE]). */
    const val STYLE = """
.epics-bar{margin:16px 0 0}
.epics-bar .btn{margin-top:0}
.epic{margin:24px 0 0;padding:0 0 24px;border-bottom:2px solid #ddd}
.epic-head{display:flex;justify-content:space-between;align-items:flex-start;gap:16px}
.epic-name{flex:1 1 auto;min-width:0;margin:0;font-size:24px;line-height:32px;font-weight:800;overflow-wrap:anywhere}
.epic-name a{display:inline-block;padding:8px 0}
.epic .goal{margin-top:0;white-space:pre-line}
textarea.field{min-height:88px;resize:vertical}
.stats-tabs{margin-top:8px}
.section{overflow-wrap:anywhere}
.stats{margin-top:0}
.stats th.v,.stats td.v{padding-right:0;text-align:right}
.stats-note{margin:24px 0 0;color:#333}
.dim .epic{border-bottom-color:#e6e6e6}
"""
}
