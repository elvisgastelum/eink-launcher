package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import com.elvisgastelum.einklauncher.domain.habits.HabitRules
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.tasks.AutoClear
import com.elvisgastelum.einklauncher.domain.tasks.AutoClearDelay
import com.elvisgastelum.einklauncher.domain.tasks.BoardMove
import com.elvisgastelum.einklauncher.domain.tasks.BoardRules
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentStateRules
import com.elvisgastelum.einklauncher.domain.tasks.EffortRules
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectRules
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.StateChange
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import com.elvisgastelum.einklauncher.domain.tasks.TimerRules
import com.elvisgastelum.einklauncher.domain.tasks.checklist.ChecklistRules
import com.elvisgastelum.einklauncher.domain.tasks.shopping.BoughtItem
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Every project, every task and the auto clear setting, in their own DataStore file ([TasksDataStore]).
 * Stored keys are stable ([TasksKeys]): `store_version` (int), `projects` (JSON, see ProjectCodec; a Shopping project
 * may hold its aisles and history, see ShoppingCodec), `project_tasks` (JSON, see TaskCodec; a Shopping item may hold
 * an amount and an aisle), `next_id` (long), `next_project_id` (long), `auto_clear` (boolean), `auto_clear_days` (int),
 * `last_tab` (string, a TaskFilter storage id). The task list from before projects (`format_version`, `tasks`) is read
 * only by the [InboxMove] the store runs first, and never written. Malformed stored values decode to defaults.
 * A Checklist's date, groups and group used last are optional fields of its project entry, and a step's group one of
 * its task entry (see ChecklistCodec): written only when set, kept under every type, gone with the project's delete.
 * The task flows below show every task of every project. Home and the LAN hub read only [counts], which counts the
 * tasks of To-do and Development projects ([TaskRules.countedTasks]) and the habits left today; auto clear still
 * clears only the tasks of To-do projects ([TaskRules.toDoTasks]).
 * A Development project's epics are optional fields of its project entry (`epics`, `nextEpic`), and a task's epic one of
 * its task entry (`epic`; see EpicCodec): written only when set, and kept under every type.
 * Habit tracker projects keep their habits and every day of their history under the optional `habits`, `habit_history`
 * and `next_habit_id` ([habits], [habitHistory]); a file without them has no habits.
 * [clock] gives "now" for done times and auto clear; [zone] and [locale] give "today" and the week rule;
 * they are read on every use, and the date-based flows re-check them at least once a minute.
 */
