package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.EpicTotals
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.ui.tasks.checklist.cutGroupName
import com.elvisgastelum.einklauncher.ui.tasks.tabLabel
import com.elvisgastelum.einklauncher.ui.tasks.timer.spentShort

// Epics (MVP-131).

/** Test tag of the Epics tab and of an epic's page. */
internal const val EPICS_SCREEN_TAG = "epicsScreen"

/** Test tag of an epic's row on the Epics tab. */
internal const val EPIC_ROW_TAG = "epicRow"

/** Test tag of an epic's progress bar. */
internal const val EPIC_PROGRESS_TAG = "epicProgress"

/** Test tag of the "+ New epic" row. */
internal const val NEW_EPIC_TAG = "newEpic"

/** Test tag of the goal field of the New epic and Edit epic pages. */
internal const val EPIC_GOAL_FIELD_TAG = "epicGoalField"

/** Title of the Epic pop-up; the task menu's entry is "Epic…". */
internal const val EPIC_TITLE = "Epic"

/** The row that opens the New epic page. */
internal const val NEW_EPIC_LABEL = "+ New epic"

/** What the Epics tab, and the computer's Epics page, say while a project has no epics, and the line under it. */
internal const val NO_EPICS_NOTE = "No epics yet."
internal const val NO_EPICS_PROMPT = "An epic groups tasks toward one goal."

/** The titles of the epic editor, on the phone and on the computer, and the label of its goal field. */
internal const val NEW_EPIC_TITLE = "New epic"
internal const val EDIT_EPIC_TITLE = "Edit epic"
internal const val EPIC_GOAL_LABEL = "Goal (optional)"

/** The question asked before an epic is deleted; [deleteEpicMessage] says what happens. */
internal const val DELETE_EPIC_QUESTION = "Delete this epic?"

/** What an amount that cannot be estimated reads, as the Stats page's difference does. */
private const val NO_ESTIMATE = "–"

/**
 * The tabs of a Development project, in order: the Tasks tabs with Epics after All. [filter] is the date filter of the
 * tab's tasks; null for Epics, which lists none.
 */
internal enum class DevelopmentTab(val filter: TaskFilter?) {
    ALL(TaskFilter.ALL),
    EPICS(null),
    TODAY(TaskFilter.TODAY),
    THIS_WEEK(TaskFilter.THIS_WEEK),
    ;

    fun label(): String = filter?.tabLabel() ?: "Epics"
}

/** An epic's goal over its numbers: "Goal: edit files and tasks from a computer". */
internal fun goalLine(goal: String): String = "Goal: $goal"

/** Under [DELETE_EPIC_QUESTION]: the epic's [name], cut so what happens to its [taskCount] tasks always shows. */
internal fun deleteEpicMessage(name: String, taskCount: Int): String {
    val shown = cutGroupName(name)
    return when (taskCount) {
        0 -> "\"$shown\" is deleted from the phone. It holds no tasks."
        1 -> "\"$shown\" is deleted from the phone. Its 1 task stays, with no epic."
        else -> "\"$shown\" is deleted from the phone. Its $taskCount tasks stay, with no epic."
    }
}

/**
 * An epic's line on the Epics tab: "21 of 34 pts · 9 h 40 m spent · ≈ 9 h left", or "13 of 13 pts · done · 8 h 15 m spent"
 * once every task is done. With nothing planned it starts "No points planned" and names no time left.
 */
internal fun epicSummary(totals: EpicTotals): String = listOfNotNull(
    if (totals.planned == 0) "No points planned" else "${totals.done} of ${effortLabel(totals.planned)}",
    "done".takeIf { totals.finished },
    "${spentShort(totals.spent)} spent",
    totals.left?.takeUnless { totals.finished }?.let { "${estimate(it)} left" },
).joinToString(" · ")

/**
 * The rows of an epic's page: Planned, Done, Spent, Left and Total. Left and Total are estimates ("≈ 9 h"), "–" while
 * nothing is planned; with no points left they are exact: "0 m", and what was spent.
 */
internal fun epicValues(totals: EpicTotals): List<Pair<String, String>> = listOf(
    "Planned" to effortLabel(totals.planned),
    "Done" to effortLabel(totals.done),
    "Spent" to spentShort(totals.spent),
    "Left" to (totals.left?.let(::estimate) ?: NO_ESTIMATE),
    "Total" to (totals.total?.let { if (totals.left == 0) spentShort(it) else estimate(it) } ?: NO_ESTIMATE),
)

private fun estimate(minutes: Int): String = if (minutes == 0) spentShort(0) else "≈ ${spentShort(minutes)}"
