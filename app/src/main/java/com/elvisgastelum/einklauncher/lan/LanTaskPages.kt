package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.data.tasks.TasksSnapshot
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectRules
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import com.elvisgastelum.einklauncher.domain.tasks.checklist.ChecklistRules
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
import com.elvisgastelum.einklauncher.lan.LanPages.Companion.HUB_PATH
import com.elvisgastelum.einklauncher.lan.LanPages.Companion.escape
import com.elvisgastelum.einklauncher.lan.LanTasks.Companion.listHref
import com.elvisgastelum.einklauncher.ui.tasks.DueDateChoice
import com.elvisgastelum.einklauncher.ui.tasks.TASK_TABS
import com.elvisgastelum.einklauncher.ui.tasks.checklist.checklistAddHint
import com.elvisgastelum.einklauncher.ui.tasks.checklist.checklistStatusLine
import com.elvisgastelum.einklauncher.ui.tasks.choiceLabel
import com.elvisgastelum.einklauncher.ui.tasks.currentDueDateChoice
import com.elvisgastelum.einklauncher.ui.tasks.dayDescription
import com.elvisgastelum.einklauncher.ui.tasks.doneLabel
import com.elvisgastelum.einklauncher.ui.tasks.development.DELETE_EPIC_QUESTION
import com.elvisgastelum.einklauncher.ui.tasks.development.EDIT_EPIC_TITLE
import com.elvisgastelum.einklauncher.ui.tasks.development.NEW_EPIC_TITLE
import com.elvisgastelum.einklauncher.ui.tasks.development.deleteEpicMessage
import com.elvisgastelum.einklauncher.ui.tasks.dueLabel
import com.elvisgastelum.einklauncher.ui.tasks.monthCells
import com.elvisgastelum.einklauncher.ui.tasks.monthTitle
import com.elvisgastelum.einklauncher.ui.tasks.setDateLabel
import com.elvisgastelum.einklauncher.ui.tasks.shopping.amountLabel
import com.elvisgastelum.einklauncher.ui.tasks.shopping.clearCheckedMessage
import com.elvisgastelum.einklauncher.ui.tasks.shopping.clearCheckedQuestion
import com.elvisgastelum.einklauncher.ui.tasks.shopping.shoppingHeadings
import com.elvisgastelum.einklauncher.ui.tasks.tabLabel
import com.elvisgastelum.einklauncher.ui.tasks.weekdayLetters
import java.time.LocalDate
import java.time.YearMonth

/**
 * What one Tasks page shows: [project] (null when there are none) of [snapshot], on [tab], with [editing] as a field. A
 * Development project's page has its [board] instead of a tab. Its links and forms keep both, so each comes back here.
 */
internal data class TasksView(
    val snapshot: TasksSnapshot,
    val project: Project?,
    val tab: TaskFilter = TaskFilter.ALL,
    val editing: TaskEdit? = null,
    val board: BoardView? = null,
) {
    fun listHref(project: Project): String = LanTasks.listHref(project.id, tab, board?.place)

    fun actionHref(route: String, project: Project, taskId: Long? = null): String =
        LanTasks.actionHref(route, project.id, tab, taskId, board?.place)
}

/** The row of [taskId] turned into a field holding [text] (screen 31a); [error] says why a Save was refused. */
internal data class TaskEdit(val taskId: Long, val text: String, val error: String? = null)

/** A dialog drawn over the dimmed list (screens 31c to 31e, Clear checked and Reset). */
internal sealed interface TasksDialog {
    /** Due date of a To-do [task], or the date of the Checklist when [task] is null; [month] is shown, [picked] filled. */
    data class Date(val task: Task?, val current: LocalDate?, val month: YearMonth, val picked: LocalDate?) : TasksDialog

    data class Priority(val task: Task) : TasksDialog

    data class Delete(val task: Task) : TasksDialog

    /** Clear checked of a Shopping list with [count] items in the cart. */
    data class ClearChecked(val count: Int) : TasksDialog

    data object Reset : TasksDialog

    /** New epic, or Edit epic of [epic], with what is typed; [error] says why it was refused. */
    data class EpicEditor(val epic: Epic?, val name: String = "", val goal: String = "", val error: String? = null) : TasksDialog

