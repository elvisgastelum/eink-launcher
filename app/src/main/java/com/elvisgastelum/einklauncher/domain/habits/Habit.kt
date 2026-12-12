package com.elvisgastelum.einklauncher.domain.habits

import java.time.DayOfWeek
import java.time.LocalDate

/** The kind of a habit. [storageId] is stored, so it never changes. */
enum class HabitKind(val storageId: String) {
    /** Done or not, once a day: read, stretch. */
    YES_NO("yes_no"),

    /** A number a day with a daily target: 8 glasses of water, 20 pages. */
    COUNT("count"),
    ;

    companion object {
        /** Null for unknown or missing ids. */
        fun fromStorageId(id: String?): HabitKind? = entries.firstOrNull { it.storageId == id }
    }
}

/** The optional group of a habit, such as a morning's steps. [storageId] is stored, so it never changes. */
enum class HabitGroup(val storageId: String) {
    MORNING("morning"),
    EVENING("evening"),
    ;

    companion object {
        /** Null for unknown or missing ids. */
        fun fromStorageId(id: String?): HabitGroup? = entries.firstOrNull { it.storageId == id }
    }
}

/** How often a habit is done. */
sealed interface HabitSchedule {
    /** Due every day. */
    data object EveryDay : HabitSchedule

    /** Due on the picked weekdays only; the other days are days off. Never empty. */
    data class Days(val days: Set<DayOfWeek>) : HabitSchedule

    /** Done [times] days a week, on any days (1 to 7). */
    data class TimesAWeek(val times: Int) : HabitSchedule

    companion object {
        const val MAX_TIMES_A_WEEK = 7
    }
}

/**
 * One habit of the Habit tracker project [projectId]. [target] is 1 for a yes or no habit, and the day's target of a count
 * habit. [since] is the day it was made, in the phone's calendar. [order] is its place among the habits; lower comes first.
 */
data class Habit(
    val id: Long,
    val projectId: Long,
    val name: String,
    val kind: HabitKind,
    val target: Int,
    val schedule: HabitSchedule,
    val group: HabitGroup?,
    val order: Long,
    val since: LocalDate,
)

/** What the New habit page makes: a [name], a [kind] with its daily [target] (ignored for yes or no), how often and a group. */
data class HabitDraft(
    val name: String,
    val kind: HabitKind,
    val target: Int,
    val schedule: HabitSchedule,
    val group: HabitGroup?,
)

/** Every habit's count per day, kept for every day: a day missing from it is 0. */
data class HabitHistory(val counts: Map<Long, Map<LocalDate, Int>> = emptyMap()) {
    /** The count of [habitId] on [date]; 0 when nothing is stored. */
    fun count(habitId: Long, date: LocalDate): Int = counts[habitId]?.get(date) ?: 0

    /** Every stored day of [habitId] with its count. */
    fun of(habitId: Long): Map<LocalDate, Int> = counts[habitId].orEmpty()
}