class TasksRepository(
    private val dataStore: DataStore<Preferences>,
    private val clock: Clock = Clock.systemUTC(),
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val locale: () -> Locale = { Locale.getDefault() },
) {
    // A read failure must not crash the screen: show defaults once, then keep retrying with
    // backoff so long-lived collectors pick up the real values when the file is readable again.
    private val preferences: Flow<Preferences> = dataStore.data.retryWhen { error, attempt ->
        if (error !is IOException) return@retryWhen false
        if (attempt == 0L) emit(emptyPreferences())
        delay((READ_RETRY_BASE_MS shl attempt.coerceAtMost(5L).toInt()).coerceAtMost(READ_RETRY_MAX_MS))
        true
    }

    /** Every project, in stored order. */
    val projects: Flow<List<Project>> = preferences.map(::readProjects).distinctUntilChanged()

    /** Every task, open and done, in stored order. */
    val tasks: Flow<List<Task>> = preferences.map(::readTasks).distinctUntilChanged()

    /** Every habit, in stored order. */
    val habits: Flow<List<Habit>> = preferences.map(::readHabits).distinctUntilChanged()

    /** Every habit's count per day. */
    val habitHistory: Flow<HabitHistory> =
        preferences.map { HabitHistoryCodec.decode(it[TasksKeys.HABIT_HISTORY]) }.distinctUntilChanged()

    /** The id of every stored project entry, readable or not, which [counts] needs to tell a missing project apart. */
    private val storedProjectIds: Flow<Set<Long>> = preferences.map(::readStoredProjectIds).distinctUntilChanged()

    /** Done tasks, newest done first. */
    val doneTasks: Flow<List<Task>> = tasks.map(TaskRules::sortedDone).distinctUntilChanged()

    val autoClear: Flow<AutoClear> = preferences.map(::readAutoClear).distinctUntilChanged()

    /** The Tasks tab used last; ALL until one is chosen. An unknown stored id reads as ALL. */
    val lastTab: Flow<TaskFilter> =
        preferences.map { TaskFilter.fromStorageId(it[TasksKeys.LAST_TAB]) ?: TaskFilter.ALL }.distinctUntilChanged()

    /** Today's calendar; emits now and whenever the date or week changes (checked at each local midnight and at least once a minute) while collected. */
    val calendars: Flow<TaskCalendar> = flow {
        while (true) {
            val zone = zone()
            val calendar = TaskCalendar.of(clock, zone, locale())
            emit(calendar)
            val nextDay = calendar.today.plusDays(1).atStartOfDay(zone).toInstant()
            delay(Duration.between(clock.instant(), nextDay).toMillis().coerceIn(1L, MAX_TICK_MS))
        }
    }.distinctUntilChanged { old, new -> old.today == new.today && old.endOfWeek == new.endOfWeek }

    /**
     * Open tasks for [filter] in list order (ALL gives the whole open list).
     * Re-evaluated when the tasks change and at each local midnight.
     */
    fun openTasks(filter: TaskFilter): Flow<List<Task>> =
        combine(tasks, calendars) { list, _ -> calendar().openTasks(list, filter) }.distinctUntilChanged()

    /**
     * Open task count per filter for the home indicator and the LAN hub: the tasks of To-do and Development projects
     * ([TaskRules.countedTasks]), plus the habits of Habit tracker projects left today ([TaskCounts.habitsLeft]). Auto
     * clear still clears only To-do tasks. Re-evaluated when the tasks, projects, habits or their history change and at
     * each local midnight.
     */
    val counts: Flow<TaskCounts> = combine(
        combine(tasks, projects, storedProjectIds) { list, projects, storedIds -> Triple(list, projects, storedIds) },
        combine(habits, habitHistory) { habits, history -> habits to history },
        calendars,
    ) { (list, projects, storedIds), (habits, history), _ ->
        val calendar = calendar()
        calendar.counts(TaskRules.countedTasks(list, projects, storedIds)).copy(
            habitsLeft = HabitStats.leftToday(HabitRules.inHabitTrackers(habits, projects), history, calendar),
        )
    }.distinctUntilChanged()

    /** Today and the week rule from the injected clock, zone and locale. */
    fun calendar(): TaskCalendar = TaskCalendar.of(clock, zone(), locale())

    /**
     * Adds a Medium task to [projectId] at the end of the list; returns its id, or null for blank text (nothing stored).
     * The Today tab passes today's date; a Development project passes the new task's [state]; a Checklist passes the
     * [group] its step goes in; a Shopping suggestion passes the [amount] and [aisle] it remembers; an epic's Backlog page
     * passes its [epicId], which is stored only if the project still lists that epic when the edit runs.
     */
    suspend fun add(
        text: String,
        dueDate: LocalDate? = null,
        projectId: Long = Project.INBOX_ID,
        state: DevelopmentState? = null,
        group: String? = null,
        amount: Int? = null,
        aisle: String? = null,
        epicId: Long? = null,
    ): Long? {
        if (TaskRules.normalizeText(text) == null) return null
        var added = 0L
        dataStore.edit { prefs ->
            added = addIn(
                prefs,
                text,
                dueDate,
                projectId,
                state = state,
                group = group,
                amount = amount,
                aisle = aisle,
                epicId = epicId,
            )
        }
        return added
    }

    /** [add]'s write, inside an edit that is already open; returns the new task's id. */
    private fun addIn(
        prefs: MutablePreferences,
        text: String,
        dueDate: LocalDate?,
        projectId: Long,
        state: DevelopmentState?,
        group: String?,
        amount: Int?,
        aisle: String?,
        epicId: Long? = null,
    ): Long {
        val current = readTasks(prefs)
        // Ids are never reused, even after deleting the newest task.
        val id = maxOf(prefs[TasksKeys.NEXT_ID] ?: 1L, (current.maxOfOrNull { it.id } ?: 0L) + 1)
        val next = TaskRules.add(current, id, text, dueDate, projectId, state = state, group = group)
        // Shopping (MVP-132).
        val shopped = ShoppingRules.setAisle(ShoppingRules.setAmount(next, id, amount), id, aisle)
        // Epics (MVP-131).
        val grouped = if (epicId == null) shopped else EpicRules.setEpic(shopped, readProjects(prefs), id = id, epicId = epicId)
        writeTasks(prefs, grouped)
        prefs[TasksKeys.NEXT_ID] = id + 1
        return id
    }

    /**
     * Makes a project named [name] (trimmed) of [type] after the last one, stamped with the clock's time; returns its id,
     * or null for a blank name (nothing stored). Ids are never given twice ([ProjectRules.nextId]).
     */
    suspend fun createProject(name: String, type: ProjectType): Long? {
        if (ProjectRules.normalizeName(name) == null) return null
        val now = clock.instant()
        var created = 0L
        dataStore.edit { prefs ->
            val stored = prefs[TasksKeys.PROJECTS]
            val projects = readProjects(prefs)
            // Above the ids of stored entries this build cannot read too, so a newer build's project keeps its own.
            val storedNext = listOfNotNull(prefs[TasksKeys.NEXT_PROJECT_ID], ProjectCodec.storedIds(stored).maxOrNull()?.plus(1))
                .maxOrNull()
            val id = ProjectRules.nextId(projects, readTasks(prefs), storedNext)
            prefs[TasksKeys.PROJECTS] = ProjectCodec.encodeOver(stored, ProjectRules.create(projects, id, name, type, now))
            prefs[TasksKeys.NEXT_PROJECT_ID] = id + 1
            created = id
        }
        return created
    }

    /** A blank name changes nothing. */
    suspend fun renameProject(id: Long, name: String) = updateProjects { ProjectRules.rename(it, id, name) }

    /** Changes only the type: every task of the project keeps every stored field, so changing back shows them again. */
    suspend fun setProjectType(id: Long, type: ProjectType) = updateProjects { ProjectRules.setType(it, id, type) }

    /**
     * Project writes keep every stored project entry this build cannot read ([ProjectCodec.encodeOver]).
     *
     * Deletes the project [id] and every task and habit in it, open and done, with the habits' history and all the
     * project entry holds (a Shopping list's aisles and history included), in one edit; an unknown id changes nothing. The
     * other keys stay as they are: `store_version` and the old keys from before projects included, so deleting the
     * last project leaves an empty list (`[]`) and the Inbox move never runs again.
     */
    suspend fun deleteProject(id: Long) {
        dataStore.edit { prefs ->
            val projects = readProjects(prefs)
            if (projects.none { it.id == id }) return@edit
            prefs[TasksKeys.PROJECTS] = ProjectCodec.encodeOver(prefs[TasksKeys.PROJECTS], ProjectRules.delete(projects, id))
            val tasks = readTasks(prefs)
            val next = TaskRules.deleteProject(tasks, id)
            if (next != tasks) writeTasks(prefs, next)
            // Habit tracker (MVP-134): its habits and their history go in the same edit.
            deleteHabitsOf(prefs, id)
        }
    }

    // Checklist (MVP-133): the project's one date and groups, and Reset. Each is one edit ([ChecklistRules]).

    /** Sets or, with null, clears the one date of the checklist [id]. */
    suspend fun setProjectDate(id: Long, date: LocalDate?) = updateProjects { ChecklistRules.setDate(it, id, date) }

    /** Adds the group [name] after the last one of the checklist [id], or finds it, and makes it the group used last. */
    suspend fun addGroup(id: Long, name: String) = updateProjects { ChecklistRules.addGroup(it, id, name) }

    /** Makes the group [name] of the checklist [id] the group used last, which Add puts the next step in. */
    suspend fun useGroup(id: Long, name: String) = updateProjects { ChecklistRules.useGroup(it, id, name) }

    /** Reset: unticks every step of the checklist [projectId]; nothing is deleted. */
    suspend fun resetChecklist(projectId: Long) = update { ChecklistRules.reset(it, projectId) }

    suspend fun setText(id: Long, text: String) = update { TaskRules.setText(it, id, text) }

    // Development project states (MVP-127).

    /**
     * Moves a Development task to [state] in one edit ([DevelopmentStateRules.setState]: Done stamps the clock's instant,
     * any other state clears the done time). Returns what [undoState] needs, or null when nothing changed: the task is
     * gone or already shows [state].
     */
    suspend fun setState(id: Long, state: DevelopmentState): StateChange? {
        val now = clock.instant()
        var change: StateChange? = null
        dataStore.edit { prefs ->
            val current = readTasks(prefs)
            change = DevelopmentStateRules.change(current, id, state) ?: return@edit
            writeTasks(prefs, DevelopmentStateRules.setState(current, id, state, now))
        }
        return change
    }

    /**
     * Undo: puts back the stored state and done time [change] replaced, while the task still shows its new state, and
     * runs the minutes it stopped again from the clock's instant, all in one edit ([DevelopmentStateRules.undo]).
     */
    suspend fun undoState(change: StateChange) =
        clock.instant().let { now -> update { DevelopmentStateRules.undo(it, change, now) } }

    suspend fun delete(id: Long) = update { TaskRules.delete(it, id) }

    /** Done stamps the injected clock's instant; not done restores the task to its old place. */
    suspend fun setDone(id: Long, done: Boolean) {
        val now = clock.instant()
        update { TaskRules.setDone(it, id, done, now) }
    }

    suspend fun setPriority(id: Long, priority: TaskPriority) =
        update { TaskRules.setPriority(it, id, priority) }

    suspend fun setDueDate(id: Long, dueDate: LocalDate?) =
        update { TaskRules.setDueDate(it, id, dueDate) }

    /** Moves within the task's priority group among the tasks [filter] shows. */
    suspend fun moveUp(id: Long, filter: TaskFilter = TaskFilter.ALL) {
        val calendar = calendar()
        update { TaskRules.move(it, id, -1) { task -> calendar.matches(task, filter) } }
    }

    /** Moves within the task's priority group among the tasks [filter] shows. */
    suspend fun moveDown(id: Long, filter: TaskFilter = TaskFilter.ALL) {
        val calendar = calendar()
        update { TaskRules.move(it, id, +1) { task -> calendar.matches(task, filter) } }
    }

    // Shopping (MVP-132): an item's amount and aisle, a project's aisle list and Clear checked.

    /**
     * A picked suggestion, in one edit: the newest ticked item of [projectId] with [item]'s name (case ignored) is
     * unticked, back in its aisle with its amount; with none, [item] is added with the amount and aisle it remembers.
     * Returns the item's id, or null for a blank name (nothing stored). One edit, so a Clear checked at the same moment
     * either clears the item first (and it is added) or finds it open.
     */
    suspend fun pickSuggestion(projectId: Long, item: BoughtItem): Long? {
        if (TaskRules.normalizeText(item.text) == null) return null
        val now = clock.instant()
        var picked = 0L
        dataStore.edit { prefs ->
            val tasks = readTasks(prefs)
            val ticked = ShoppingRules.newestTicked(tasks, projectId, item.text)
            picked = if (ticked != null) {
                writeTasks(prefs, TaskRules.setDone(tasks, ticked.id, done = false, now = now))
                ticked.id
            } else {
                addIn(
                    prefs,
                    item.text,
                    dueDate = null,
                    projectId = projectId,
                    state = null,
                    group = null,
                    amount = item.amount,
                    aisle = item.aisle,
                )
            }
        }
        return picked
    }

    /** Sets how many of item [id] to buy; null, 0 or more than the most ([ShoppingRules.normalizeAmount]) clears it. */
    suspend fun setAmount(id: Long, amount: Int?) = update { ShoppingRules.setAmount(it, id, amount) }

    /** Puts item [id] in [aisle], by name; null or blank takes it out of every aisle. */
    suspend fun setAisle(id: Long, aisle: String?) = update { ShoppingRules.setAisle(it, id, aisle) }

    // Planned effort (MVP-128).

    /** Plans task [id] at [points] of [EffortRules.SCALE]; null, or a value off the scale, clears it. */
    suspend fun setEffort(id: Long, points: Int?) = update { EffortRules.setEffort(it, id, points) }

    // Time spent (MVP-129): a stored total and start per task, so nothing runs in the background ([TimerRules]). Each
    // change is one edit: a start pauses the running task in it, and [setState] stops the minutes in its own.

    /** The clock's instant, at which the minutes shown are worked out. */
    fun now(): Instant = clock.instant()

    /** The running task of a Development project, for home's running line; null when none runs. */
    val running: Flow<Task?> = combine(tasks, projects) { list, projects ->
        val development = projects.filter { it.type == ProjectType.DEVELOPMENT }.map { it.id }.toSet()
        TimerRules.running(list.filter { it.projectId in development })
    }.distinctUntilChanged()

    /** Start task: task [id] goes to In progress and its minutes start; the running task pauses in the same edit. */
    suspend fun startTimer(id: Long) = clock.instant().let { now -> update { TimerRules.start(it, id, now) } }

    /** Pause: the minutes of task [id] stop, keeping the whole minutes counted. */
    suspend fun pauseTimer(id: Long) = clock.instant().let { now -> update { TimerRules.pause(it, id, now) } }

    /** −5 and +5: changes the total of task [id] by [minutes], never below 0; a running timer keeps running. */
    suspend fun addMinutes(id: Long, minutes: Int) =
        clock.instant().let { now -> update { TimerRules.addMinutes(it, id, minutes, now) } }

    /** Set…: makes the total of task [id] [minutes] whole minutes, never below 0; a running timer keeps running. */
    suspend fun setMinutes(id: Long, minutes: Int) =
        clock.instant().let { now -> update { TimerRules.setMinutes(it, id, minutes, now) } }

    // Epics (MVP-131): they live in their project's entry and each task names its own ([EpicRules]). Each is one edit.

    /**
     * Makes an epic named [name] (trimmed) with an optional [goal] after the last one of project [projectId]; with
     * [taskId], that task of the project joins it in the same edit. Returns its id, or null, with nothing stored, for a
     * blank name or a project that is gone. Ids are never given twice ([EpicRules.nextId]).
     */
    suspend fun createEpic(projectId: Long, name: String, goal: String? = null, taskId: Long? = null): Long? {
        if (EpicRules.normalizeName(name) == null) return null
        var created: Long? = null
        dataStore.edit { created = createEpicIn(it, projectId = projectId, name = name, goal = goal, taskId = taskId) }
        return created
    }

    /** [createEpic] inside an edit already open on [prefs]. */
    private fun createEpicIn(prefs: MutablePreferences, projectId: Long, name: String, goal: String?, taskId: Long? = null): Long? {
        val stored = prefs[TasksKeys.PROJECTS]
        val projects = readProjects(prefs)
        val project = projects.firstOrNull { it.id == projectId } ?: return null
        val tasks = readTasks(prefs)
        val id = EpicRules.nextId(project, tasks, ProjectCodec.storedEpicIds(stored, projectId))
        if (id > EpicRules.MAX_ID) return null
        val next = EpicRules.create(projects, projectId = projectId, id = id, name = name, goal = goal)
        prefs[TasksKeys.PROJECTS] = ProjectCodec.encodeOver(stored, next)
        if (taskId != null) {
            val joined = EpicRules.setEpic(tasks, next, id = taskId, epicId = id)
            if (joined != tasks) writeTasks(prefs, joined)
        }
        return id
    }

    /** Gives epic [id] of project [projectId] a new [name] and [goal] (blank is none); a blank name changes nothing. */
    suspend fun editEpic(projectId: Long, id: Long, name: String, goal: String?) =
        updateProjects { EpicRules.edit(it, projectId = projectId, id = id, name = name, goal = goal) }

    /** Deletes epic [id] of project [projectId] and takes its tasks out of it, in one edit; the tasks stay. */
    suspend fun deleteEpic(projectId: Long, id: Long) {
        dataStore.edit { deleteEpicIn(it, projectId = projectId, id = id) }
    }

    /** [deleteEpic] inside an edit already open on [prefs]. */
    private fun deleteEpicIn(prefs: MutablePreferences, projectId: Long, id: Long) {
        val projects = readProjects(prefs)
        val next = EpicRules.delete(projects, projectId = projectId, id = id)
        if (next == projects) return
        prefs[TasksKeys.PROJECTS] = ProjectCodec.encodeOver(prefs[TasksKeys.PROJECTS], next)
        val tasks = readTasks(prefs)
        val cleared = EpicRules.clear(tasks, projectId = projectId, epicId = id)
        if (cleared != tasks) writeTasks(prefs, cleared)
    }

    /**
     * Puts task [taskId] in epic [epicId] if its project still lists that epic when the edit runs, else changes nothing;
     * null takes it out of its epic.
     */
    suspend fun setEpic(taskId: Long, epicId: Long?) {
        dataStore.edit { prefs ->
            val tasks = readTasks(prefs)
            val next = EpicRules.setEpic(tasks, readProjects(prefs), id = taskId, epicId = epicId)
            if (next != tasks) writeTasks(prefs, next)
        }
    }

    /** Adds [name] after the last aisle of project [projectId]; a blank or listed name changes nothing. */
    suspend fun addAisle(projectId: Long, name: String) =
        updateProjects { ShoppingRules.editAisles(it, projectId) { aisles -> ShoppingRules.addAisle(aisles, name) } }

    /** Swaps aisle [name] of project [projectId] with its neighbour at [offset] (-1 up, +1 down). */
    suspend fun moveAisle(projectId: Long, name: String, offset: Int) = updateProjects {
        ShoppingRules.editAisles(it, projectId) { aisles -> ShoppingRules.moveAisle(aisles, name, offset) }
    }

    /** Takes aisle [name] off project [projectId]'s list; its items keep the name and show under Other. */
    suspend fun deleteAisle(projectId: Long, name: String) =
        updateProjects { ShoppingRules.editAisles(it, projectId) { aisles -> ShoppingRules.deleteAisle(aisles, name) } }

    /**
     * Renames aisle [old] of project [projectId] to [new] in one edit: in the list, on the project's items in it and in
     * the items it remembers. A blank name, or one another aisle has, changes nothing.
     */
    suspend fun renameAisle(projectId: Long, old: String, new: String) {
        dataStore.edit { prefs ->
            val projects = readProjects(prefs)
            val renamed = ShoppingRules.editAisles(projects, projectId) { ShoppingRules.renameAisle(it, old, new) }
            if (renamed == projects) return@edit
            val next = ShoppingRules.updateShopping(renamed, projectId) {
                it.copy(history = ShoppingRules.renameAisleInHistory(it.history, old, new))
            }
            prefs[TasksKeys.PROJECTS] = ProjectCodec.encodeOver(prefs[TasksKeys.PROJECTS], next)
            val tasks = readTasks(prefs)
            val nextTasks = ShoppingRules.renameAisleOfItems(tasks, projectId, old, new)
            if (nextTasks != tasks) writeTasks(prefs, nextTasks)
        }
    }

    /**
     * Clear checked: deletes the ticked items of [projectId] only and, in the same edit, remembers them in the project's
     * history ([ShoppingRules.remember]) so they come back as suggestions. Nothing ticked changes nothing.
     */
    suspend fun clearChecked(projectId: Long) {
        dataStore.edit { prefs ->
            val tasks = readTasks(prefs)
            val cleared = tasks.filter { it.isDone && it.projectId == projectId }
            if (cleared.isEmpty()) return@edit
            val projects = readProjects(prefs)
            val next = ShoppingRules.updateShopping(projects, projectId) {
                it.copy(history = ShoppingRules.remember(it.history, cleared))
            }
            if (next != projects) prefs[TasksKeys.PROJECTS] = ProjectCodec.encodeOver(prefs[TasksKeys.PROJECTS], next)
            writeTasks(prefs, TaskRules.clearDone(tasks, projectId))
        }
    }

    /** Clear list: deletes every done task. */
    suspend fun clearDone() = update(TaskRules::clearDone)

    /** A project's Clear list: deletes the done tasks of [projectId] only. */
    suspend fun clearDone(projectId: Long) = update { TaskRules.clearDone(it, projectId) }

    /**
     * Turning it on the first time uses the 7-day preset, and deletes at once, in the same write, the done tasks
     * older than the delay (as [runAutoClear]). Turning it off deletes nothing and keeps the chosen delay.
     */
    suspend fun setAutoClearEnabled(enabled: Boolean) {
        val now = clock.instant()
        dataStore.edit { prefs ->
            prefs[TasksKeys.AUTO_CLEAR] = enabled
            clearExpired(prefs, now)
        }
    }

    /** Picking a delay also turns auto clear on, and deletes at once, in the same write, the done tasks older than it. */
    suspend fun setAutoClearDelay(delay: AutoClearDelay) {
        val now = clock.instant()
        dataStore.edit { prefs ->
            prefs[TasksKeys.AUTO_CLEAR_DAYS] = delay.days
            prefs[TasksKeys.AUTO_CLEAR] = true
            clearExpired(prefs, now)
        }
    }

    suspend fun setLastTab(filter: TaskFilter) {
        dataStore.edit { it[TasksKeys.LAST_TAB] = filter.storageId }
    }

    /**
     * Deletes done tasks older than the delay when auto clear is on; call it when the app starts and
     * when Tasks opens (turning auto clear on or picking a delay also does it). Returns how many were
     * deleted. A failed write is skipped and returns 0; the next run (when Tasks opens) tries again.
     */
    suspend fun runAutoClear(): Int {
        var removed = 0
        val now = clock.instant()
        try {
            dataStore.edit { prefs -> removed = clearExpired(prefs, now) }
        } catch (_: IOException) {
            return 0
        }
        return removed
    }

    /**
     * The auto clear rule for one edit: when the stored setting is on, removes the done tasks of To-do projects it says
     * have expired at [now] ([TaskRules.autoClear]; open tasks never match, nor do other types' items). Returns how
     * many were removed; 0 when it is off.
     */
    private fun clearExpired(prefs: MutablePreferences, now: Instant): Int {
        val setting = readAutoClear(prefs)
        if (!setting.enabled) return 0
        val current = readTasks(prefs)
        val next = TaskRules.autoClear(current, setting, now, readProjects(prefs), readStoredProjectIds(prefs))
        if (next == current) return 0
        writeTasks(prefs, next)
        return current.size - next.size
    }

    // Every mutation is one DataStore.edit, which is atomic and serialized across callers.
    private suspend fun update(transform: (List<Task>) -> List<Task>) {
        dataStore.edit { prefs ->
            val current = readTasks(prefs)
            val next = transform(current)
            if (next != current) writeTasks(prefs, next)
        }
    }

    private suspend fun updateProjects(transform: (List<Project>) -> List<Project>) {
        dataStore.edit { updateProjectsIn(it, transform) }
    }

    private fun updateProjectsIn(prefs: MutablePreferences, transform: (List<Project>) -> List<Project>) {
        val current = readProjects(prefs)
        val next = transform(current)
        if (next != current) prefs[TasksKeys.PROJECTS] = ProjectCodec.encodeOver(prefs[TasksKeys.PROJECTS], next)
    }

    private fun readProjects(prefs: Preferences): List<Project> = ProjectCodec.decode(prefs[TasksKeys.PROJECTS])

    private fun readStoredProjectIds(prefs: Preferences): Set<Long> = ProjectCodec.storedIds(prefs[TasksKeys.PROJECTS])

    // Only the format the Inbox move wrote; the old `tasks` key is never read or written here.
    private fun readTasks(prefs: Preferences): List<Task> =
        TaskCodec.decode(prefs[TasksKeys.PROJECT_TASKS], prefs[TasksKeys.STORE_VERSION] ?: TaskCodec.FORMAT_VERSION)

    private fun writeTasks(prefs: MutablePreferences, tasks: List<Task>) {
        if (tasks.isEmpty()) {
            prefs.remove(TasksKeys.PROJECT_TASKS)
        } else {
            // Keeps a state this build cannot read (MVP-127).
            prefs[TasksKeys.PROJECT_TASKS] = TaskCodec.encodeOver(prefs[TasksKeys.PROJECT_TASKS], tasks)
        }
        prefs[TasksKeys.STORE_VERSION] = TaskCodec.FORMAT_VERSION
    }

    private fun readAutoClear(prefs: Preferences) = AutoClear(
        enabled = prefs[TasksKeys.AUTO_CLEAR] ?: false,
        delay = AutoClearDelay.fromDays(prefs[TasksKeys.AUTO_CLEAR_DAYS]) ?: AutoClearDelay.DEFAULT,
    )

    // Habit tracker (MVP-134): the habits of Habit tracker projects and their daily history, in this same file under
    // their own optional keys (`habits`, `habit_history`, `next_habit_id`). Nothing here prunes the history. The two
    // flows are declared with [tasks], above [counts], which reads them.

    /**
     * Adds [draft] to the project [projectId] after the last habit, made today ([calendar]); returns its id, or null when
     * the draft is invalid ([HabitRules.isValid]) or there is no such project (nothing stored). Ids are never given twice.
     */
    suspend fun addHabit(projectId: Long, draft: HabitDraft): Long? {
        if (!HabitRules.isValid(draft)) return null
        val today = calendar().today
        var added: Long? = null
        dataStore.edit { prefs ->
            if (readProjects(prefs).none { it.id == projectId }) return@edit
            val stored = prefs[TasksKeys.HABITS]
            val habits = HabitCodec.decode(stored)
            // Above the ids of stored entries this build cannot read too, and of any stored history.
            val storedIds = HabitCodec.storedIds(stored) + HabitHistoryCodec.storedIds(prefs[TasksKeys.HABIT_HISTORY])
            val storedNext = listOfNotNull(prefs[TasksKeys.NEXT_HABIT_ID], storedIds.maxOrNull()?.plus(1)).maxOrNull()
            val id = HabitRules.nextId(habits, storedNext)
            prefs[TasksKeys.HABITS] = HabitCodec.encodeOver(stored, HabitRules.create(habits, id, projectId, draft, today))
            prefs[TasksKeys.NEXT_HABIT_ID] = id + 1
            added = id
        }
        return added
    }

    /** A tap on the habit's box for today ([calendar]): a yes or no habit turns, a count habit adds one ([HabitRules.tick]). */
    suspend fun tickHabit(id: Long) = changeHabitDay(id, calendar().today, change = HabitRules::tick)

    // Habit heat maps (MVP-135): the month page fixes a past day and a count habit's page takes one off today, each in
    // one edit through [changeHabitDay], the history write a tick makes.

    /**
     * A tap on [date] on the habit's month page: a done day goes back to 0 (its entry goes) and any other day takes the
     * habit's target ([HabitRules.fix]). Today and any earlier day can be fixed, even before the habit was made; a day
     * after today ([calendar]) changes nothing.
     */
    suspend fun fixHabitDay(id: Long, date: LocalDate) {
        fixHabitDayIf(id, date) { _, _ -> true }
    }

    /** [fixHabitDay]'s write, made only when [allowed] holds for the file and the habit inside the edit; true when made. */
    private suspend fun fixHabitDayIf(id: Long, date: LocalDate, allowed: (Preferences, Habit) -> Boolean): Boolean {
        if (date.isAfter(calendar().today)) return false
        var fixed = false
        changeHabitDay(id, date, allowed = { prefs, habit -> allowed(prefs, habit).also { fixed = it } }, change = HabitRules::fix)
        return fixed
    }

    /** The count habit page's "−": today's count ([calendar]) less one, never below 0 ([HabitRules.lessOne]). */
    suspend fun lowerHabit(id: Long) = changeHabitDay(id, calendar().today) { _, count -> HabitRules.lessOne(count) }

    /**
     * One edit that sets the habit [id]'s count on [date] to [change] of its stored count, which leaves every other
     * history entry as it was. Nothing is written when the habit is gone, [allowed] does not hold for it, or the count
     * stays the same.
     */
    private suspend fun changeHabitDay(
        id: Long,
        date: LocalDate,
        allowed: (Preferences, Habit) -> Boolean = { _, _ -> true },
        change: (Habit, Int) -> Int,
    ) {
        dataStore.edit { prefs ->
            val habit = readHabits(prefs).firstOrNull { it.id == id } ?: return@edit
            if (!allowed(prefs, habit)) return@edit
            val stored = prefs[TasksKeys.HABIT_HISTORY]
            val count = HabitHistoryCodec.decode(stored).count(id, date)
            val changed = change(habit, count)
            if (changed == count) return@edit
            writeHabitHistory(prefs, HabitHistoryCodec.withCount(stored, id, date, changed))
        }
    }

    /**
     * Part of [deleteProject]'s one edit: removes the habits of [projectId], readable or not, and their history. Leaves the
     * habit keys untouched when the project has none, so a file without habits stays without them.
     */
    private fun deleteHabitsOf(prefs: MutablePreferences, projectId: Long) {
        val stored = prefs[TasksKeys.HABITS]
        val ids = HabitCodec.idsOfProject(stored, projectId)
        if (ids.isEmpty()) return
        val kept = HabitRules.deleteProject(HabitCodec.decode(stored), projectId)
        prefs[TasksKeys.HABITS] = HabitCodec.encodeOver(stored, kept, deletedProject = projectId)
        // An id a kept habit still has (a repeated id) keeps its history.
        val gone = ids - kept.map { it.id }.toSet()
        val history = prefs[TasksKeys.HABIT_HISTORY]
        if (history != null) writeHabitHistory(prefs, HabitHistoryCodec.without(history, gone))
    }

    private fun writeHabitHistory(prefs: MutablePreferences, json: String?) {
        if (json == null) prefs.remove(TasksKeys.HABIT_HISTORY) else prefs[TasksKeys.HABIT_HISTORY] = json
    }

    private fun readHabits(prefs: Preferences): List<Habit> = HabitCodec.decode(prefs[TasksKeys.HABITS])

    // The computer's Tasks pages and the LAN hub (MVP-111): one read of the file as it is now. Unlike the flows above,
    // which show defaults while they retry, it tells a file that cannot be read apart from an empty one. The computer's
    // add checks its project again inside the edit, since the phone may have saved since that read.

    /**
     * Every project and task as stored now, with today's calendar, zone and locale; null when the file cannot be read,
     * never the empty defaults the flows show meanwhile. Writes still go through the functions above.
     */
    suspend fun snapshot(): TasksSnapshot? = readNow()?.let(::snapshotOf)

    /**
     * Says that something stored here may have changed, never what: once when collected, then after every edit from
     * anywhere. Collecting it costs nothing while nothing changes. For the computer's open pages (MVP-113).
     */
    val changes: Flow<Unit> = preferences.map { }

    /** The [TasksRevision] of what is stored now; null when the file cannot be read. */
    suspend fun revision(): TasksRevision? {
        val prefs = readNow() ?: return null
        lastRevision?.let { (of, revision) -> if (of === prefs) return revision }
        return TasksRevision.of(prefs, isTimerRunning = readTasks(prefs).any(TimerRules::isRunning)).also { lastRevision = prefs to it }
    }

    /** The last answer of [revision] and what it was read from, so an unchanged file is not read through again. */
    @Volatile
    private var lastRevision: Pair<Preferences, TasksRevision>? = null

    /**
     * [add] for the computer: the same write, made only if [projectId] is still stored, and still of one of [types], when
     * the edit runs. Returns the new task's id, or null when the text is blank or the project is gone or of another type
     * (nothing stored), so a project the phone deleted in between never gets a task. With [epicId] the project must also
     * still list that epic, so a task added to an epic's board never lands outside it.
     */
    suspend fun addIfProjectIs(
        types: Set<ProjectType>,
        text: String,
        projectId: Long,
        dueDate: LocalDate? = null,
        group: String? = null,
        amount: Int? = null,
        aisle: String? = null,
        state: DevelopmentState? = null,
        epicId: Long? = null,
    ): Long? {
        if (TaskRules.normalizeText(text) == null) return null
        var added: Long? = null
        dataStore.edit { prefs ->
            val project = readProjects(prefs).firstOrNull { it.id == projectId && it.type in types } ?: return@edit
            if (epicId != null && project.epics.none { it.id == epicId }) return@edit
            added = addIn(
                prefs,
                text,
                dueDate,
                projectId,
                state = state,
                group = group,
                amount = amount,
                aisle = aisle,
                epicId = epicId,
            )
        }
        return added
    }

    // The computer's board (MVP-137): every change to a Development project's task is checked inside its edit.

    /**
     * A move on the computer's board: the state and the place in one edit ([BoardRules.move]), at the clock's instant.
     * Returns false, with nothing stored, when the task is no longer one of [projectId]'s, that project is no longer a
     * Development project, or the board was out of date. A move that is already made is true and writes nothing.
     */
    suspend fun moveOnBoard(projectId: Long, move: BoardMove): Boolean {
        val now = clock.instant()
        return changeDevelopmentTask(projectId, move.taskId) { BoardRules.move(it, move, now) }
    }

    /**
     * One edit that stores [change] of the tasks, made only if task [id] is still stored in [projectId] and that project
     * is still a Development project when the edit runs. Returns false, with nothing stored, when it is not or [change]
     * gives null.
     */
    internal suspend fun changeDevelopmentTask(projectId: Long, id: Long, change: (List<Task>) -> List<Task>?): Boolean {
        var made = false
        dataStore.edit { prefs ->
            made = false
            if (developmentProject(prefs, projectId) == null) return@edit
            val tasks = readTasks(prefs)
            if (tasks.none { it.id == id && it.projectId == projectId }) return@edit
            val next = change(tasks) ?: return@edit
            if (next != tasks) writeTasks(prefs, next)
            made = true
        }
        return made
    }

    private fun developmentProject(prefs: Preferences, id: Long): Project? =
        readProjects(prefs).firstOrNull { it.id == id && it.type == ProjectType.DEVELOPMENT }

    // The computer's Epics page (MVP-138): the phone's epic writes, each made only while its project is still a
    // Development one, and still lists the epic, when the edit runs.

    /**
     * [createEpic] for the computer. Returns the new epic's id, or null, with nothing stored, for a blank name or when
     * [projectId] is gone or no longer a Development project.
     */
    suspend fun createDevelopmentEpic(projectId: Long, name: String, goal: String?): Long? {
        if (EpicRules.normalizeName(name) == null) return null
        var created: Long? = null
        dataStore.edit { prefs ->
            created = developmentProject(prefs, projectId)?.let {
                createEpicIn(prefs, projectId = projectId, name = name, goal = goal)
            }
        }
        return created
    }

    /**
     * [editEpic] for the computer. Returns false, with nothing stored, for a blank name or when [projectId] is gone, no
     * longer a Development project or without epic [id]. An edit that changes nothing is true.
     */
    suspend fun editDevelopmentEpic(projectId: Long, id: Long, name: String, goal: String?): Boolean {
        if (EpicRules.normalizeName(name) == null) return false
        return changeDevelopmentEpic(projectId = projectId, id = id) { prefs ->
            updateProjectsIn(prefs) { EpicRules.edit(it, projectId = projectId, id = id, name = name, goal = goal) }
        }
    }

    /** [deleteEpic] for the computer, under the checks of [editDevelopmentEpic]. Returns false when nothing was deleted. */
    suspend fun deleteDevelopmentEpic(projectId: Long, id: Long): Boolean =
        changeDevelopmentEpic(projectId = projectId, id = id) { deleteEpicIn(it, projectId = projectId, id = id) }

    /** One edit that makes [change] only if [projectId] is still a Development project that lists epic [id]. */
    private suspend fun changeDevelopmentEpic(projectId: Long, id: Long, change: (MutablePreferences) -> Unit): Boolean {
        var made = false
        dataStore.edit { prefs ->
            made = developmentProject(prefs, projectId)?.epics.orEmpty().any { it.id == id }
            if (made) change(prefs)
        }
        return made
    }

    // The computer's habit pages (MVP-139): the habits come with the same read as the projects, and a day is fixed only
    // while its habit is still one of a Habit tracker project's, checked inside the edit as the computer's add does.

    /** [snapshot] with every habit and its days, from the same read; null when the file cannot be read. */
    suspend fun habitsSnapshot(): HabitsSnapshot? {
        val prefs = readNow() ?: return null
        return HabitsSnapshot(
            tasks = snapshotOf(prefs),
            habits = readHabits(prefs),
            history = HabitHistoryCodec.decode(prefs[TasksKeys.HABIT_HISTORY]),
        )
    }

    /**
     * [fixHabitDay] for the computer: the same write, made only if habit [id] is still stored in [projectId] and that
     * project is still a Habit tracker when the edit runs. Returns false, with nothing stored, when it is not or [date] is
     * after today.
     */
    suspend fun fixHabitDayIn(projectId: Long, id: Long, date: LocalDate): Boolean = fixHabitDayIf(id, date) { prefs, habit ->
        habit.projectId == projectId && readProjects(prefs).any { it.id == projectId && it.type == ProjectType.HABIT_TRACKER }
    }

    private suspend fun readNow(): Preferences? = try {
        dataStore.data.first()
    } catch (e: IOException) {
        null
    }

    private fun snapshotOf(prefs: Preferences) = TasksSnapshot(
        projects = readProjects(prefs),
        tasks = readTasks(prefs),
        calendar = calendar(),
        zone = zone(),
        locale = locale(),
    )

    companion object {
        private const val READ_RETRY_BASE_MS = 500L
        private const val READ_RETRY_MAX_MS = 15_000L

        // Re-checks the date at least once a minute, so sleep and clock or zone changes are caught; distinctUntilChanged keeps it quiet between real changes.
        private const val MAX_TICK_MS = 60_000L
    }
}

/** One read of the tasks file for the computer's habit pages ([TasksRepository.habitsSnapshot]): [tasks] with every habit. */
data class HabitsSnapshot(val tasks: TasksSnapshot, val habits: List<Habit>, val history: HabitHistory)
