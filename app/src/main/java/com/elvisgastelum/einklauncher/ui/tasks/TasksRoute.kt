package com.elvisgastelum.einklauncher.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.tasks.ProjectRules
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.domain.tasks.TaskRules
import com.elvisgastelum.einklauncher.domain.tasks.checklist.ChecklistRules
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
import com.elvisgastelum.einklauncher.ui.components.LocalPopUps
import com.elvisgastelum.einklauncher.ui.gestures.GestureScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideScreenGestures
import com.elvisgastelum.einklauncher.ui.gestures.ScreenGestures
import com.elvisgastelum.einklauncher.ui.tasks.checklist.ChecklistPage
import com.elvisgastelum.einklauncher.ui.tasks.checklist.ChecklistPageScreen
import com.elvisgastelum.einklauncher.ui.tasks.checklist.checklistAddHint
import com.elvisgastelum.einklauncher.ui.tasks.checklist.checklistMenuItems
import com.elvisgastelum.einklauncher.ui.tasks.checklist.checklistStatusLine
import com.elvisgastelum.einklauncher.ui.tasks.development.DevelopmentScreen
import com.elvisgastelum.einklauncher.ui.tasks.development.StatsPage
import com.elvisgastelum.einklauncher.ui.tasks.development.rememberEpicPages
import com.elvisgastelum.einklauncher.ui.tasks.habits.HabitsRoute
import com.elvisgastelum.einklauncher.ui.tasks.shopping.ShoppingPages
import com.elvisgastelum.einklauncher.ui.tasks.shopping.amountLabel
import com.elvisgastelum.einklauncher.ui.tasks.shopping.rememberShoppingPages
import com.elvisgastelum.einklauncher.ui.tasks.shopping.shoppingHeadings
import com.elvisgastelum.einklauncher.ui.tasks.shopping.shoppingItemMenuItems
import com.elvisgastelum.einklauncher.ui.tasks.shopping.shoppingProjectMenuItems
import com.elvisgastelum.einklauncher.ui.tasks.shopping.suggestionLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Connects the Tasks screen, the Completed page, the Simple list screen, All projects and the project pages to
 * [repository]. Auto clear runs each time Tasks opens.
 * Nothing but an empty box is drawn until the tab, the projects, the tasks, the calendar and the auto clear setting are
 * loaded, so there is no flash of the empty state, of the wrong tab or of the wrong auto clear box. Tasks opens on the
 * first To-do project (the first project when none is To-do, All projects when there are no projects); the last one
 * open is not remembered across visits, but within a visit the project chosen in the title's pop-up (or All projects)
 * stays, and one that is deleted falls back to the first To-do project. Choosing another project ends an edit and a
 * move, stops following the task just added, closes the Completed page and starts its list on the first page. The tab
 * chosen during
 * this visit wins over the stored one (and is stored), and a value that is not a Tasks tab shows All. A task added on a tab is due on that tab's
 * last day: today on Today, the last day of the week (by the phone's week rule) on This week, and no date on All;
 * after Add the page that holds the new task is shown until the user taps a tab, a row or a menu, opens the
 * Completed page or starts another add. The Completed page is opened by the bar, on its first page, and closed by its
 * Back or the system Back; Back on the Tasks list itself is left to the caller, and Close calls [onClose]. A
 * right-to-left swipe on the list, the Completed page or the month page calls [onGoHome], home from anywhere; a
 * left-to-right swipe there is Android's Back, so it closes the Completed or month page and leaves the list to the
 * caller; on the list's first page a swipe down puts the cursor in the Add field (`resolveSwipe` holds these rules
 * for every screen).
 *
 * A To-do project shows today's Tasks screen limited to its own tasks, with its Completed bar and page (Clear list
 * deletes only its done tasks). A Development project shows its own list and Backlog page ([DevelopmentScreen]); its task
 * menu adds Set date and Priority to Edit and Delete, its Backlog page closes with Back or the system Back, and its tabs
 * add Epics (MVP-131) to the To-do ones, starting on All each time it opens. A Habit
 * tracker project shows its habits ([HabitsRoute]). A Simple list shows its items only, in their manual order, checked
 * ones below, added with no date to that project, a tap checking or unchecking one, and a long-press menu of Edit and
 * Delete.
 * A Checklist (MVP-133) is that screen with its steps under their groups (ticked ones stay in place), a line under the
 * title with its date and done steps, Add putting a step in the group used last, and Set date, Groups and Reset in its
 * ⋯ menu; New group and Pick a date… open full-screen pages, which Back closes without a change.
 * A Shopping project (MVP-132) is that screen with its items grouped by aisle with their amounts, ticked ones under In
 * the cart, earlier items suggested while typing, and Clear checked and Aisles in its ⋯ menu; its item menu adds Amount
 * and Aisle (see the `shopping` package).
 * All projects lists every open item with its project's name, a tap marks one done, and it has no add field.
 *
 * The title opens the project pop-up (All projects, each project with its open count, + New project). New project and
 * Rename open a full-screen page, which Back or the system Back closes without a change; Create opens the new project.
 * The ⋯ menu holds Rename, Change type (data kept; a simpler type hides the extra fields) and Delete, which asks
 * first and then shows the first To-do project. The name and the picked type live here, so they survive a rotation.
 *
 * Long-pressing an open task opens its menu (screen C) in the shell's pop-up, so the route must sit inside a
 * PopUpHost. Edit puts the task's text in the field and Add reads Save; the text typed before comes back after
 * Save or Back. Move (C1) moves the task within its priority group among the tasks the tab shows, saving each
 * step, until Done, Back or a tap on a row. Set date (C2) and Priority (C4) open choice pop-ups, and Pick a date…
 * opens the month page (C3), which Back closes without a change. Delete asks first. An edit or month page whose
 * task was deleted, and a move whose task left the list, end by themselves; an edit of a task that was ticked or
 * left the tab still saves to it.
 *
 * Long-pressing a completed task opens its menu (screen F2): Restore, Edit and Delete (which asks first). Edit
 * opens the Tasks field with the task's text and returns to the Completed page, on the page it was on, after Save
 * or Back, unless the Completed page was opened and left again during the edit. At the bottom of the Completed
 * page the auto clear box turns auto clear on or off, the text next to it opens the delay pop-up (screen G, which
 * also turns it on), and Clear list asks before deleting every done task of the project (screen F1). Ticking the box, or picking a
 * delay, clears at once the done tasks older than the delay; unticking deletes nothing. Auto clear also still runs when
 * the app starts and when Tasks opens.
 */