    /** Delete [epic], which holds [taskCount] tasks. */
    data class DeleteEpic(val epic: Epic, val taskCount: Int) : TasksDialog
}

/**
 * The body of the Tasks pages ([LanPages.tasksPage]): the top line with the project switcher ("E-Ink Launcher › Tasks
 * · Work ▾"), then the project as a list that matches the phone, with the phone's own groups and words:
 *
 * - Simple list: open items, then ticked ones, in list order.
 * - Shopping: the aisles in the list's order, then "In the cart", each item with its amount ("×2").
 * - Checklist: its groups, the line with its date and progress, and Set date and Reset in its ⋯ menu.
 * - To-do: All, Today and This week, the open tasks of the tab (High first with "!", Low grey), and Done last.
 * - Development: its board, its list, its Backlog screen, its epics or its stats ([LanBoardPages]).
 * - Habit tracker: its habits' days ([habitsBody], [LanHabitPages]).
 *
 * Plain HTML forms do every change, so nothing needs a script (the board's only adds drag and drop): a tick box is a button that POSTs, each ⋯ menu holds
 * links to dialogs that are their own GET pages, and each dialog POSTs to its own address. Every name and text from
 * the phone goes through [escape].
 */
internal class LanTaskPages(private val title: String) {
    private val habitPages = LanHabitPages()
    private val boardPages = LanBoardPages()

    fun body(view: TasksView, dialog: TasksDialog?): String {
        val project = view.project
        val shownDialog = if (project != null) dialog else null
        val classes = listOfNotNull("files-page", "tasks-page", if (shownDialog != null) "dim" else null).joinToString(" ")
        val inert = if (shownDialog != null) " inert" else ""
        val content = when {
            project == null -> """<header class="bar"><h1 class="trail">Tasks</h1></header>""" + "\n" +
                """<p class="empty">No projects yet.</p>"""
            project.type !in LanTasks.COMPUTER_TYPES -> header(view, project) + "\n" +
                """<p class="empty">${escape(LanTasks.phoneOnlyNote(project.type))}</p>"""
            view.board != null -> boardPages.content(view, project, view.board, addForm(view, project))
            else -> header(view, project) + "\n" + list(view, project)
        }
        val dialogBlock = if (project != null && shownDialog != null) "\n" + dialogBlock(view, project, shownDialog) else ""
        return """
<main class="$classes" id="tasks"$inert>
${topLine(view)}
$content
</main>$dialogBlock"""
    }

    /** A Habit tracker's page: the same top line and header as a list, then its habits in the view's mode. */
    fun habitsBody(view: HabitsView): String {
        val tasksView = TasksView(snapshot = view.read.tasks, project = view.project)
        return """
<main class="files-page tasks-page habits-page" id="tasks">
${topLine(tasksView)}
${header(tasksView, view.project)}
${habitPages.content(view)}
</main>"""
    }

    /** "E-Ink Launcher › Tasks · Work ▾": the site's name back to the hub, then the project switcher. */
    private fun topLine(view: TasksView): String {
        val project = view.project
        val site = """<a href="$HUB_PATH">${escape(title)}</a> › Tasks"""
        if (project == null) return """<nav class="hubline" aria-label="Site"><span>$site</span></nav>"""
        val links = ProjectRules.sorted(view.snapshot.projects).joinToString("") { other ->
            val current = if (other.id == project.id) """ aria-current="page"""" else ""
            """<a href="${escape(listHref(other.id))}"$current>${escape(other.name)}</a>"""
        }
        return """<nav class="hubline" aria-label="Site"><span>$site · </span>""" +
            """<details class="menu switcher"><summary><span class="vh">Project: </span>${escape(project.name)}""" +
            """<span aria-hidden="true"> ▾</span></summary><div class="menu-list">$links</div></details></nav>"""
    }

