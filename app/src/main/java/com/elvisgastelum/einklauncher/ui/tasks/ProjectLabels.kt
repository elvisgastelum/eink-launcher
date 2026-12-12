package com.elvisgastelum.einklauncher.ui.tasks

import com.elvisgastelum.einklauncher.domain.tasks.ProjectType

/** The name of "All projects", the row of the project pop-up and the title of its screen (with [projectTitle]). */
internal const val ALL_PROJECTS_NAME = "All projects"

/** What follows a project's name in the Tasks title: the ▾ that says the title opens the project pop-up. */
internal const val PROJECT_TITLE_MARKER = " ▾"

/** The title of a screen that shows [name]: the name and [PROJECT_TITLE_MARKER]. */
internal fun projectTitle(name: String): String = name + PROJECT_TITLE_MARKER

/** The name of a project type in the pop-ups and on the New project page, in enum order. */
internal fun ProjectType.label(): String = when (this) {
    ProjectType.SIMPLE_LIST -> "Simple list"
    ProjectType.SHOPPING -> "Shopping"
    ProjectType.CHECKLIST -> "Checklist"
    ProjectType.HABIT_TRACKER -> "Habit tracker"
    ProjectType.TO_DO -> "To-do"
    ProjectType.DEVELOPMENT -> "Development project"
}

/** The one line under the type list of the New project page that says what the picked type is. */
internal fun ProjectType.description(): String = when (this) {
    ProjectType.SIMPLE_LIST -> "Simple list: just items with a box."
    ProjectType.SHOPPING -> "Shopping: items by aisle, an amount, and Clear checked."
    ProjectType.CHECKLIST -> "Checklist: steps in groups, a date, and Reset."
    ProjectType.HABIT_TRACKER -> "Habit tracker: habits by day, with streaks and a heat map."
    ProjectType.TO_DO -> "To-do: due dates, priority, and the Today and This week tabs."
    ProjectType.DEVELOPMENT -> "Development project: epics, five states, effort and a timer."
}
