package com.elvisgastelum.einklauncher.ui.tasks.development

import com.elvisgastelum.einklauncher.domain.tasks.EffortRate
import com.elvisgastelum.einklauncher.domain.tasks.EffortStats
import com.elvisgastelum.einklauncher.domain.tasks.EffortSummary
import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.GroupSummary
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import com.elvisgastelum.einklauncher.ui.tasks.taskTitle
import com.elvisgastelum.einklauncher.ui.tasks.timer.spentText
import java.time.ZoneId
import kotlin.math.abs

/** One row of the Stats page (MVP-130), already worded: the page only draws them. */
internal sealed interface StatsEntry {
    /** A group's name over its numbers, drawn uppercase: an epic, or [NO_EPIC], on the By epic tab. */
    data class Group(val name: String) : StatsEntry

    /** A [label] at the left with its [value] at the right. */
    data class Value(val label: String, val value: String) : StatsEntry

    /** The header over the finished tasks: "FINISHED" at the left and "PLANNED → SPENT" at the right. */
    data object FinishedHeader : StatsEntry

    /** A finished task of [taskId]: its [title] and its [value], "planned → spent" points. */
    data class Finished(val taskId: Long, val title: String, val value: String) : StatsEntry

    /** A line of small text that wraps. */
    data class Note(val text: String) : StatsEntry
}

/** The two tabs of the Stats page, in order, with the [label] each shows (as the Tasks tabs write theirs). */
internal enum class StatsTab(val label: String) {
    THIS_MONTH("This month"),
    BY_EPIC("By epic"),
}

/** The left and the right text of the finished tasks' header. */
internal const val FINISHED_LABEL = "FINISHED"
internal const val PLANNED_SPENT_LABEL = "PLANNED → SPENT"

/**
 * Every row of [tab] for project [projectId] and its [tasks], on the phone's Stats page and the computer's (MVP-138). The
 * month is the one of [calendar]'s today, in [zone]; the groups are the project's [epics] in the order made, then the
 * tasks with none (MVP-131).
 */
internal fun statsEntries(
    tab: StatsTab,
    tasks: List<Task>,
    projectId: Long,
    epics: List<Epic>,
    calendar: TaskCalendar,
    zone: ZoneId,
): List<StatsEntry> {
    val rate = EffortStats.rate(tasks, projectId)
    return when (tab) {
        StatsTab.THIS_MONTH -> monthEntries(EffortStats.thisMonth(tasks, projectId, calendar, zone), rate)
        StatsTab.BY_EPIC -> epicEntries(
            groups = EffortStats.byGroup(tasks, projectId, groups = epics + null, groupOf = { EpicRules.epicOf(it, epics) }),
            rate = rate,
        )
    }
}

/**
 * The This month tab: the [summary]'s Planned, Spent and Difference, the project's [rate], then its finished tasks
 * (planned → spent) or a note that there are none, and the note on where the rate comes from.
 */
internal fun monthEntries(summary: EffortSummary, rate: EffortRate): List<StatsEntry> =
    summaryEntries(summary, "No finished tasks with effort and time this month.", withRate = listOf(rateEntry(rate))) +
        StatsEntry.Note(rateNote(rate))

/**
 * The By epic tab: the project's [rate] first, then each of [groups] in order with its Planned, Spent and Difference and
 * its finished tasks, or a note that there are none; a null group is [NO_EPIC]. The note on the rate ends it.
 */
internal fun epicEntries(groups: List<GroupSummary<Epic?>>, rate: EffortRate): List<StatsEntry> =
    listOf(rateEntry(rate)) +
        groups.flatMap { group ->
            listOf<StatsEntry>(StatsEntry.Group(group.group?.name ?: NO_EPIC)) +
                summaryEntries(group.summary, "No finished tasks with effort and time.", withRate = emptyList())
        } +
        StatsEntry.Note(rateNote(rate))

/**
 * Planned, Spent and Difference of [summary], then [withRate] (the rate row, when it goes here), then the finished tasks
 * under their header, or [none] as a note.
 */
private fun summaryEntries(summary: EffortSummary, none: String, withRate: List<StatsEntry>): List<StatsEntry> {
    val finished = if (summary.finished.isEmpty()) {
        listOf(StatsEntry.Note(none))
    } else {
        listOf<StatsEntry>(StatsEntry.FinishedHeader) + summary.finished.map {
            StatsEntry.Finished(
                taskId = it.task.id,
                title = taskTitle(it.task),
                value = "${it.planned} → ${it.spent}",
            )
        }
    }
    return listOf(
        StatsEntry.Value(label = "Planned", value = effortLabel(summary.planned)),
        StatsEntry.Value(label = "Spent", value = effortLabel(summary.spent)),
        StatsEntry.Value(label = "Difference", value = differenceLabel(summary.differencePercent)),
    ) + withRate + finished
}

private fun rateEntry(rate: EffortRate) =
    StatsEntry.Value(label = "Your rate", value = "1 pt ≈ " + spentText(rate.minutesPerPoint))

/** The difference as "+28%", "−12%" (with the minus sign), "0%", or "–" when nothing was planned. */
internal fun differenceLabel(percent: Int?): String = when {
    percent == null -> "–"
    percent > 0 -> "+$percent%"
    percent < 0 -> "−${abs(percent)}%"
    else -> "0%"
}

/** Where the rate comes from, or what it still needs while the default one is used. */
internal fun rateNote(rate: EffortRate): String =
    if (rate.isLearned) {
        "The rate comes from your last ${rate.taskCount} finished tasks that have time."
    } else {
        "1 pt is ${spentText(EffortStats.DEFAULT_MINUTES_PER_POINT)} until ${EffortStats.MIN_TASKS} finished tasks have " +
            "effort and time: ${rate.taskCount} so far."
    }