    private fun header(view: TasksView, project: Project): String {
        val name = escape(project.name)
        val status = if (project.type == ProjectType.CHECKLIST) {
            val steps = ChecklistRules.steps(projectTasks(view, project), project.groups)
            val line = checklistStatusLine(project.date, ChecklistRules.progress(steps), view.snapshot.calendar.today, view.snapshot.locale)
            "\n" + """<p class="sub" id="status">${escape(line)}</p>"""
        } else {
            ""
        }
        val actions = projectActions(view, project)
        val menu = if (actions.isEmpty()) {
            ""
        } else {
            """<details class="menu"><summary aria-label="Actions for $name"><span aria-hidden="true">⋯</span></summary>""" +
                """<div class="menu-list">${links(actions)}</div></details>"""
        }
        return """<header class="bar"><h1 class="trail">$name</h1>$menu</header>$status"""
    }

    /** The project's ⋯ menu: Clear checked for a Shopping list with ticked items, Set date and Reset for a Checklist. */
    private fun projectActions(view: TasksView, project: Project): List<Pair<String, String>> = when (project.type) {
        ProjectType.SHOPPING ->
            if (projectTasks(view, project).any { it.isDone }) {
                listOf("Clear checked" to view.actionHref(LanTasks.CLEAR_CHECKED_PATH, project))
            } else {
                emptyList()
            }
        ProjectType.CHECKLIST -> listOf(
            "Set date" to view.actionHref(LanTasks.DATE_PATH, project),
            "Reset" to view.actionHref(LanTasks.RESET_PATH, project),
        )
        else -> emptyList()
    }

    private fun list(view: TasksView, project: Project): String {
        val tasks = projectTasks(view, project)
        val add = addForm(view, project)
        return when (project.type) {
            ProjectType.TO_DO -> {
                val open = view.snapshot.calendar.openTasks(tasks, view.tab)
                val done = TaskRules.sortedDone(tasks)
                val openList = if (open.isEmpty()) """<p class="empty">Nothing to do.</p>""" else table(open.map { row(view, project, it) })
                val doneList = if (done.isEmpty()) {
                    ""
                } else {
                    "\n" + """<h2 class="section" id="done">Done</h2>""" + "\n" + table(done.map { row(view, project, it) })
                }
                add + "\n" + tabs(project, view.tab) + "\n" + openList + doneList
            }
            ProjectType.SHOPPING -> {
                val sections = ShoppingRules.sections(tasks, ShoppingRules.aisles(project))
                listWithHeadings(view, project, add, sections.flatMap { it.items }, shoppingHeadings(sections))
            }
            ProjectType.CHECKLIST -> {
                val steps = ChecklistRules.steps(tasks, project.groups)
                listWithHeadings(view, project, add, steps, ChecklistRules.groupStarts(steps))
            }
            else -> listWithHeadings(view, project, add, TaskRules.simpleList(tasks), emptyMap())
        }
    }

    /** [items] in order, with a heading row before each item that starts a group in [headings]. */
    private fun listWithHeadings(
        view: TasksView,
        project: Project,
        add: String,
        items: List<Task>,
        headings: Map<Long, String>,
    ): String {
        if (items.isEmpty()) return add + "\n" + """<p class="empty">Nothing here yet.</p>"""
        val rows = items.flatMap { task ->
            val heading = headings[task.id]?.let { """<tr class="heading"><th colspan="4" scope="colgroup">${escape(it)}</th></tr>""" }
            listOfNotNull(heading, row(view, project, task))
        }
        return add + "\n" + table(rows)
    }

    private fun table(rows: List<String>): String =
        rows.joinToString("\n", prefix = "<table class=\"files tasks\">\n<tbody>\n", postfix = "\n</tbody>\n</table>")

    private fun tabs(project: Project, tab: TaskFilter): String =
        TASK_TABS.joinToString("", prefix = """<nav class="tabs" aria-label="Show">""", postfix = "</nav>") { each ->
            val current = if (each == tab) """ aria-current="page"""" else ""
            """<a href="${escape(listHref(project.id, each))}"$current>${escape(each.tabLabel())}</a>"""
        }

