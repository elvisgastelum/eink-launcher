package com.elvisgastelum.einklauncher.ui.tasks.checklist

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.checklist.ChecklistRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val SEPARATOR = " · "

/**
 * The line under a Checklist's title: its date, how far it is from [today] and how many steps are done, as
 * "Sat, Dec 19 · in 7 days · 4 of 11 done" (the year shows when the date is in another year). Without a date it is
 * only "4 of 11 done".
 */
internal fun checklistStatusLine(date: LocalDate?, progress: ChecklistRules.Progress, today: LocalDate, locale: Locale): String {
    val done = "${progress.done} of ${progress.total} done"
    if (date == null) return done
    val pattern = if (date.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy"
    val day = DateTimeFormatter.ofPattern(pattern, locale).format(date)
    return listOf(day, daysFromToday(ChecklistRules.daysUntil(date, today)), done).joinToString(SEPARATOR)
}

/** [days] from today in words: "today", "tomorrow", "in 7 days", "yesterday" or "3 days ago". */
internal fun daysFromToday(days: Long): String = when {
    days == 0L -> "today"
    days == 1L -> "tomorrow"
    days > 1L -> "in $days days"
    days == -1L -> "yesterday"
    else -> "${-days} days ago"
}

/** The add field's placeholder: "Add to Pack" for the group used last, "Add to <project name>" without one. */
internal fun checklistAddHint(project: Project): String = "Add to ${ChecklistRules.addTarget(project) ?: project.name}"
