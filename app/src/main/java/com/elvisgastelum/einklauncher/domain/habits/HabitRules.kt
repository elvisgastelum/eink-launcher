package com.elvisgastelum.einklauncher.domain.habits

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import java.time.LocalDate

/** Pure habit list operations; each returns a new list and leaves untouched habits as they were. */
object HabitRules {
    /** The highest daily target a count habit takes. */
    const val MAX_TARGET = 9_999

    /** Trimmed name, or null when blank. */
    fun normalizeName(name: String): String? = name.trim().takeIf { it.isNotEmpty() }

    /**
     * True when [draft] can be made: a non-blank name, a count habit's target from 1 to [MAX_TARGET], at least one
     * weekday for Days and 1 to [HabitSchedule.MAX_TIMES_A_WEEK] times for a number of times a week.
     */
    fun isValid(draft: HabitDraft): Boolean {
        if (normalizeName(draft.name) == null) return false
        if (draft.kind == HabitKind.COUNT && draft.target !in 1..MAX_TARGET) return false
        return when (val schedule = draft.schedule) {
            HabitSchedule.EveryDay -> true
            is HabitSchedule.Days -> schedule.days.isNotEmpty()
            is HabitSchedule.TimesAWeek -> schedule.times in 1..HabitSchedule.MAX_TIMES_A_WEEK
        }
    }

    /**
     * Appends [draft] as habit [id] of [projectId] after the last habit, made [today]; a yes or no habit's target is 1.
     * An invalid [draft] ([isValid]) leaves the list unchanged.
     */
    fun create(habits: List<Habit>, id: Long, projectId: Long, draft: HabitDraft, today: LocalDate): List<Habit> {
        if (!isValid(draft)) return habits
        val habit = Habit(
            id = id,
            projectId = projectId,
            name = normalizeName(draft.name)!!,
            kind = draft.kind,
            target = if (draft.kind == HabitKind.COUNT) draft.target else 1,
            schedule = draft.schedule,
            group = draft.group,
            order = (habits.maxOfOrNull { it.order } ?: 0L) + 1,
            since = today,
        )
        return habits + habit
    }

    /** The count a tap on today's box leaves: a yes or no habit turns between 0 and 1, a count habit adds one. */
    fun tick(habit: Habit, count: Int): Int = when (habit.kind) {
        HabitKind.YES_NO -> if (count > 0) 0 else 1
        HabitKind.COUNT -> count + 1
    }

    /**
     * The count a tap on a day of the habit's month page leaves: a done day goes back to 0, and any other day takes the
     * whole target, so a yes or no habit turns between 0 and 1.
     */
    fun fix(habit: Habit, count: Int): Int = if (isDone(habit, count)) 0 else habit.target

    /** The count the count habit page's "−" leaves: one less, never below 0. */
    fun lessOne(count: Int): Int = (count - 1).coerceAtLeast(0)

    /** True when [count] meets the habit's daily target. */
    fun isDone(habit: Habit, count: Int): Boolean = count >= habit.target

    /**
     * The habits of [projectId] in list order: those without a group first, then Morning, then Evening; within each by
     * order, then id.
     */
    fun ofProject(habits: List<Habit>, projectId: Long): List<Habit> = habits
        .filter { it.projectId == projectId }
        .sortedWith(compareBy({ it.group?.ordinal ?: -1 }, { it.order }, { it.id }))

    /**
     * The habits of Habit tracker projects among [projects], in list order. Habits of a project of another type (kept
     * for switching back), of a missing project or of a stored project this build cannot read stay out.
     */
    fun inHabitTrackers(habits: List<Habit>, projects: List<Project>): List<Habit> {
        val trackers = projects.filter { it.type == ProjectType.HABIT_TRACKER }.mapTo(HashSet()) { it.id }
        return habits.filter { it.projectId in trackers }
    }

    /** Drops every habit of [projectId]. */
    fun deleteProject(habits: List<Habit>, projectId: Long): List<Habit> = habits.filter { it.projectId != projectId }

    /** The id for a new habit: above every habit's id and at least [storedNext], so an id is never given twice. 1 for none. */
    fun nextId(habits: List<Habit>, storedNext: Long?): Long =
        maxOf(storedNext ?: 1L, (habits.maxOfOrNull { it.id } ?: 0L) + 1)
}