    /** The add field as on the phone, with the amount and aisle of a Shopping item or the group of a Checklist step. */
    private fun addForm(view: TasksView, project: Project): String {
        val hint = when (project.type) {
            ProjectType.TO_DO, ProjectType.DEVELOPMENT -> "Add a task"
            ProjectType.CHECKLIST -> checklistAddHint(project)
            else -> "Add to ${project.name}"
        }
        val extra = when (project.type) {
            ProjectType.SHOPPING -> {
                val aisles = ShoppingRules.aisles(project).joinToString("") { """<option value="${escape(it)}">${escape(it)}</option>""" }
                """<label class="vh" for="add-amount">Amount</label>""" +
                    """<input class="field amount" id="add-amount" name="amount" type="number" min="1" max="999" step="1" inputmode="numeric" placeholder="Amount">""" +
                    """<label class="vh" for="add-aisle">Aisle</label>""" +
                    """<select class="field" id="add-aisle" name="aisle"><option value="">No aisle</option>$aisles</select>"""
            }
            ProjectType.CHECKLIST -> if (project.groups.isEmpty()) {
                ""
            } else {
                val target = ChecklistRules.addTarget(project)
                val none = """<option value=""${if (target == null) " selected" else ""}>No group</option>"""
                val groups = project.groups.joinToString("") {
                    """<option value="${escape(it)}"${if (it == target) " selected" else ""}>${escape(it)}</option>"""
                }
                """<label class="vh" for="add-group">Group</label><select class="field" id="add-group" name="group">$none$groups</select>"""
            }
            else -> ""
        }
        return """<form class="add" method="post" action="${escape(view.actionHref(LanTasks.ADD_PATH, project))}">""" +
            """<label class="vh" for="add-text">${escape(hint)}</label>""" +
            """<input class="field" id="add-text" name="text" type="text" placeholder="${escape(hint)}" autocomplete="off" required>""" +
            """$extra<button class="btn filled" type="submit">Add</button></form>"""
    }

    /** One task: its tick box, its text, its date, done day or amount, and its ⋯ menu; or the edit field (31a). */
    private fun row(view: TasksView, project: Project, task: Task): String {
        val edit = view.editing
        if (edit != null && edit.taskId == task.id) return editRow(view, project, task, edit)
        val text = escape(task.text)
        val toDo = project.type == ProjectType.TO_DO
        val classes = listOfNotNull(
            if (task.isDone) "done" else null,
            if (toDo && !task.isDone && task.priority == TaskPriority.LOW) "low" else null,
        )
        val rowClass = if (classes.isEmpty()) "" else """ class="${classes.joinToString(" ")}""""
        val bang = if (toDo && !task.isDone) highMark(task) else ""
        val snapshot = view.snapshot
        val detail = when {
            toDo && task.isDone -> task.doneAt?.let { doneLabel(it, snapshot.calendar.today, snapshot.zone, snapshot.locale) }
            toDo -> dueLabel(task, snapshot.calendar, snapshot.locale)
            project.type == ProjectType.SHOPPING -> amountLabel(task.amount)
            else -> null
        }
        val menu = taskMenu(task, links = taskActions(view, project, task, dated = toDo && !task.isDone))
        return "<tr$rowClass><td class=\"c\">${tickBox(view, project, task)}</td><td class=\"n\">$bang$text</td>" +
            "<td class=\"d\">${detail?.let(::escape).orEmpty()}</td><td class=\"a\">$menu</td></tr>"
    }

    /** A box that ticks an open task or unticks (restores) a done one: a button, so it works without a script. */
    private fun tickBox(view: TasksView, project: Project, task: Task): String {
        val action = escape(view.actionHref(LanTasks.DONE_PATH, project, task.id))
        val next = if (task.isDone) "0" else "1"
        return """<form class="tick-form" method="post" action="$action"><input type="hidden" name="done" value="$next">""" +
            """<button class="tick" type="submit" role="checkbox" aria-checked="${task.isDone}" aria-label="${escape(task.text)}"></button></form>"""
    }

    private fun editRow(view: TasksView, project: Project, task: Task, edit: TaskEdit): String =
        """<tr class="editing"><td class="c"></td><td class="n" colspan="3">${taskEditForm(view, project, task, edit)}</td></tr>"""

