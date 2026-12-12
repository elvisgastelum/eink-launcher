package com.elvisgastelum.einklauncher.ui.tasks.habits

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.habits.HabitDraft
import com.elvisgastelum.einklauncher.domain.habits.HabitGroup
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitRules
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.ui.tasks.launchWrite
import java.time.DayOfWeek
import java.util.Locale

private const val DEFAULT_TIMES = 3
private const val TARGET_DIGITS = 4

/**
 * The Habit tracker project [project]: its habit list ([HabitsScreen]) and the New habit page ([NewHabitPage]), opened
 * by Add with the typed text as the name. Back closes the page and makes nothing; Create stores the habit through the
 * repository and closes it, and the list then shows the page of the new habit. The page's values and the list's field
 * text are saved with the route, and a new page starts from the defaults (a yes or no habit, every day, no group). List
 * items the project still stores from an earlier type are counted for the list's hidden items' line.
 */
@Composable
internal fun HabitsRoute(
    repository: TasksRepository,
    project: Project,
    calendar: TaskCalendar,
    locale: Locale,
    title: String,
    onTitleClick: (() -> Unit)?,
    onMenu: (() -> Unit)?,
    onClose: () -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val habits by repository.habits.collectAsState(initial = null)
    val history by repository.habitHistory.collectAsState(initial = null)
    val tasks by repository.tasks.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var fieldText by rememberSaveable { mutableStateOf("") }
    var newHabitShown by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableIntStateOf(HabitKind.YES_NO.ordinal) }
    var targetText by rememberSaveable { mutableStateOf("") }
    var howOften by rememberSaveable { mutableIntStateOf(HowOften.EVERY_DAY.ordinal) }
    // The picked weekdays, one bit each (DayOfWeek.value - 1).
    var daysMask by rememberSaveable { mutableIntStateOf(0) }
    var times by rememberSaveable { mutableIntStateOf(DEFAULT_TIMES) }
    var group by rememberSaveable { mutableIntStateOf(NO_GROUP) }
    // The habit just created, which the list turns to, as a To-do project does for a task just added.
    var addedId by rememberSaveable { mutableStateOf<Long?>(null) }
    BackHandler(enabled = newHabitShown) { newHabitShown = false }

    val loadedHabits = habits
    val loadedHistory = history
    val loadedTasks = tasks
    if (loadedHabits == null || loadedHistory == null || loadedTasks == null) {
        Box(modifier.fillMaxSize())
        return
    }
    val pickedDays = DayOfWeek.entries.filter { daysMask and (1 shl (it.value - 1)) != 0 }.toSet()
    val schedule = when (HowOften.entries[howOften]) {
        HowOften.EVERY_DAY -> HabitSchedule.EveryDay
        HowOften.DAYS -> HabitSchedule.Days(pickedDays)
        HowOften.TIMES_A_WEEK -> HabitSchedule.TimesAWeek(times)
    }
    val habitKind = HabitKind.entries[kind]
    val draft = HabitDraft(
        name = name,
        kind = habitKind,
        target = if (habitKind == HabitKind.COUNT) targetText.toIntOrNull() ?: 0 else 1,
        schedule = schedule,
        group = HabitGroup.entries.getOrNull(group),
    )
    if (newHabitShown) {
        NewHabitPage(
            name = name,
            onNameChange = { name = it },
            kind = habitKind,
            onKindChange = { kind = it.ordinal },
            targetText = targetText,
            onTargetChange = { targetText = it.filter(Char::isDigit).take(TARGET_DIGITS) },
            schedule = schedule,
            times = times,
            onHowOften = { howOften = it.ordinal },
            onTimes = { times = it },
            onToggleDay = { daysMask = daysMask xor (1 shl (it.value - 1)) },
            group = draft.group,
            onGroupChange = { group = it?.ordinal ?: NO_GROUP },
            canCreate = HabitRules.isValid(draft),
            onCreate = {
                scope.launchWrite { repository.addHabit(project.id, draft)?.let { addedId = it } }
                newHabitShown = false
            },
            onBack = { newHabitShown = false },
            calendar = calendar,
            locale = locale,
            modifier = modifier,
        )
    } else {
        HabitsScreen(
            title = title,
            onTitleClick = onTitleClick,
            onMenu = onMenu,
            onClose = onClose,
            onGoHome = onGoHome,
            text = fieldText,
            onTextChange = { fieldText = it },
            onAdd = { typed ->
                // A new page starts from the defaults, with the typed text as its name.
                name = typed
                kind = HabitKind.YES_NO.ordinal
                targetText = ""
                howOften = HowOften.EVERY_DAY.ordinal
                daysMask = 0
                times = DEFAULT_TIMES
                group = NO_GROUP
                fieldText = ""
                addedId = null
                newHabitShown = true
            },
            habits = HabitRules.ofProject(loadedHabits, project.id),
            history = loadedHistory,
            calendar = calendar,
            locale = locale,
            onTick = { habit -> scope.launchWrite { repository.tickHabit(habit.id) } },
            modifier = modifier,
            // Every list item stored in the project, open or done, from before it became a Habit tracker.
            hiddenItems = loadedTasks.count { it.projectId == project.id },
            followId = addedId,
        )
    }
}

/** The saved group value of "None". */
private const val NO_GROUP = -1
