package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.data.tasks.HabitsSnapshot
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.data.tasks.TasksSnapshot
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitRules
import com.elvisgastelum.einklauncher.domain.tasks.BoardMove
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectRules
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import com.elvisgastelum.einklauncher.domain.tasks.checklist.ChecklistRules
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingData
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
import com.elvisgastelum.einklauncher.lan.http.HttpRequest
import com.elvisgastelum.einklauncher.lan.http.HttpResponse
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * The Tasks pages of the LAN site (screens 31 to 31e, with the project types of MVP-123): the list of one project at
 * `/tasks?project=`, its dialogs as GET pages that change nothing, and the POSTs that change it. [LanRouter] lets a
 * request in only with the PIN session and a known Host, and a POST only from this site ([LanRouter.writeAction]).
 *
 * - Ids come from the query (`project`, `task`, and `tab` for a To-do list); what is typed or picked comes from the
 *   form. A project or task that is not on the phone gets a 404 page; a task of another project counts as not there.
 * - Every change is one call of [TasksRepository] (one DataStore edit, under the phone's own rules), checked first
 *   against a fresh [TasksRepository.snapshot] with the phone's limits: text not blank, an amount of 1 to 999, a
 *   listed aisle or group, a real date, a known priority. Nothing is cached between requests.
 * - A Habit tracker shows its habits' days ([LanHabitPages]); a click on a day of this year up to today ticks or unticks
 *   it as the phone's month page does, and nothing else changes it from here.
 * - A Development project shows its board, its list or its Backlog screen ([LanBoardPages], MVP-137), kept by `view` and
 *   `epic` in every link. Its Epics page also makes, edits and deletes epics, and its Stats page only reads
 *   ([LanEpicPages], [LanStatsPages], MVP-138). Each change to one of its tasks or epics is checked again inside the
 *   edit that makes it, so a page the phone has moved on from changes nothing, or only the task or epic it names. It
 *   has no tick box and no timer here.
 * - A file that cannot be read shows a page saying so, never an empty list; a change the file cannot take (a full
 *   disk) shows a page saying so too, and nothing changes.
 */
internal class LanTasks(
    private val repository: TasksRepository,
    private val pages: LanPages,
    private val readTimeoutMs: Long = READ_TIMEOUT_MS,
) {
    /** One read of the tasks file; null when it cannot be read or does not answer within [timeoutMs]. */
    fun read(timeoutMs: Long = readTimeoutMs): TasksSnapshot? = runBlocking { withTimeoutOrNull(timeoutMs) { repository.snapshot() } }

    /** One read of the tasks file with its habits; null when it cannot be read or does not answer in time. */
    private fun readHabits(): HabitsSnapshot? = runBlocking { withTimeoutOrNull(readTimeoutMs) { repository.habitsSnapshot() } }

    /**
     * `GET /tasks`: the list of the project in `?project=`, or of the project Tasks opens on (as the phone); for a Habit
     * tracker, its habits in the view of `?view=`.
     */
    fun listPage(request: HttpRequest): HttpResponse = answer {
        val read = readHabits() ?: refuse(unreadable())
        val snapshot = read.tasks
        val tab = tabOf(request.query["tab"])
        val project = if ("project" in request.query) {
            projectOf(snapshot, request.query["project"])
        } else {
            ProjectRules.firstToOpen(snapshot.projects)
        }
        if (project?.type == ProjectType.HABIT_TRACKER) {
            return@answer HttpResponse.html(200, pages.habitsPage(HabitsView(read = read, project = project, mode = HabitsMode.of(request.query["view"]))))
        }
        if (project?.type == ProjectType.DEVELOPMENT) {
            return@answer HttpResponse.html(200, pages.tasksPage(placeOf(request, snapshot, project).view()))
        }
        HttpResponse.html(200, pages.tasksPage(TasksView(snapshot, project, tab)))
    }

    /** A dialog route's GET: the list behind the dialog, dimmed; or for Edit the list with the row as a field. */
    fun dialogPage(request: HttpRequest): HttpResponse = answer {
        val place = place(request)
        val view = place.view()
        val dialog: TasksDialog = when (request.path) {
            EDIT_PATH -> {
                val task = taskOf(request, place)
                return@answer HttpResponse.html(200, pages.tasksPage(place.editing(task, TaskEdit(task.id, task.text))))
            }
            DATE_PATH -> dateDialog(request, place)
            PRIORITY_PATH -> TasksDialog.Priority(datedTask(request, place, NO_PRIORITY))
            DELETE_PATH -> TasksDialog.Delete(taskOf(request, place))
            CLEAR_CHECKED_PATH -> {
                requireType(place, ProjectType.SHOPPING, NO_CLEAR_CHECKED)
                val checked = place.projectTasks.count { it.isDone }
                if (checked == 0) return@answer HttpResponse.redirect(place.listHref)
                TasksDialog.ClearChecked(checked)
            }
            RESET_PATH -> {
                requireType(place, ProjectType.CHECKLIST, NO_RESET)
                TasksDialog.Reset
            }
            EPIC_NEW_PATH -> {
                requireEpics(place)
                TasksDialog.EpicEditor(epic = null)
            }
            EPIC_EDIT_PATH -> epicOf(request, place).let { TasksDialog.EpicEditor(it, name = it.name, goal = it.goal.orEmpty()) }
            EPIC_DELETE_PATH -> {
                val epic = epicOf(request, place)
                TasksDialog.DeleteEpic(epic, taskCount = place.projectTasks.count { EpicRules.epicOf(it, place.project.epics) == epic })
            }
            else -> refuse(message(404, "Page not found.", "Open Tasks", TASKS_PATH))
        }
        HttpResponse.html(200, pages.tasksPage(view, dialog))
    }

    /** A write route's POST: one change, then back to the list (POST-redirect-GET). */
    fun write(request: HttpRequest): HttpResponse = answer {
        if (request.contentLength > MAX_FORM_BYTES) refuse(message(413, "The form is too large.", "Open Tasks", TASKS_PATH))
        val form = LanFileActions.readForm(request) ?: refuse(message(400, "The form could not be read.", "Open Tasks", TASKS_PATH))
        if (request.path == HABIT_DAY_PATH) return@answer fixDay(request, form)
        val place = place(request)
        // A board's forms always name a view and a list's never do, so a page left open while the phone made the project
        // a Development one, or another type, changes nothing.
        if ((place.board != null) != ("view" in request.query)) {
            refuse(message(409, TYPE_CHANGED, "Open ${place.project.name}", place.listHref))
        }
        when (request.path) {
            ADD_PATH -> add(request, place, form)
            MOVE_PATH -> move(request, place, form)
            DONE_PATH -> {
                if (place.board != null) refuse(badInput(place, NO_TICK))
                val task = taskOf(request, place)
                val done = when (form.single("done")) {
                    "1" -> true
                    "0" -> false
                    else -> refuse(badInput(place, "Tick or untick the task."))
                }
                store(place) { repository.setDone(task.id, done) }
            }
            EDIT_PATH -> {
                val task = taskOf(request, place)
                val typed = form.single("text").orEmpty()
                val text = TaskRules.normalizeText(typed) ?: refuse(
                    HttpResponse.html(
                        400,
                        pages.tasksPage(place.editing(task, TaskEdit(task.id, typed, EMPTY_TEXT))),
                    ),
                )
                change(request, place, task, onBoard = { TaskRules.setText(it, task.id, text) }) { repository.setText(task.id, text) }
            }
            DATE_PATH -> {
                val date = dateOf(place, form.single("date"))
                if ("task" in request.query) {
                    val task = datedTask(request, place, NO_DUE_DATE)
                    change(request, place, task, onBoard = { TaskRules.setDueDate(it, task.id, date) }) {
                        repository.setDueDate(task.id, date)
                    }
                } else {
                    requireType(place, ProjectType.CHECKLIST, NO_PROJECT_DATE)
                    store(place) { repository.setProjectDate(place.project.id, date) }
                }
            }
            PRIORITY_PATH -> {
                val task = datedTask(request, place, NO_PRIORITY)
                val raw = form.single("priority")
                val priority = TaskPriority.entries.firstOrNull { it.storageId == raw }
                    ?: refuse(badInput(place, "Pick High, Medium or Low."))
                change(request, place, task, onBoard = { TaskRules.setPriority(it, task.id, priority) }) {
                    repository.setPriority(task.id, priority)
                }
            }
            DELETE_PATH -> {
                val task = taskOf(request, place)
                change(request, place, task, onBoard = { TaskRules.delete(it, task.id) }) { repository.delete(task.id) }
            }
            CLEAR_CHECKED_PATH -> {
                requireType(place, ProjectType.SHOPPING, NO_CLEAR_CHECKED)
                store(place) { repository.clearChecked(place.project.id) }
            }
            RESET_PATH -> {
                requireType(place, ProjectType.CHECKLIST, NO_RESET)
                store(place) { repository.resetChecklist(place.project.id) }
            }
            EPIC_NEW_PATH, EPIC_EDIT_PATH -> saveEpic(request, place, form)
            EPIC_DELETE_PATH -> {
                val epic = epicOf(request, place)
                if (!store(place) { repository.deleteDevelopmentEpic(place.project.id, epic.id) }) nothingStored(request, place)
            }
            else -> refuse(message(404, "Page not found.", "Open Tasks", TASKS_PATH))
        }
        HttpResponse.redirect(place.listHref)
    }

    /**
     * Adds to the end of the list the way the phone's add field does for the project's type. The project is checked
     * again inside the edit: if the phone deleted it, or made it a type this add is not for, since this request's read,
     * nothing is added and the page says how the project is now. A Development project's task goes to To do, as drawn on
     * the board, and in the epic the page is filtered to, in the same edit; once that epic is gone nothing is added.
     */
    private fun add(request: HttpRequest, place: Place, form: LanFileActions.Form) {
        val text = TaskRules.normalizeText(form.single("text").orEmpty()) ?: refuse(badInput(place, EMPTY_TEXT))
        val project = place.project
        val shopping = project.type == ProjectType.SHOPPING
        val amount = if (shopping) amountOf(place, form.single("amount")) else null
        val aisle = if (shopping) aisleOf(place, form.single("aisle")) else null
        val group = if (project.type == ProjectType.CHECKLIST) groupOf(place, form.single("group")) else null
        // As on the phone: Today gives today's date, This week the week's last day, All none.
        val dueDate = if (project.type == ProjectType.TO_DO) place.snapshot.calendar.lastDueDate(place.tab) else null
        val onBoard = place.board != null
        val added = store(place) {
            repository.addIfProjectIs(
                types = if (onBoard) setOf(ProjectType.DEVELOPMENT) else LIST_TYPES,
                text = text,
                projectId = project.id,
                dueDate = dueDate,
                group = group,
                amount = amount,
                aisle = aisle,
                state = if (onBoard) DevelopmentState.TO_DO else null,
                epicId = place.board?.epic?.id,
            )
        }
        if (added == null) nothingStored(request, place)
    }

    /**
     * New epic, or Edit epic of the one in `?epic=`, with the phone's rules: the name is trimmed and may repeat another's,
     * and a blank goal is none. A blank name shows the dialog again with what was typed.
     */
    private fun saveEpic(request: HttpRequest, place: Place, form: LanFileActions.Form) {
        requireEpics(place)
        val epic = if (request.path == EPIC_EDIT_PATH) epicOf(request, place) else null
        val name = form.single("name").orEmpty()
        // A browser sends a text area's line breaks as two characters; the phone stores one.
        val goal = form.single("goal").orEmpty().replace("\r\n", "\n")
        if (EpicRules.normalizeName(name) == null) {
            val dialog = TasksDialog.EpicEditor(epic, name = name, goal = goal, error = EMPTY_EPIC_NAME)
            refuse(HttpResponse.html(400, pages.tasksPage(place.view(), dialog)))
        }
        val project = place.project.id
        val saved = store(place) {
            if (epic == null) {
                repository.createDevelopmentEpic(project, name = name, goal = goal) != null
            } else {
                repository.editDevelopmentEpic(project, id = epic.id, name = name, goal = goal)
            }
        }
        if (!saved) nothingStored(request, place)
    }

    /**
     * `POST /tasks/move?project=&task=`: moves a Development task to the column `state` from `from`, the one its page
     * showed it in, and next to the tasks `before` (right above it) or `after` (right below it) when the form names them.
     * A drop and every move in a ⋯ menu send this; the place is decided by those ids, never by a position, in the same
     * edit as the state ([TasksRepository.moveOnBoard]). It never starts a timer.
     */
    private fun move(request: HttpRequest, place: Place, form: LanFileActions.Form) {
        requireType(place, ProjectType.DEVELOPMENT, NO_MOVE)
        val task = taskOf(request, place)
        val state = { key: String ->
            DevelopmentState.fromStorageId(form.single(key)) ?: refuse(badInput(place, "Pick a state for the task."))
        }
        val neighbour = { key: String ->
            form.single(key)?.takeIf { it.isNotEmpty() }?.let { idOf(it) ?: refuse(badInput(place, "That place couldn't be read.")) }
        }
        val move = BoardMove(
            taskId = task.id,
            from = state("from"),
            to = state("state"),
            before = neighbour("before"),
            after = neighbour("after"),
        )
        if (!store(place) { repository.moveOnBoard(place.project.id, move) }) nothingStored(request, place)
    }

    /**
     * One change to [task]: [onBoard] for a Development project's, made only while it is still that project's
     * ([TasksRepository.changeDevelopmentTask]), or [onList] for any other type's.
     */
    private fun change(
        request: HttpRequest,
        place: Place,
        task: Task,
        onBoard: (List<Task>) -> List<Task>,
        onList: suspend () -> Unit,
    ) {
        if (place.board == null) return store(place) { onList() }
        if (!store(place) { repository.changeDevelopmentTask(place.project.id, task.id, onBoard) }) nothingStored(request, place)
    }

    /**
     * An edit found the file changed since this request's read and stored nothing: a fresh read refuses with the page that
     * says how it is now (the project, epic or task is gone, or the project's type changed), or the board moved on.
     */
    private fun nothingStored(request: HttpRequest, place: Place): Nothing {
        val now = this.place(request)
        if (now.project.type != place.project.type) refuse(message(409, TYPE_CHANGED, "Open ${now.project.name}", now.listHref))
        if (request.path in EPIC_ROUTES) {
            if (request.path != EPIC_NEW_PATH) epicOf(request, now)
            refuse(message(409, EPICS_CHANGED, "Open ${now.project.name}", now.listHref))
        }
        if ("task" in request.query) taskOf(request, now)
        refuse(message(409, BOARD_CHANGED, "Open ${now.project.name}", now.listHref))
    }

    /**
     * `POST /tasks/habit-day?project=&habit=`: a click on a day of the habit's squares does what a tap on the phone's month
     * page does ([TasksRepository.fixHabitDay]). Only a day of this year up to today can be fixed; any other day, or a
     * habit that is not the Habit tracker's, stores nothing. The habit and its project are checked again inside the edit.
     */
    private fun fixDay(request: HttpRequest, form: LanFileActions.Form): HttpResponse {
        val (place, habits) = habitPlace(request)
        val habit = habitOf(request, place, habits)
        val today = place.snapshot.calendar.today
        val date = form.single("date")?.let(::parseDate) ?: refuse(badInput(place, "That day couldn't be read."))
        if (date.isAfter(today)) refuse(badInput(place, "A future day can't be ticked."))
        if (date.year != today.year) refuse(badInput(place, "Only the days of ${today.year} can be ticked here."))
        val fixed = store(place) { repository.fixHabitDayIn(projectId = place.project.id, id = habit.id, date = date) }
        if (!fixed) {
            // A fresh read refuses with the 404 (project or habit gone) or 400 (no longer a Habit tracker) page.
            val (now, nowHabits) = habitPlace(request)
            habitOf(request, now, nowHabits)
            refuse(message(status = 404, text = HABIT_GONE, linkLabel = "Open ${place.project.name}", linkHref = place.listHref))
        }
        return HttpResponse.redirect(habitsHref(place.project.id, HabitsMode.of(request.query["view"])))
    }

    /** The Habit tracker of the request with its habits in list order; any other project is refused. */
    private fun habitPlace(request: HttpRequest): Pair<Place, List<Habit>> {
        val read = readHabits() ?: refuse(unreadable())
        val project = projectOf(read.tasks, request.query["project"])
        val place = Place(snapshot = read.tasks, project = project, tab = TaskFilter.ALL)
        if (project.type != ProjectType.HABIT_TRACKER) refuse(badInput(place, "Only a Habit tracker has habits."))
        return place to HabitRules.ofProject(read.habits, project.id)
    }

    /** The habit in `?habit=`, which must be one of the project's own. */
    private fun habitOf(request: HttpRequest, place: Place, habits: List<Habit>): Habit {
        val id = idOf(request.query["habit"])
        return habits.firstOrNull { it.id == id }
            ?: refuse(message(status = 404, text = HABIT_GONE, linkLabel = "Open ${place.project.name}", linkHref = place.listHref))
    }

    /** The Due date dialog of a To-do or Development task (`?task=`), or the date of a Checklist (no task). */
    private fun dateDialog(request: HttpRequest, place: Place): TasksDialog.Date {
        val task = if ("task" in request.query) datedTask(request, place, NO_DUE_DATE) else null
        if (task == null) requireType(place, ProjectType.CHECKLIST, NO_PROJECT_DATE)
        val current = if (task != null) task.dueDate else place.project.date
        // A picked day or a browsed month that does not read is left out, as if it had not been sent.
        val picked = request.query["pick"]?.let(::parseDate)
        val month = request.query["month"]?.let(::parseMonth)
            ?: (picked ?: current ?: place.snapshot.calendar.today).let(YearMonth::from)
        return TasksDialog.Date(task, current, month, picked)
    }

    private fun place(request: HttpRequest): Place {
        val snapshot = read() ?: refuse(unreadable())
        val project = projectOf(snapshot, request.query["project"])
        if (project.type !in COMPUTER_TYPES) {
            refuse(message(403, phoneOnlyNote(project.type), "Open ${project.name}", listHref(project.id)))
        }
        return placeOf(request, snapshot, project)
    }

    /** [project] as the request shows it: on its tab, or for a Development project in its view and epic, which must exist. */
    private fun placeOf(request: HttpRequest, snapshot: TasksSnapshot, project: Project): Place {
        if (project.type != ProjectType.DEVELOPMENT) return Place(snapshot, project, tabOf(request.query["tab"]))
        // The epic dialogs are over the Epics page, whatever view is named; there `epic` is theirs, not a filter.
        val mode = if (request.path in EPIC_ROUTES) BoardMode.EPICS else BoardMode.of(request.query["view"])
        val epic = if (mode.filtered && "epic" in request.query) epicIn(project, request, backTo = listHref(project.id)) else null
        val board = BoardView(mode = mode, epic = epic, now = repository.now(), stats = LanStatsPages.tabOf(request.query["by"]))
        return Place(snapshot, project, TaskFilter.ALL, board)
    }

    private fun projectOf(snapshot: TasksSnapshot, raw: String?): Project {
        val id = idOf(raw)
        return snapshot.projects.firstOrNull { it.id == id }
            ?: refuse(message(404, "This project is no longer on the phone.", "Open Tasks", TASKS_PATH))
    }

    /** The epic in `?epic=`, which must be one of [project]'s own; [backTo] is where the refusal's link goes. */
    private fun epicIn(project: Project, request: HttpRequest, backTo: String): Epic {
        val id = idOf(request.query["epic"])
        return project.epics.firstOrNull { it.id == id }
            ?: refuse(message(404, "This epic is no longer on the phone.", "Open ${project.name}", backTo))
    }

    /** The epic an Edit or Delete dialog is about. */
    private fun epicOf(request: HttpRequest, place: Place): Epic {
        requireEpics(place)
        return epicIn(place.project, request, backTo = place.listHref)
    }

    private fun requireEpics(place: Place) {
        if (place.board == null) refuse(message(404, NO_EPICS, "Open ${place.project.name}", place.listHref))
    }

    /** The task in `?task=`, which must be one of the project's own. */
    private fun taskOf(request: HttpRequest, place: Place): Task {
        val id = idOf(request.query["task"])
        return place.projectTasks.firstOrNull { it.id == id }
            ?: refuse(message(404, "This task is no longer on the phone.", "Open ${place.project.name}", place.listHref))
    }

    /** The task in `?task=` of a project whose tasks have a due date and a priority: To-do or Development. */
    private fun datedTask(request: HttpRequest, place: Place, refusal: String): Task {
        if (place.board == null) requireType(place, ProjectType.TO_DO, refusal)
        return taskOf(request, place)
    }

    private fun requireType(place: Place, type: ProjectType, refusal: String) {
        if (place.project.type != type) refuse(badInput(place, refusal))
    }

    /** Blank is no amount; anything else must be a whole number from 1 to 999, as the phone's amount picker. */
    private fun amountOf(place: Place, raw: String?): Int? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        val amount = value.takeIf { it.length <= MAX_AMOUNT_DIGITS && it.all { c -> c in '0'..'9' } }?.toInt()
        return ShoppingRules.normalizeAmount(amount)
            ?: refuse(badInput(place, "The amount must be a number from 1 to ${ShoppingData.MAX_AMOUNT}."))
    }

    /** Blank is no aisle; anything else must be one of the list's aisles, stored with the list's spelling. */
    private fun aisleOf(place: Place, raw: String?): String? {
        val value = ShoppingRules.normalizeAisle(raw) ?: return null
        return ShoppingRules.aisles(place.project).firstOrNull { it.equals(value, ignoreCase = true) }
            ?: refuse(badInput(place, "That aisle isn't on this list."))
    }

    /** No field is the group steps go to on the phone; blank is no group; else one of the Checklist's groups. */
    private fun groupOf(place: Place, raw: String?): String? {
        if (raw == null) return ChecklistRules.addTarget(place.project)
        val value = raw.trim().takeIf { it.isNotEmpty() } ?: return null
        return place.project.groups.firstOrNull { it.equals(value, ignoreCase = true) }
            ?: refuse(badInput(place, "That group isn't in this checklist."))
    }

    /** Blank is No date; anything else must be a real day written as 2026-12-31. */
    private fun dateOf(place: Place, raw: String?): LocalDate? {
        if (raw == null) refuse(badInput(place, "Pick a date."))
        if (raw.isEmpty()) return null
        return parseDate(raw) ?: refuse(badInput(place, "That date couldn't be read."))
    }

    private fun badInput(place: Place, text: String) = message(400, text, "Open ${place.project.name}", place.listHref)

    private fun unreadable() = message(503, "Tasks can't be read on the phone right now. Try again in a moment.", "Try again", TASKS_PATH)

    private fun message(status: Int, text: String, linkLabel: String, linkHref: String) =
        HttpResponse.html(status, pages.messagePage(text, linkLabel, linkHref))

    /**
     * Runs one repository change on this connection's thread. A file that cannot take it (a full disk) changes
     * nothing, and the computer gets a page that says so instead of a dropped connection.
     */
    private fun <T> store(place: Place, change: suspend () -> T): T = try {
        runBlocking { change() }
    } catch (e: IOException) {
        refuse(message(503, "Tasks can't be saved on the phone right now. Try again in a moment.", "Open ${place.project.name}", place.listHref))
    }

    /** One project of the request, with its tasks; a Development project's [board] says which of its pages. */
    private class Place(val snapshot: TasksSnapshot, val project: Project, val tab: TaskFilter, val board: BoardView? = null) {
        val projectTasks: List<Task> = snapshot.tasks.filter { it.projectId == project.id }
        val listHref: String get() = listHref(project.id, tab, board?.place)

        fun view() = TasksView(snapshot, project, tab, board = board)

        /**
         * The page with the row or card of [task] as a field. A Development task the phone moved to or from the Backlog, or
         * out of the epic, since the page was drawn is edited on the page that shows it now.
         */
        fun editing(task: Task, edit: TaskEdit): TasksView {
            val shown = board?.let {
                val inBacklog = DevelopmentStateRules.stateOf(task) == DevelopmentState.BACKLOG
                val mode = when {
                    inBacklog -> BoardMode.BACKLOG
                    it.mode == BoardMode.LIST -> BoardMode.LIST
                    else -> BoardMode.BOARD
                }
                it.copy(mode = mode, epic = it.epic?.takeIf { epic -> EpicRules.epicOf(task, project.epics) == epic })
            }
            return view().copy(editing = edit, board = shown)
        }
    }

    /** The answer a check gave up with; [answer] turns it back into that answer. */
    private class Refusal(val response: HttpResponse) : RuntimeException() {
        override fun fillInStackTrace(): Throwable = this
    }

    private inline fun answer(block: () -> HttpResponse): HttpResponse = try {
        block()
    } catch (refusal: Refusal) {
        refusal.response
    }

    private fun refuse(response: HttpResponse): Nothing = throw Refusal(response)

    companion object {
        const val TASKS_PATH = LanPages.TASKS_PATH
        const val ADD_PATH = "/tasks/add"
        const val DONE_PATH = "/tasks/done"
        const val EDIT_PATH = "/tasks/edit"
        const val DATE_PATH = "/tasks/date"
        const val PRIORITY_PATH = "/tasks/priority"
        const val DELETE_PATH = "/tasks/delete"
        const val CLEAR_CHECKED_PATH = "/tasks/clear-checked"
        const val RESET_PATH = "/tasks/reset"
        const val HABIT_DAY_PATH = "/tasks/habit-day"
        const val MOVE_PATH = "/tasks/move"
        const val EPIC_NEW_PATH = "/tasks/epic-new"
        const val EPIC_EDIT_PATH = "/tasks/epic-edit"
        const val EPIC_DELETE_PATH = "/tasks/epic-delete"

        /** The dialogs of the Epics page (MVP-138). */
        private val EPIC_ROUTES = setOf(EPIC_NEW_PATH, EPIC_EDIT_PATH, EPIC_DELETE_PATH)

        /** GET pages that only show a dialog (or the edit field); a POST to the same address saves it. */
        val DIALOG_ROUTES = setOf(EDIT_PATH, DATE_PATH, PRIORITY_PATH, DELETE_PATH, CLEAR_CHECKED_PATH, RESET_PATH) + EPIC_ROUTES

        /** Every route that changes tasks: the dialogs' POSTs, Add, the tick box, a habit's day, and a board's moves. */
        val WRITE_ROUTES = DIALOG_ROUTES + ADD_PATH + DONE_PATH + HABIT_DAY_PATH + MOVE_PATH

        /** The types the computer shows as plain lists. */
        val LIST_TYPES = setOf(ProjectType.SIMPLE_LIST, ProjectType.SHOPPING, ProjectType.CHECKLIST, ProjectType.TO_DO)

        /** The types whose tasks the computer may change: the lists and Development projects; Habit tracker is not one. */
        val COMPUTER_TYPES = LIST_TYPES + ProjectType.DEVELOPMENT

        /** Room for a long task (several thousand characters once encoded) and the other fields. */
        const val MAX_FORM_BYTES = 16 * 1024L
        private const val READ_TIMEOUT_MS = 5_000L
        private const val MAX_AMOUNT_DIGITS = 3
        private const val MAX_ID_DIGITS = 18
        private const val EMPTY_TEXT = "Type the task first."
        private const val NO_DUE_DATE = "Only To-do tasks have a due date."
        private const val NO_PRIORITY = "Only To-do tasks have a priority."
        private const val NO_PROJECT_DATE = "Only a Checklist has a date."
        private const val NO_CLEAR_CHECKED = "Only a Shopping list has Clear checked."
        private const val NO_RESET = "Only a Checklist has Reset."
        private const val NO_TICK = "Move a Development task to another state instead."
        private const val NO_MOVE = "Only Development tasks move between states."
        private const val TYPE_CHANGED = "This project's type changed on the phone, so nothing was changed."
        private const val BOARD_CHANGED = "The board changed on the phone, so nothing was moved. Open it again."
        private const val NO_EPICS = "Only Development projects have epics."
        private const val EMPTY_EPIC_NAME = "Type the name first."
        private const val EPICS_CHANGED = "The epics changed on the phone, so nothing was changed. Open them again."
        private const val HABIT_GONE = "This habit is no longer on the phone."

        /** What the computer says of a project whose tasks it does not change: a Habit tracker changes only by its days. */
        fun phoneOnlyNote(type: ProjectType): String = when (type) {
            ProjectType.HABIT_TRACKER -> "Habit trackers have no tasks to change here."
            else -> "This project opens on the phone for now."
        }

        /** `?tab=`: `today` and `week` (design 31); anything else, or none, is All. */
        fun tabOf(raw: String?): TaskFilter = when (raw) {
            "today" -> TaskFilter.TODAY
            "week" -> TaskFilter.THIS_WEEK
            else -> TaskFilter.ALL
        }

        private fun tabParam(tab: TaskFilter): String? = when (tab) {
            TaskFilter.TODAY -> "today"
            TaskFilter.THIS_WEEK -> "week"
            else -> null
        }

        /** Only plain digits name an id: no sign, space or leading `+`. */
        fun idOf(raw: String?): Long? =
            raw?.takeIf { it.length in 1..MAX_ID_DIGITS && it.all { c -> c in '0'..'9' } }?.toLong()

        /**
         * `/tasks?project=3&tab=today`, or a Development project's `&view=list&epic=2`; every part is digits or a fixed
         * word, so nothing needs encoding.
         */
        fun listHref(projectId: Long, tab: TaskFilter = TaskFilter.ALL, board: BoardPlace? = null): String =
            "$TASKS_PATH?project=$projectId" + tabParam(tab)?.let { "&tab=$it" }.orEmpty() + board?.query.orEmpty()

        /** A Habit tracker's page in [mode]: `/tasks?project=3`, `&view=month` or `&view=list`. */
        fun habitsHref(projectId: Long, mode: HabitsMode): String = listHref(projectId) + mode.param?.let { "&view=$it" }.orEmpty()

        /** Where a click on a day of [habitId] goes, back to [mode] after the fix. */
        fun habitDayHref(projectId: Long, habitId: Long, mode: HabitsMode): String =
            "$HABIT_DAY_PATH?project=$projectId&habit=$habitId" + mode.param?.let { "&view=$it" }.orEmpty()

        /** A dialog or write route of [projectId], for [taskId] when it is about one task. */
        fun actionHref(
            route: String,
            projectId: Long,
            tab: TaskFilter = TaskFilter.ALL,
            taskId: Long? = null,
            board: BoardPlace? = null,
        ): String = "$route?project=$projectId" + taskId?.let { "&task=$it" }.orEmpty() +
            tabParam(tab)?.let { "&tab=$it" }.orEmpty() + board?.actionQuery.orEmpty()

        /** A dialog of the Epics page of [projectId], for [epicId] when it is about one epic; it names its view as a board's do. */
        fun epicHref(route: String, projectId: Long, epicId: Long? = null): String =
            actionHref(route, projectId, board = BoardPlace(BoardMode.EPICS)) + epicId?.let { "&epic=$it" }.orEmpty()

        /**
         * Where a POST sent after the session ended goes back to: its project's list when `?project=` is an id,
         * else `/tasks`. Built from the parsed ids and words, never from the raw query. A board's view and epic are kept;
         * a habit's day goes back to its year, as its `view` is not a board's.
         */
        fun signedOutHref(request: HttpRequest): String {
            val project = idOf(request.query["project"]) ?: return TASKS_PATH
            val board = BoardPlace(mode = BoardMode.of(request.query["view"]), epicId = idOf(request.query["epic"]))
            return listHref(project, tabOf(request.query["tab"]), board.takeIf { request.path != HABIT_DAY_PATH })
        }

        fun parseDate(raw: String): LocalDate? = try {
            if (raw.length == ISO_DATE_LENGTH) LocalDate.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE) else null
        } catch (e: DateTimeParseException) {
            null
        }

        private fun parseMonth(raw: String): YearMonth? = try {
            if (raw.length == ISO_MONTH_LENGTH) YearMonth.parse(raw) else null
        } catch (e: DateTimeParseException) {
            null
        }

        private const val ISO_DATE_LENGTH = 10
        private const val ISO_MONTH_LENGTH = 7
    }
}
