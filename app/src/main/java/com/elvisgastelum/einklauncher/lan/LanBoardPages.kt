package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.domain.tasks.BoardRules
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.EffortRate
import com.elvisgastelum.einklauncher.domain.tasks.EffortRules
import com.elvisgastelum.einklauncher.domain.tasks.EffortStats
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.TimerRules
import com.elvisgastelum.einklauncher.lan.LanPages.Companion.escape
import com.elvisgastelum.einklauncher.lan.LanTasks.Companion.listHref
import com.elvisgastelum.einklauncher.ui.tasks.development.DevelopmentEntry
import com.elvisgastelum.einklauncher.ui.tasks.development.MOVE_TO_TITLE
import com.elvisgastelum.einklauncher.ui.tasks.development.StatsTab
import com.elvisgastelum.einklauncher.ui.tasks.development.backlogEntries
import com.elvisgastelum.einklauncher.ui.tasks.development.backlogLinkLabel
import com.elvisgastelum.einklauncher.ui.tasks.development.effortLabel
import com.elvisgastelum.einklauncher.ui.tasks.development.label
import com.elvisgastelum.einklauncher.ui.tasks.development.priorityWord
import com.elvisgastelum.einklauncher.ui.tasks.dueLabel
import com.elvisgastelum.einklauncher.ui.tasks.timer.spentShort
import com.elvisgastelum.einklauncher.ui.tasks.timer.spentTag
import java.time.Instant

/**
 * The pages of a Development project on the computer (`?view=`): its board (the default), the list, the Backlog screen,
 * Epics ([LanEpicPages]) or Stats ([LanStatsPages]). Those two are the whole project's, so they are never [filtered] to an
 * epic.
 */
internal enum class BoardMode(val param: String?, val filtered: Boolean = true) {
    BOARD(null),
    LIST("list"),
    BACKLOG("backlog"),
    EPICS("epics", filtered = false),
    STATS("stats", filtered = false),
    ;

    companion object {
        /** `list`, `backlog`, `epics` and `stats`; anything else, or none, is the board. */
        fun of(raw: String?): BoardMode = entries.firstOrNull { it.param != null && it.param == raw } ?: BOARD
    }
}

/** Which of those pages, and the epic it is filtered to, as its address says it: `&view=list&epic=2`. */
internal data class BoardPlace(val mode: BoardMode = BoardMode.BOARD, val epicId: Long? = null) {
    /** Fixed words and digits, so nothing needs encoding. */
    val query: String get() = mode.param?.let { "&view=$it" }.orEmpty() + epicQuery

    /** [query] for a form, which always names its view, so the server can tell a board's form from a list's. */
    val actionQuery: String get() = "&view=${mode.param ?: "board"}" + epicQuery

    private val epicQuery: String get() = epicId?.takeIf { mode.filtered }?.let { "&epic=$it" }.orEmpty()
}

/**
 * A Development project's page: its [mode], filtered to [epic] when there is one, with minutes worked out at [now]. The
 * Stats page shows its tab [stats].
 */
internal data class BoardView(val mode: BoardMode, val epic: Epic?, val now: Instant, val stats: StatsTab = StatsTab.THIS_MONTH) {
    val place: BoardPlace get() = BoardPlace(mode, epic?.id)
}

/**
 * A Development project on the computer (design 03, "On the computer: a board without Backlog"), under the Tasks pages'
 * top line, in the phone's order and words:
 *
 * - Board: To do, In progress, In review and Done ([BoardRules.COLUMNS]), each with its count and points. A card shows its
 *   effort, priority, due date, epic and time, the running one its minutes, and a finished one "planned → spent".
 * - List: the phone's sections ([DevelopmentStateRules.LIST_SECTIONS]), without Backlog.
 * - Backlog: its own screen, in the order of the phone's Backlog page, where "To do ›" puts a task on the board.
 * - Epics and Stats: [LanEpicPages] and [LanStatsPages], under the same tabs.
 *
 * `?epic=` shows only that epic's tasks, on the board and the list under its goal and totals.
 *
 * Every move is a form in the card's ⋯ menu that POSTs to [LanTasks.MOVE_PATH] and names tasks by id, so nothing needs a
 * script; [LanAssets.BOARD_SCRIPT] only lets a dragged card send the same POST. Names, goals and texts go through [escape].
 */
internal class LanBoardPages {