@Composable
fun TasksRoute(
    repository: TasksRepository,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onGoHome: () -> Unit = onClose,
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault(),
    openTaskPage: Long? = null,
    onTaskPageOpened: () -> Unit = {},
) {
    LaunchedEffect(repository) { repository.runAutoClear() }
    val storedTab by repository.lastTab.collectAsState(initial = null)
    val allTasks by repository.tasks.collectAsState(initial = null)
    val allProjects by repository.projects.collectAsState(initial = null)
    val currentCalendar by repository.calendars.collectAsState(initial = null)
    val currentAutoClear by repository.autoClear.collectAsState(initial = null)
    // Habit tracker (MVP-134): only for the item count Delete names; the habit screen reads its own.
    val allHabits by repository.habits.collectAsState(initial = null)
    var chosenTab by rememberSaveable { mutableStateOf<String?>(null) }
    // The project chosen this visit: null until one is, ALL_PROJECTS_ID for All projects.
    var chosenProject by rememberSaveable { mutableStateOf<Long?>(null) }
    // The New project or Rename page, and what it holds; here so they outlive the page.
    var projectPage by rememberSaveable { mutableIntStateOf(PROJECT_PAGE_NONE) }
    var projectName by rememberSaveable { mutableStateOf("") }
    // The project the Rename page renames: the one it opened on, even if the title shows another one meanwhile.
    var renamingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickedType by rememberSaveable { mutableIntStateOf(ProjectType.SIMPLE_LIST.ordinal) }
    // Lives here, not in TasksScreen, so unsent text survives a visit to the Completed page.
    var fieldText by rememberSaveable { mutableStateOf("") }
    var showingCompleted by rememberSaveable { mutableStateOf(false) }
    // Lives here, not in CompletedTasksScreen, so an edit from the Completed page comes back to the same page.
    var completedPage by rememberSaveable { mutableIntStateOf(0) }
    // The task whose text is in the field, and the text the field held before the edit started.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    // The task to keep in view: the one just added, or the one whose task page just closed (MVP-128); the list keeps its
    // page shown until the user does something else.
    var addedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var movingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var datePageFor by rememberSaveable { mutableStateOf<Long?>(null) }
    // True while the edit was started from the Completed page, which Save or Back then returns to.
    var editReturnsToCompleted by rememberSaveable { mutableStateOf(false) }
    // A Development project's Backlog page (MVP-127): here so it outlives the due date page opened from it.
    var backlogOpen by rememberSaveable { mutableStateOf(false) }
    // A Development task's page (MVP-128): here so it outlives the due date page opened from it.
    var taskPageFor by rememberSaveable { mutableStateOf<Long?>(null) }
    // Checklist (MVP-133): its open page (New group or its date), the checklist it is for and the group name typed.
    var checklistPage by rememberSaveable { mutableStateOf<ChecklistPage?>(null) }
    var checklistPageFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var groupName by rememberSaveable { mutableStateOf("") }
    // Shopping (MVP-132): its Aisles, Aisle and Amount pages.
    val shoppingPages = rememberShoppingPages()
    // Habit heat maps (MVP-135): a Habit tracker's year page, opened from its "⋯" menu.
    var habitYearShown by rememberSaveable { mutableStateOf(false) }
    // MVP-130: a Development project's Stats page, opened from its "⋯" menu.
    var statsShown by rememberSaveable { mutableStateOf(false) }
    // Epics (MVP-131): a Development project's tab, its open epic and the epic editor.
    val epicPages = rememberEpicPages()
    val scope = rememberCoroutineScope()
    val popUps = LocalPopUps.current
    fun endEdit() {
        fieldText = draft
        draft = ""
        editingId = null
        if (editReturnsToCompleted) {
            editReturnsToCompleted = false
            showingCompleted = true
        }
    }
    fun leaveCompleted() {
        showingCompleted = false
        // Leaving the Completed page by hand means an edit started there no longer returns to it.
        editReturnsToCompleted = false
    }
    fun startEdit(task: Task, fromCompleted: Boolean) {
        if (editingId == null) draft = fieldText
        editingId = task.id
        fieldText = task.text
        editReturnsToCompleted = fromCompleted
        if (fromCompleted) showingCompleted = false
    }
    // What a project switch or a new project page clears: the screen below it starts again from its first page.
    fun resetTransient() {
        if (editingId != null) endEdit()
        movingId = null
        addedId = null
        datePageFor = null
        checklistPage = null
        shoppingPages.close()
        completedPage = 0
        leaveCompleted()
        backlogOpen = false
        taskPageFor = null
        habitYearShown = false
        // MVP-130
        statsShown = false
        epicPages.close()
    }
    // MVP-128: closing a task's page follows that task, so the list (which the page replaced) opens on the page holding it.
    fun closeTaskPage() {
        addedId = taskPageFor
        taskPageFor = null
    }
    // A later handler wins, so Back first closes a page, then ends a move, then cancels an edit, then leaves the Backlog.
    BackHandler(enabled = backlogOpen) { backlogOpen = false }
    BackHandler(enabled = editingId != null) { endEdit() }
    // MVP-130: Back leaves the Stats page for the list.
    BackHandler(enabled = statsShown) { statsShown = false }
    BackHandler(enabled = movingId != null) { movingId = null }
    BackHandler(enabled = showingCompleted) { leaveCompleted() }
    BackHandler(enabled = taskPageFor != null) { closeTaskPage() }
    BackHandler(enabled = datePageFor != null) { datePageFor = null }
    BackHandler(enabled = checklistPage != null) { checklistPage = null }
    BackHandler(enabled = projectPage != PROJECT_PAGE_NONE) { projectPage = PROJECT_PAGE_NONE }
    BackHandler(enabled = shoppingPages.isOpen) { shoppingPages.back() }

    val stored = storedTab
    val all = allTasks
    val projects = allProjects
    val calendar = currentCalendar
    val autoClear = currentAutoClear
    if (stored == null || all == null || projects == null || calendar == null || autoClear == null) {
        Box(modifier.fillMaxSize())
        return
    }
    // Null is All projects: chosen, or the only thing left to show when there are no projects.
    val project = if (chosenProject == ALL_PROJECTS_ID) {
        null
    } else {
        projects.firstOrNull { it.id == chosenProject } ?: ProjectRules.firstToOpen(projects)
    }
    val isToDo = project?.type == ProjectType.TO_DO
    val isDevelopment = project?.type == ProjectType.DEVELOPMENT
    val isChecklist = project?.type == ProjectType.CHECKLIST
    val isShopping = project?.type == ProjectType.SHOPPING
    val tab = (chosenTab?.let(TaskFilter::fromStorageId) ?: stored).takeIf { it in TASK_TABS } ?: TaskFilter.ALL
    // MVP-129: home's running timer line opens its task's page ([openTaskPage]): its project, then its page, once.
    LaunchedEffect(openTaskPage) {
        val task = openTaskPage?.let { id -> all.firstOrNull { it.id == id } }
        if (task != null) {
            resetTransient()
            chosenProject = task.projectId
            taskPageFor = task.id
        }
        if (openTaskPage != null) onTaskPageOpened()
    }
    val projectTasks = remember(all, project?.id) {
        if (project == null) emptyList() else all.filter { it.projectId == project.id }
    }
    val doneTasks = remember(projectTasks) { TaskRules.sortedDone(projectTasks) }
    val doneCount = doneTasks.size
    // Shopping (MVP-132): the items by aisle, Other, then In the cart, and the header each section starts with.
    val shoppingSections = remember(projectTasks, project, isShopping) {
        if (isShopping && project != null) {
            ShoppingRules.sections(projectTasks, ShoppingRules.aisles(project))
        } else {
            emptyList()
        }
    }
    val shoppingHeadings = remember(shoppingSections) { shoppingHeadings(shoppingSections) }
    val openTasks = remember(projectTasks, tab, calendar, isToDo, isChecklist, project?.groups, shoppingSections) {
        when {
            isToDo -> calendar.openTasks(projectTasks, tab)
            isChecklist -> ChecklistRules.steps(projectTasks, project?.groups.orEmpty())
            isShopping -> shoppingSections.flatMap { it.items }
            else -> TaskRules.simpleList(projectTasks)
        }
    }
    val everyOpenTask = remember(all, projects) { TaskRules.allProjectsOpen(all, projects) }
    val movingTask = movingId?.let { id -> openTasks.firstOrNull { it.id == id } }
    val datePageTask = datePageFor?.let { id -> all.firstOrNull { it.id == id } }
    val editingGone = editingId != null && all.none { it.id == editingId }
    val movingGone = movingId != null && movingTask == null
    val datePageGone = datePageFor != null && datePageTask == null
    val renameGone = projectPage == PROJECT_PAGE_RENAME && projects.none { it.id == renamingId }
    LaunchedEffect(editingGone, movingGone, datePageGone, renameGone) {
        if (editingGone) endEdit()
        if (movingGone) movingId = null
        if (datePageGone) datePageFor = null
        if (renameGone) projectPage = PROJECT_PAGE_NONE
    }
    // A Development task's page (MVP-128) ends once its task is no longer in the open Development project, so the page
    // never comes back by itself and its Back handler never holds a Back press for a page that is not shown.
    val taskPageGone = taskPageFor != null && (!isDevelopment || projectTasks.none { it.id == taskPageFor })
    LaunchedEffect(taskPageGone) { if (taskPageGone) taskPageFor = null }
    // MVP-130: the Stats page ends once the open project is no longer a Development one.
    val statsGone = statsShown && !isDevelopment
    LaunchedEffect(statsGone) { if (statsGone) statsShown = false }
    // Epics (MVP-131): they end with the Development project too.
    val epicPagesGone = epicPages.isOpen && !isDevelopment
    LaunchedEffect(epicPagesGone) { if (epicPagesGone) epicPages.close() }
    // A checklist page whose checklist was deleted ends by itself.
    val checklistPageProject = checklistPageFor?.let { id -> projects.firstOrNull { it.id == id } }
    val checklistPageGone = checklistPage != null && checklistPageProject == null
    LaunchedEffect(checklistPageGone) { if (checklistPageGone) checklistPage = null }
    // Looked up among every open task, not only the tab's, so the check below can see a task the tab hides.
    val addedTask = addedId?.let { id -> all.firstOrNull { it.id == id && !it.isDone } }
    // Safety net, once per new task: if the tab does not show it (the date changed since Add), show All, as a tab
    // tap would, but keep following it so its page is shown there. Only a To-do project has tabs.
    LaunchedEffect(addedTask?.id) {
        val added = addedTask ?: return@LaunchedEffect
        if (!isToDo) return@LaunchedEffect
        val next = tabShowingNewTask(added, tab, calendar)
        if (next != tab) {
            chosenTab = next.storageId
            scope.launchWrite { repository.setLastTab(next) }
        }
    }
    fun showProject(id: Long) {
        if (id != (project?.id ?: ALL_PROJECTS_ID)) {
            chosenProject = id
            resetTransient()
        }
    }
    val openSwitcher: () -> Unit = {
        popUps.showProjectSwitcher(
            projects = projects,
            tasks = all,
            currentId = project?.id,
            onAll = { showProject(ALL_PROJECTS_ID) },
            onProject = { showProject(it.id) },
            onNew = {
                resetTransient()
                projectName = ""
                pickedType = ProjectType.SIMPLE_LIST.ordinal
                projectPage = PROJECT_PAGE_NEW
            },
        )
    }
    val openProjectMenu: (() -> Unit)? = project?.let { current ->
        {
            popUps.showProjectMenu(
                project = current,
                itemCount = projectTasks.size + (allHabits?.count { it.projectId == current.id } ?: 0),
                onRename = {
                    projectName = current.name
                    renamingId = current.id
                    projectPage = PROJECT_PAGE_RENAME
                },
                onType = { type ->
                    resetTransient()
                    scope.launchWrite { repository.setProjectType(current.id, type) }
                },
                typeItems = when (current.type) {
                    ProjectType.CHECKLIST -> popUps.checklistMenuItems(
                        project = current,
                        today = calendar.today,
                        onDate = { date -> scope.launchWrite { repository.setProjectDate(current.id, date) } },
                        onPickDate = {
                            checklistPageFor = current.id
                            checklistPage = ChecklistPage.DATE
                        },
                        onUseGroup = { name -> scope.launchWrite { repository.useGroup(current.id, name) } },
                        onNewGroup = {
                            groupName = ""
                            checklistPageFor = current.id
                            checklistPage = ChecklistPage.NEW_GROUP
                        },
                        onReset = {
                            addedId = null
                            scope.launchWrite { repository.resetChecklist(current.id) }
                        },
                    )
                    // Shopping (MVP-132).
                    ProjectType.SHOPPING -> popUps.shoppingProjectMenuItems(shoppingPages, doneCount) {
                        scope.launchWrite { repository.clearChecked(current.id) }
                    }
                    // Habit heat maps (MVP-135).
                    ProjectType.HABIT_TRACKER -> listOf(TaskMenuItem("Year") { habitYearShown = true })
                    // MVP-130: Stats.
                    ProjectType.DEVELOPMENT -> listOf(TaskMenuItem("Stats") { statsShown = true })
                    else -> emptyList()
                },
                onDelete = {
                    // Straight to the project that is first once this one is gone, before the delete is stored, so the
                    // deleted project's screen and add field never show in between.
                    chosenProject = ProjectRules.firstToOpen(projects.filter { it.id != current.id })?.id
                        ?: ALL_PROJECTS_ID
                    resetTransient()
                    scope.launchWrite { repository.deleteProject(current.id) }
                },
            )
        }
    }
    fun chooseDueDate(task: Task) {
        popUps.showDueDateChoice(
            task = task,
            today = calendar.today,
            onDate = { date -> scope.launchWrite { repository.setDueDate(task.id, date) } },
            onPick = { datePageFor = task.id },
        )
    }
    fun choosePriority(task: Task) {
        popUps.showPriorityChoice(task) { priority ->
            scope.launchWrite { repository.setPriority(task.id, priority) }
        }
    }
    // A Development project puts "Move to…" (its states) first and has no Move: its order is the priority order.
    fun taskMenuItems(task: Task): List<TaskMenuItem> = buildList {
        add(TaskMenuItem("Edit") { startEdit(task, fromCompleted = false) })
        if (isToDo) add(TaskMenuItem("Move") { movingId = task.id })
        if (isToDo || isDevelopment) {
            add(TaskMenuItem("Set date") { chooseDueDate(task) })
            add(TaskMenuItem("Priority") { choosePriority(task) })
        }
        // Shopping (MVP-132). The list comes back on the page that holds the item, as after an add, however its page
        // closes.
        if (isShopping) addAll(shoppingItemMenuItems(shoppingPages, task) { addedId = task.id })
        add(TaskMenuItem("Delete") { popUps.showDeleteTask(task) { scope.launchWrite { repository.delete(task.id) } } })
    }
    val openMenu: (Task) -> Unit = { task ->
        addedId = null
        popUps.showTaskMenu(title = task.text, items = taskMenuItems(task))
    }
    // Add, or Save during an edit: a new task goes to [projectId] with [dueDate] and, in a Development project, [state];
    // a Checklist step goes in [group], and a task added on an epic's Backlog page (MVP-131) in the epic [epicId].
    fun submitField(
        text: String,
        projectId: Long,
        dueDate: LocalDate?,
        state: DevelopmentState? = null,
        group: String? = null,
        epicId: Long? = null,
    ) {
        val id = editingId
        if (id != null) {
            scope.launchWrite { repository.setText(id, text) }
            endEdit()
        } else {
            scope.launchWrite {
                repository.add(text, dueDate, projectId, state = state, group = group, epicId = epicId)?.let { addedId = it }
            }
            fieldText = ""
        }
    }
    val openCompletedMenu: (Task) -> Unit = { task ->
        addedId = null
        popUps.showTaskMenu(
            title = task.text,
            items = listOf(
                TaskMenuItem("Restore") { scope.launchWrite { repository.setDone(task.id, false) } },
                TaskMenuItem("Edit") { startEdit(task, fromCompleted = true) },
                TaskMenuItem("Delete") {
                    popUps.showDeleteTask(task) { scope.launchWrite { repository.delete(task.id) } }
                },
            ),
        )
    }
    // Completed and the due date page are Tasks' sub-pages: their gestures are the list's, without its Add field.
    ProvideScreenGestures(ScreenGestures(GestureScreen.TaskSubPage, onGoHome = onGoHome)) {
        if (projectPage == PROJECT_PAGE_NEW || (projectPage == PROJECT_PAGE_RENAME && !renameGone)) {
            val creating = projectPage == PROJECT_PAGE_NEW
            ProjectPage(
                title = if (creating) "New project" else "Rename project",
                name = projectName,
                onNameChange = { projectName = it },
                type = if (creating) ProjectType.entries[pickedType] else null,
                onTypeChange = { pickedType = it.ordinal },
                actionLabel = if (creating) "Create" else "Save",
                onSubmit = {
                    if (projectName.isNotBlank()) {
                        val name = projectName
                        projectPage = PROJECT_PAGE_NONE
                        if (creating) {
                            val type = ProjectType.entries[pickedType]
                            scope.launchWrite { repository.createProject(name, type)?.let { chosenProject = it } }
                        } else {
                            renamingId?.let { id -> scope.launchWrite { repository.renameProject(id, name) } }
                        }
                    }
                },
                onBack = { projectPage = PROJECT_PAGE_NONE },
                modifier = modifier,
            )
        } else if (checklistPage != null && checklistPageProject != null) {
            val page = checklistPage ?: ChecklistPage.NEW_GROUP
            ChecklistPageScreen(
                page = page,
                project = checklistPageProject,
                groupName = groupName,
                onGroupNameChange = { groupName = it },
                today = calendar.today,
                locale = locale,
                onCreateGroup = { name ->
                    checklistPage = null
                    scope.launchWrite { repository.addGroup(checklistPageProject.id, name) }
                },
                onDate = { date ->
                    checklistPage = null
                    scope.launchWrite { repository.setProjectDate(checklistPageProject.id, date) }
                },
                onBack = { checklistPage = null },
                modifier = modifier,
            )
        } else if (isShopping && project != null && shoppingPages.isOpen) {
            // Shopping (MVP-132): each callback does its write here.
            ShoppingPages(
                state = shoppingPages,
                project = project,
                items = projectTasks,
                onAddAisle = { name -> scope.launchWrite { repository.addAisle(project.id, name) } },
                onRenameAisle = { old, new -> scope.launchWrite { repository.renameAisle(project.id, old, new) } },
                onMoveAisle = { name, offset -> scope.launchWrite { repository.moveAisle(project.id, name, offset) } },
                onDeleteAisle = { name -> scope.launchWrite { repository.deleteAisle(project.id, name) } },
                onSetAisle = { id, aisle -> scope.launchWrite { repository.setAisle(id, aisle) } },
                onSetAmount = { id, amount -> scope.launchWrite { repository.setAmount(id, amount) } },
                modifier = modifier,
            )
        } else if (showingCompleted && isToDo && project != null) {
            CompletedTasksScreen(
                tasks = doneTasks,
                today = calendar.today,
                zone = zone,
                locale = locale,
                autoClear = autoClear,
                page = completedPage,
                onPageChange = { completedPage = it },
                onRestore = { task -> scope.launchWrite { repository.setDone(task.id, false) } },
                onTaskLongPress = openCompletedMenu,
                onAutoClearChange = { on -> scope.launchWrite { repository.setAutoClearEnabled(on) } },
                onChooseAutoClearDelay = {
                    popUps.showAutoClearDelayChoice(autoClear.delay) { delay ->
                        scope.launchWrite { repository.setAutoClearDelay(delay) }
                    }
                },
                onClearList = {
                    popUps.showClearList(doneTasks.size) { scope.launchWrite { repository.clearDone(project.id) } }
                },
                onBack = { leaveCompleted() },
                modifier = modifier,
            )
        } else if (datePageTask != null) {
            TaskDatePage(
                initial = datePageTask.dueDate ?: calendar.today,
                today = calendar.today,
                locale = locale,
                onSet = { date ->
                    datePageFor = null
                    scope.launchWrite { repository.setDueDate(datePageTask.id, date) }
                },
                onClear = {
                    datePageFor = null
                    scope.launchWrite { repository.setDueDate(datePageTask.id, null) }
                },
                onBack = { datePageFor = null },
                modifier = modifier,
            )
        } else if (project == null) {
            AllProjectsScreen(
                tasks = everyOpenTask,
                projects = projects,
                onToggleDone = { task -> scope.launchWrite { repository.setDone(task.id, true) } },
                onTitleClick = openSwitcher,
                onClose = onClose,
                modifier = modifier,
                onGoHome = onGoHome,
            )
        } else if (isDevelopment && statsShown) {
            // MVP-130: the Stats page; it only reads the project's tasks.
            key(project.id) {
                StatsPage(
                    tasks = projectTasks,
                    projectId = project.id,
                    projectName = project.name,
                    epics = project.epics,
                    calendar = calendar,
                    zone = zone,
                    onBack = { statsShown = false },
                    modifier = modifier,
                )
            }
        } else if (isDevelopment) {
            // A Development project's own list and Backlog page (MVP-127, ui/tasks/development).
            key(project.id) {
                DevelopmentScreen(
                    repository = repository,
                    project = project,
                    tasks = projectTasks,
                    epicPages = epicPages,
                    backlogOpen = backlogOpen,
                    onBacklogOpenChange = { open ->
                        addedId = null
                        backlogOpen = open
                    },
                    // The task page (MVP-128).
                    taskPageId = taskPageFor,
                    onTaskPageChange = { if (it == null) closeTaskPage() else taskPageFor = it },
                    onPickDueDate = ::chooseDueDate,
                    onPickPriority = ::choosePriority,
                    calendar = calendar,
                    locale = locale,
                    // Time spent (MVP-129): "Running since" is in the phone's zone.
                    zone = zone,
                    text = fieldText,
                    onTextChange = { fieldText = it },
                    onSubmit = { text, state, dueDate, epicId ->
                        submitField(text, project.id, dueDate = dueDate, state = state, epicId = epicId)
                    },
                    editingId = editingId,
                    onEndEdit = ::endEdit,
                    followId = addedId,
                    onAddingStart = { addedId = null },
                    menuItems = ::taskMenuItems,
                    onAction = { addedId = null },
                    title = projectTitle(project.name),
                    onTitleClick = openSwitcher,
                    onMenu = openProjectMenu,
                    onClose = onClose,
                    onGoHome = onGoHome,
                    modifier = modifier,
                )
            }
        } else if (project.type == ProjectType.HABIT_TRACKER) {
            // Habit tracker (MVP-134): the project's habits; another project starts the screen over.
            key(project.id) {
                HabitsRoute(
                    repository = repository,
                    project = project,
                    calendar = calendar,
                    locale = locale,
                    title = projectTitle(project.name),
                    onTitleClick = openSwitcher,
                    onMenu = openProjectMenu,
                    onClose = onClose,
                    onGoHome = onGoHome,
                    modifier = modifier,
                    yearShown = habitYearShown,
                    onCloseYear = { habitYearShown = false },
                )
            }
        } else {
            // A Checklist's group headers, each over the first step of its group; a Shopping list's aisles and In the
            // cart, each over the first item of its section.
            val headers = when {
                isChecklist -> ChecklistRules.groupStarts(openTasks)
                isShopping -> shoppingHeadings
                else -> emptyMap()
            }
            // Another project, or another type of it, starts the screen over: first page, nothing carried across.
            key(project.id, project.type) {
                TasksScreen(
                    tab = tab.takeIf { isToDo },
                    onTabChange = { next ->
                        addedId = null
                        chosenTab = next.storageId
                        scope.launchWrite { repository.setLastTab(next) }
                    },
                    text = fieldText,
                    onTextChange = { fieldText = it },
                    tasks = openTasks,
                    doneCount = doneCount.takeIf { isToDo },
                    calendar = calendar,
                    locale = locale,
                    onSubmit = { text ->
                        // A Checklist step goes in the group used last.
                        val group = if (isChecklist) ChecklistRules.addTarget(project) else null
                        submitField(text, project.id, if (isToDo) calendar.lastDueDate(tab) else null, group = group)
                    },
                    onToggleDone = { task ->
                        addedId = null
                        scope.launchWrite { repository.setDone(task.id, if (isToDo) true else !task.isDone) }
                    },
                    onOpenCompleted = {
                        addedId = null
                        completedPage = 0
                        showingCompleted = true
                    },
                    onClose = onClose,
                    modifier = modifier,
                    onGoHome = onGoHome,
                    onTaskLongPress = openMenu,
                    editingId = editingId,
                    followId = addedId,
                    // Starting another add stops keeping the last new task in view.
                    onAddingStart = { addedId = null },
                    move = movingTask?.let { task ->
                        TaskMove(
                            task = task,
                            onUp = { scope.launchWrite { repository.moveUp(task.id, tab) } },
                            onDown = { scope.launchWrite { repository.moveDown(task.id, tab) } },
                            onDone = { movingId = null },
                        )
                    },
                    title = projectTitle(project.name),
                    onTitleClick = openSwitcher.takeIf { movingTask == null },
                    onMenu = openProjectMenu,
                    hint = when {
                        isToDo -> "Add a task"
                        isChecklist -> checklistAddHint(project)
                        else -> "Add to ${project.name}"
                    },
                    simple = !isToDo,
                    statusLine = if (isChecklist) {
                        checklistStatusLine(project.date, ChecklistRules.progress(openTasks), calendar.today, locale)
                    } else {
                        null
                    },
                    header = { task -> headers[task.id] },
                    // Shopping (MVP-132): amounts and suggestions.
                    trailing = { if (isShopping) amountLabel(it.amount) else null },
                    suggestions = if (isShopping && editingId == null) {
                        val history = project.shopping?.history.orEmpty()
                        ShoppingRules.suggestions(fieldText, projectTasks, history).map { bought ->
                            FieldSuggestion(suggestionLabel(bought, ShoppingRules.aisles(project))) {
                                scope.launchWrite {
                                    repository.pickSuggestion(projectId = project.id, item = bought)
                                        ?.let { addedId = it }
                                }
                                fieldText = ""
                            }
                        }
                    } else {
                        emptyList()
                    },
                )
            }
        }
    }
}

/** The id [TasksRoute] keeps for "All projects" in its chosen project: no project has it. */
private const val ALL_PROJECTS_ID = 0L

private const val PROJECT_PAGE_NONE = 0
private const val PROJECT_PAGE_NEW = 1
private const val PROJECT_PAGE_RENAME = 2

/**
 * Launches a repository [write] that survives the screen leaving composition. It starts at once, even on a
 * scope that is already cancelled, and runs under [NonCancellable]: DataStore runs an edit's transform in the
 * caller's context, so a plain launch that is queued or not yet dispatched when the route closes (Close, Back,
 * Home) would be cancelled and a ticked task would come back open.
 */
internal fun CoroutineScope.launchWrite(write: suspend () -> Unit): Job =
    launch(start = CoroutineStart.UNDISPATCHED) { withContext(NonCancellable) { write() } }

/** The tab to show a task just added on [tab]: that tab when it shows the task, otherwise All, which shows every open task. */
internal fun tabShowingNewTask(task: Task, tab: TaskFilter, calendar: TaskCalendar): TaskFilter =
    if (calendar.matches(task, tab)) tab else TaskFilter.ALL