    private fun dialogBlock(view: TasksView, project: Project, dialog: TasksDialog): String {
        val cancel = """<a class="btn plain" href="${escape(view.listHref(project))}">Cancel</a>"""
        val (heading, body) = when (dialog) {
            is TasksDialog.Date -> (if (dialog.task != null) "Due date" else "Date") to dateBody(view, project, dialog, cancel)
            is TasksDialog.Priority -> "Priority" to message(dialog.task.text) +
                """<form method="post" action="${escape(view.actionHref(LanTasks.PRIORITY_PATH, project, dialog.task.id))}">""" +
                TaskPriority.entries.joinToString("", prefix = """<div class="choice-list">""", postfix = "</div>") { priority ->
                    val classes = listOfNotNull(
                        "choice-btn",
                        if (priority == dialog.task.priority) "u" else null,
                        if (priority == TaskPriority.LOW) "low" else null,
                    ).joinToString(" ")
                    val current = if (priority == dialog.task.priority) """ aria-current="true"""" else ""
                    """<button class="$classes" type="submit" name="priority" value="${priority.storageId}"$current>""" +
                        """${escape(priority.choiceLabel())}</button>"""
                } + """<div class="actions">$cancel</div></form>"""
            is TasksDialog.Delete -> "Delete this task?" to message("\"${dialog.task.text}\" is deleted from the phone.") +
                confirm(view.actionHref(LanTasks.DELETE_PATH, project, dialog.task.id), "Delete", cancel)
            is TasksDialog.ClearChecked -> clearCheckedQuestion(dialog.count) to message(clearCheckedMessage(dialog.count)) +
                confirm(view.actionHref(LanTasks.CLEAR_CHECKED_PATH, project), "Clear", cancel)
            TasksDialog.Reset -> "Reset this checklist?" to
                message("Every step of \"${project.name}\" is unticked. Nothing is deleted.") +
                confirm(view.actionHref(LanTasks.RESET_PATH, project), "Reset", cancel)
            is TasksDialog.EpicEditor -> (if (dialog.epic == null) NEW_EPIC_TITLE else EDIT_EPIC_TITLE) to
                LanEpicPages.editor(project, dialog, cancel)
            is TasksDialog.DeleteEpic -> DELETE_EPIC_QUESTION to message(deleteEpicMessage(dialog.epic.name, dialog.taskCount)) +
                confirm(LanTasks.epicHref(LanTasks.EPIC_DELETE_PATH, project.id, dialog.epic.id), "Delete", cancel)
        }
        return """<div class="dialog" role="dialog" aria-modal="true" aria-labelledby="dialog-title" aria-describedby="dialog-message">""" +
            """<h2 id="dialog-title">${escape(heading)}</h2>$body</div>"""
    }

    /**
     * Screen 31c: Today, Tomorrow, Next Monday and No date save at once; a day of the month is picked first (a link
     * that comes back with `&pick=`), then the main button saves it. ‹ and › browse months with `&month=`.
     */
    private fun dateBody(view: TasksView, project: Project, dialog: TasksDialog.Date, cancel: String): String {
        val snapshot = view.snapshot
        val today = snapshot.calendar.today
        val locale = snapshot.locale
        val base = view.actionHref(LanTasks.DATE_PATH, project, dialog.task?.id)
        val save = escape(base)
        val chosen = currentDueDateChoice(dialog.current, today)
        val quick = DueDateChoice.entries.filter { it != DueDateChoice.PICK }.joinToString("") { choice ->
            val value = choice.dateFrom(today)?.toString().orEmpty()
            val classes = if (choice == chosen) "choice-btn u" else "choice-btn"
            val current = if (choice == chosen) """ aria-current="true"""" else ""
            """<button class="$classes" type="submit" name="date" value="$value"$current>${escape(choice.label)}</button>"""
        }
        val picked = dialog.picked ?: dialog.current
        val month = dialog.month
        val monthLink = { target: YearMonth -> escape("$base&month=$target") }
        val firstDay = snapshot.calendar.weekFields.firstDayOfWeek
        val letters = weekdayLetters(firstDay, locale).joinToString("") { """<span class="wd" aria-hidden="true">${escape(it)}</span>""" }
        val days = monthCells(month, firstDay).joinToString("") { day ->
            if (day == null) {
                "<span></span>"
            } else {
                val classes = listOfNotNull(if (day == today) "today" else null, if (day == picked) "sel" else null)
                val classAttr = if (classes.isEmpty()) "" else """ class="${classes.joinToString(" ")}""""
                val current = if (day == picked) """ aria-current="date"""" else ""
                """<a href="${escape("$base&month=$month&pick=$day")}"$classAttr$current aria-label="${escape(dayDescription(day, locale))}">""" +
                    "${day.dayOfMonth}</a>"
            }
        }
        val setLabel = picked?.let { setDateLabel(it, today, locale) } ?: "Set"
        val disabled = if (picked == null) " disabled" else ""
        return message(dialog.task?.text ?: project.name) +
            """<div class="date-pick"><form class="quick" method="post" action="$save">$quick</form>""" +
            """<div class="month"><nav class="cal-head" aria-label="Month">""" +
            """<a href="${monthLink(month.minusMonths(1))}" aria-label="Previous month">‹</a>""" +
            """<span>${escape(monthTitle(month, locale))}</span>""" +
            """<a href="${monthLink(month.plusMonths(1))}" aria-label="Next month">›</a></nav>""" +
            """<div class="cal">$letters$days</div></div></div>""" +
            """<form method="post" action="$save"><input type="hidden" name="date" value="${picked?.toString().orEmpty()}">""" +
            """<div class="actions">$cancel<button class="btn filled" type="submit"$disabled>${escape(setLabel)}</button></div></form>"""
    }