    /** [add] is the add field, drawn in To do and over the list; the Backlog screen has none. */
    fun content(view: TasksView, project: Project, board: BoardView, add: String): String {
        val page = Page(view, project, board)
        return when (board.mode) {
            BoardMode.BOARD -> page.head() + "\n" + page.board(add)
            BoardMode.LIST -> page.head() + "\n" + add + "\n" + page.list()
            BoardMode.BACKLOG -> page.backlog()
            BoardMode.EPICS -> page.title() + "\n" + LanEpicPages.content(view, project, board)
            BoardMode.STATS -> page.title() + "\n" + LanStatsPages.content(view, project, board)
        }
    }

    private class Page(val view: TasksView, val project: Project, val board: BoardView) {
        private val snapshot = view.snapshot
        private val tasks: List<Task> = snapshot.tasks.filter { it.projectId == project.id }

        /** The tasks shown: the epic's, or every one. */
        private val shown: List<Task> =
            if (board.epic == null) tasks else tasks.filter { EpicRules.epicOf(it, project.epics) == board.epic }

        /** The project's learned rate, whatever the filter. */
        private val rate: EffortRate = EffortStats.rate(tasks, project.id)

        private fun href(mode: BoardMode, epicId: Long? = board.epic?.id): String =
            escape(listHref(project.id, board = BoardPlace(mode, epicId)))

        /** The title and the tabs: Board, List, Epics and Stats. */
        fun title(): String {
            val tabs = TABS.joinToString("") { (mode, label) ->
                val current = if (mode == board.mode) """ aria-current="page"""" else ""
                """<a href="${href(mode)}"$current>$label</a>"""
            }
            return """<header class="bar"><h1 class="trail">${trail(board.epic?.name)}</h1>""" +
                """<nav class="tabs" aria-label="View">$tabs</nav></header>"""
        }

        /** [title], the epic filter and "Backlog · n ›"; then the epic's goal and totals. */
        fun head(): String {
            val backlog = DevelopmentStateRules.section(shown, DevelopmentState.BACKLOG).size
            return title() + "\n" +
                """<div class="board-bar">${epicFilter()}<a class="backlog-link" href="${href(BoardMode.BACKLOG)}">""" +
                """${escape(backlogLinkLabel(backlog))}<span aria-hidden="true"> ›</span></a></div>""" +
                board.epic?.let { "\n" + LanEpicPages.numbers(it, EpicRules.totals(shown, rate, board.now)) }.orEmpty()
        }

        /** "Work", or "Work › Hub launch" with the project's name back to its whole board. */
        private fun trail(page: String?, middle: String = ""): String {
            val name = escape(project.name)
            if (page == null) return name
            return """<a href="${href(BoardMode.BOARD, epicId = null)}">$name</a> › $middle${escape(page)}"""
        }

        /** "Epic: All ▾", a menu of links; nothing while the project has no epics. */
        private fun epicFilter(): String {
            if (project.epics.isEmpty()) return ""
            val links = (listOf(null) + project.epics).joinToString("") { epic ->
                val current = if (epic == board.epic) """ aria-current="page"""" else ""
                """<a href="${href(board.mode, epicId = epic?.id)}"$current>${escape(epic?.name ?: ALL_EPICS)}</a>"""
            }
            return """<details class="menu switcher"><summary>Epic: ${escape(board.epic?.name ?: ALL_EPICS)}""" +
                """<span aria-hidden="true"> ▾</span></summary><div class="menu-list">$links</div></details>"""
        }

        fun board(add: String): String {
            val columns = BoardRules.COLUMNS.joinToString("\n") { state ->
                val column = DevelopmentStateRules.section(shown, state)
                val id = "col-${state.storageId}"
                val stops = if (state in TimerRules.STOPPING_STATES) " data-stops" else ""
                """<section class="col" data-state="${state.storageId}"$stops aria-labelledby="$id">""" +
                    """<div class="col-head"><h2 id="$id">${escape(state.label())} <span>${column.size}</span></h2>""" +
                    """<span>${escape(effortLabel(EpicRules.points(column)))}</span></div>""" +
                    (if (state == DevelopmentState.TO_DO) add else "") +
                    column.joinToString("", prefix = """<ol class="cards">""", postfix = "</ol>") { card(it, state, column) } +
                    "</section>"
            }
            // The script fills this in and sends it when a card is dropped; its address is the card's own.
            val fields = listOf("state", "from", "before", "after").joinToString("") { """<input type="hidden" name="$it">""" }
            return """<div class="board" id="board">""" + "\n" + columns + "\n</div>\n" +
                """<form id="board-move" method="post" action="${escape(listHref(project.id))}" hidden>$fields</form>"""
        }

