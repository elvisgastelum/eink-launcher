package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority

/** Test tag of each task's state box: its 48 dp touch target, described as "<task>, <state>" (for example "Milk, To do"). */
internal const val STATE_BOX_TAG = "stateBox"

/** Test tag of a Development task row. */
internal const val STATE_ROW_TAG = "stateRow"

/** Test tag of the "Backlog · n ›" row at the end of a Development project's list. */
internal const val BACKLOG_LINK_TAG = "backlogLink"

/** Test tag of the Undo bar. */
internal const val UNDO_BAR_TAG = "undoBar"

/** Title of the long-press state pop-up and of the task menu item that opens it ("Move to…"). */
internal const val MOVE_TO_TITLE = "Move to"

/** The group of the tasks with no epic, last on the Backlog page and on the Stats page's By epic tab, and the choice that clears a task's epic. */
internal const val NO_EPIC = "No epic"

internal fun DevelopmentState.label(): String = when (this) {
    DevelopmentState.BACKLOG -> "Backlog"
    DevelopmentState.TO_DO -> "To do"
    DevelopmentState.IN_PROGRESS -> "In progress"
    DevelopmentState.IN_REVIEW -> "In review"
    DevelopmentState.DONE -> "Done"
}

/** What a state box says to accessibility services and tests: the task's text and its state. */
internal fun stateBoxDescription(text: String, state: DevelopmentState): String = "$text, ${state.label()}"

/** The "Backlog · n" label of the row that opens the Backlog page. */
internal fun backlogLinkLabel(count: Int): String = "Backlog · $count"

/** The Undo bar's text: the task and the state it moved to. */
internal fun undoLabel(text: String, state: DevelopmentState): String = "$text → ${state.label()}"

// The task page and planned effort (MVP-128).

/** Test tag of a Development task's page. */
internal const val TASK_PAGE_TAG = "developmentTaskPage"

/** Test tag of the boxed planned effort at the right of a Development row. */
internal const val EFFORT_BADGE_TAG = "effortBadge"

/** Test tag of each planned effort chip on the task page; a chip's text is its points. */
internal const val EFFORT_CHIP_TAG = "effortChip"

/** Test tag of the running task's minutes tag on its row (MVP-129). */
internal const val TIMER_TAG = "timer_tag"

/** Title of the Effort pop-up; the task menu's entry is "Effort…". */
internal const val EFFORT_TITLE = "Effort"

/** Planned effort as the Effort pop-up and accessibility services say it: "1 pt", "3 pts". */
internal fun effortLabel(points: Int): String = if (points == 1) "1 pt" else "$points pts"

/** A priority as the task page and the computer's board say it: "High", "Medium" or "Low". */
internal fun priorityWord(priority: TaskPriority): String = when (priority) {
    TaskPriority.HIGH -> "High"
    TaskPriority.MEDIUM -> "Medium"
    TaskPriority.LOW -> "Low"
}

// Spent effort (MVP-130).

/** Label of the task page's last time spent row, at its left. */
internal const val SPENT_EFFORT_LABEL = "Spent effort"

/** The spent effort at the right of that row: "≈ 1 pt", "≈ 2 pts". */
internal fun spentEffortLabel(points: Int): String = "≈ ${effortLabel(points)}"

/**
 * A state's name under its box on the task page: short, so the five boxes share one row at most text sizes. Where one
 * would be cut, the page puts them in rows of three, or of two or one when three would cut a label ([taskPageLayout]).
 */
internal fun DevelopmentState.shortLabel(): String = when (this) {
    DevelopmentState.BACKLOG -> "Backlog"
    DevelopmentState.TO_DO -> "To do"
    DevelopmentState.IN_PROGRESS -> "In prog."
    DevelopmentState.IN_REVIEW -> "Review"
    DevelopmentState.DONE -> "Done"
}