    private fun message(text: String) = """<p class="sub" id="dialog-message">${escape(text)}</p>"""

    private fun confirm(action: String, label: String, cancel: String): String =
        """<form method="post" action="${escape(action)}"><input type="hidden" name="confirm" value="1">""" +
            """<div class="actions">$cancel<button class="btn filled" type="submit">${escape(label)}</button></div></form>"""

    private fun projectTasks(view: TasksView, project: Project): List<Task> = view.snapshot.tasks.filter { it.projectId == project.id }
}

private fun links(items: List<Pair<String, String>>): String =
    items.joinToString("") { (label, href) -> """<a href="${escape(href)}">${escape(label)}</a>""" }

/** What a task's ⋯ menu links to: Edit, Set date and Priority when [dated], and Delete. */
internal fun taskActions(view: TasksView, project: Project, task: Task, dated: Boolean): List<Pair<String, String>> = buildList {
    add("Edit" to view.actionHref(LanTasks.EDIT_PATH, project, task.id))
    if (dated) {
        add("Set date" to view.actionHref(LanTasks.DATE_PATH, project, task.id))
        add("Priority" to view.actionHref(LanTasks.PRIORITY_PATH, project, task.id))
    }
    add("Delete" to view.actionHref(LanTasks.DELETE_PATH, project, task.id))
}

/** The ⋯ menu of [task]: [forms] that change it at once, if any, then [links]. */
internal fun taskMenu(task: Task, links: List<Pair<String, String>>, forms: String = ""): String =
    """<details class="menu"><summary aria-label="Actions for ${escape(task.text)}"><span aria-hidden="true">⋯</span></summary>""" +
        """<div class="menu-list">$forms${links(links)}</div></details>"""

/** The "!" before a High task's text; nothing for any other. */
internal fun highMark(task: Task): String = if (task.priority == TaskPriority.HIGH) {
    """<b class="bang" aria-hidden="true">!</b><span class="vh">High priority: </span>"""
} else {
    ""
}

/** The field [task]'s text is edited in, with Cancel and Save, and why a Save was refused. */
internal fun taskEditForm(view: TasksView, project: Project, task: Task, edit: TaskEdit): String {
    val invalid = if (edit.error != null) """ aria-invalid="true" aria-describedby="edit-msg"""" else ""
    val message = edit.error?.let { """<p class="msg" id="edit-msg" role="alert">${escape(it)}</p>""" }.orEmpty()
    val action = escape(view.actionHref(LanTasks.EDIT_PATH, project, task.id))
    return """<form class="edit" method="post" action="$action"><label class="vh" for="edit-text">Task</label>""" +
        """<input class="field" id="edit-text" name="text" type="text" value="${escape(edit.text)}" autocomplete="off" required autofocus$invalid>""" +
        """$message<div class="actions"><a class="btn plain" href="${escape(view.listHref(project))}">Cancel</a>""" +
        """<button class="btn filled" type="submit">Save</button></div></form>"""
}