        private fun card(task: Task, state: DevelopmentState, column: List<Task>): String {
            val running = if (TimerRules.isRunning(task)) " data-running" else ""
            val drag = """ data-task="${task.id}" data-rank="${task.priority.ordinal}"$running data-move="${moveHref(task)}""""
            val edit = view.editing?.takeIf { it.taskId == task.id }
            if (edit != null) return """<li class="card editing"$drag>${taskEditForm(view, project, task, edit)}</li>"""
            val classes = listOfNotNull("card", if (state == DevelopmentState.DONE) "done" else null).joinToString(" ")
            val details = details(task).joinToString(" · ")
            return """<li class="$classes"$drag><div class="card-top"><span class="card-text">${escape(task.text)}</span>""" +
                """${menu(task, state, column)}</div><p class="card-line"><span>${escape(details)}</span>${timer(task)}</p></li>"""
        }

        /** "2 pts · High · Fri, Dec 11 · Hub launch · 1 h 20 m spent"; a finished task's "3 → 5 pts · Hub launch". */
        private fun details(task: Task): List<String> {
            val planned = EffortRules.normalize(task.effort)
            val epic = EpicRules.epicOf(task, project.epics)?.name
            val spent = spentShort(task.spentMinutes).takeIf { task.spentMinutes > 0 && !TimerRules.isRunning(task) }?.let { "$it spent" }
            if (!task.isDone) {
                val priority = task.priority.takeIf { it != TaskPriority.MEDIUM }?.let(::priorityWord)
                return listOfNotNull(planned?.let(::effortLabel), priority, dueLabel(task, snapshot.calendar, snapshot.locale), epic, spent)
            }
            val spentEffort = EffortStats.spentEffort(task.spentMinutes, rate)
            return when {
                planned == null -> listOfNotNull(spent, epic)
                spentEffort == null -> listOfNotNull(effortLabel(planned), epic)
                else -> listOfNotNull("$planned → ${effortLabel(spentEffort)}", epic)
            }
        }

        /** The running task's minutes, in a black tag as on its row on the phone; nothing for any other. */
        private fun timer(task: Task): String {
            if (!TimerRules.isRunning(task)) return ""
            val minutes = spentTag(TimerRules.minutes(task, board.now))
            return """<span class="timer"><span class="vh">Running: </span><span aria-hidden="true">▶ </span>${escape(minutes)}</span>"""
        }

        fun list(): String {
            val rows = DevelopmentStateRules.LIST_SECTIONS.flatMap { state ->
                val section = DevelopmentStateRules.section(shown, state)
                if (section.isEmpty()) {
                    emptyList()
                } else {
                    listOf("""<tr class="heading"><th colspan="4" scope="colgroup">${escape(state.label())}</th></tr>""") +
                        section.map { listRow(it, state, section) }
                }
            }
            return if (rows.isEmpty()) """<p class="empty">Nothing to do.</p>""" else table(rows)
        }

        private fun listRow(task: Task, state: DevelopmentState, section: List<Task>): String {
            editRow(task, columns = 4)?.let { return it }
            val due = if (task.isDone) "" else dueLabel(task, snapshot.calendar, snapshot.locale).orEmpty()
            val effort = EffortRules.normalize(task.effort)?.let(::effortLabel).orEmpty()
            return """<tr${rowClass(task)}><td class="n">${title(task)}</td><td class="d">${escape(due)}</td>""" +
                """<td class="e">${timer(task)}${escape(effort)}</td><td class="a">${menu(task, state, section)}</td></tr>"""
        }

        fun backlog(): String {
            // The phone's order: by epic, "No epic" last, each in priority order.
            val backlog = backlogEntries(shown, title = Task::text, subtitle = { null }, epics = project.epics)
                .filterIsInstance<DevelopmentEntry.Item>().map { it.task }
            val epicLink = board.epic?.let { """<a href="${href(BoardMode.BOARD)}">${escape(it.name)}</a> › """ }.orEmpty()
            val head = """<header class="bar"><h1 class="trail">${trail(DevelopmentState.BACKLOG.label(), epicLink)}</h1>""" +
                """<a class="close" href="${href(BoardMode.BOARD)}">Close</a></header>""" + "\n"
            if (backlog.isEmpty()) return head + """<p class="empty">Nothing in the Backlog.</p>"""
            val columns = """<thead><tr><th scope="col">Task</th><th scope="col">Epic</th><th scope="col">Pts</th>""" +
                """<th colspan="2"><span class="vh">Actions</span></th></tr></thead>"""
            return head + table(backlog.map(::backlogRow), columns, kind = " backlog")
        }

        private fun backlogRow(task: Task): String {
            editRow(task, columns = 5)?.let { return it }
            val due = dueLabel(task, snapshot.calendar, snapshot.locale)?.let { """<span class="due">${escape(it)}</span>""" }.orEmpty()
            val epic = EpicRules.epicOf(task, project.epics)?.name ?: NONE
            val points = EffortRules.normalize(task.effort)?.let { """<td class="${if (it == 1) "pt" else "pts"}">$it</td>""" } ?: "<td>$NONE</td>"
            val toDo = DevelopmentState.TO_DO
            val move = moveForm(
                task,
                DevelopmentState.BACKLOG,
                """<button class="to-do" type="submit" name="state" value="${toDo.storageId}" """ +
                    """aria-label="$MOVE_TO_TITLE ${toDo.label()}: ${escape(task.text)}">${toDo.label()} <span aria-hidden="true">›</span></button>""",
            )
            return """<tr${rowClass(task)}><td class="n">${title(task)}$due</td><td class="epic">${escape(epic)}</td>$points""" +
                """<td>$move</td><td class="a">${menu(task, DevelopmentState.BACKLOG, emptyList())}</td></tr>"""
        }

        /** The row of [task] as a field while it is edited; null for any other. */
        private fun editRow(task: Task, columns: Int): String? {
            val edit = view.editing?.takeIf { it.taskId == task.id } ?: return null
            return """<tr class="editing"><td class="n" colspan="$columns">${taskEditForm(view, project, task, edit)}</td></tr>"""
        }

        private fun rowClass(task: Task): String = when {
            task.isDone -> """ class="done""""
            task.priority == TaskPriority.LOW -> """ class="low""""
            else -> ""
        }

        private fun title(task: Task): String = (if (task.isDone) "" else highMark(task)) + escape(task.text)

        private fun table(rows: List<String>, head: String = "", kind: String = ""): String =
            rows.joinToString("\n", prefix = "<table class=\"files tasks board-list$kind\">$head\n<tbody>\n", postfix = "\n</tbody>\n</table>")

        /**
         * The ⋯ menu of [task], shown in [state] among [column]: Move to each other state, Up and Down past the next task
         * shown with its priority, then Edit, Set date, Priority and Delete as a To-do task's.
         */
        private fun menu(task: Task, state: DevelopmentState, column: List<Task>): String {
            val states = (BoardRules.COLUMNS + DevelopmentState.BACKLOG).filter { it != state }.joinToString("") {
                """<button type="submit" name="state" value="${it.storageId}" aria-label="$MOVE_TO_TITLE ${it.label()}">${it.label()}</button>"""
            }
            val moves = """<span class="menu-head" aria-hidden="true">$MOVE_TO_TITLE</span>$states"""
            // The running task leads its column whatever its order, so it has no Up or Down and no task moves past it.
            val group = column.filter { it.priority == task.priority && !TimerRules.isRunning(it) }
            val index = group.indexOfFirst { it.id == task.id }
            val up = group.getOrNull(index - 1)?.takeIf { index > 0 }?.let { step(task, state, "Up", "before", it.id) }
            val down = group.getOrNull(index + 1)?.takeIf { index >= 0 }?.let { step(task, state, "Down", "after", it.id) }
            return taskMenu(
                task,
                forms = moveForm(task, state, moves) + up.orEmpty() + down.orEmpty(),
                links = taskActions(view, project, task, dated = !task.isDone),
            )
        }

        private fun step(task: Task, state: DevelopmentState, label: String, side: String, neighbour: Long): String = moveForm(
            task,
            state,
            """<input type="hidden" name="state" value="${state.storageId}"><input type="hidden" name="$side" value="$neighbour">""" +
                """<button type="submit">$label</button>""",
        )

        /** A form that moves [task], shown in [from]; [fields] say where to. */
        private fun moveForm(task: Task, from: DevelopmentState, fields: String): String =
            """<form class="move" method="post" action="${moveHref(task)}">""" +
                """<input type="hidden" name="from" value="${from.storageId}">$fields</form>"""

        private fun moveHref(task: Task): String = escape(view.actionHref(LanTasks.MOVE_PATH, project, task.id))
    }

    private companion object {
        const val ALL_EPICS = "All"

        val TABS = listOf(BoardMode.BOARD to "Board", BoardMode.LIST to "List", BoardMode.EPICS to "Epics", BoardMode.STATS to "Stats")

        /** What a task with no epic, or no effort, shows in the Backlog table (design 03). */
        const val NONE = "–"
    }
}
