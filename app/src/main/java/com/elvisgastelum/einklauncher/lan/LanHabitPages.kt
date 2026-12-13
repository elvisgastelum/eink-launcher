package com.elvisgastelum.einklauncher.lan

import com.elvisgastelum.einklauncher.data.tasks.HabitsSnapshot
import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitHeatMap
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitRules
import com.elvisgastelum.einklauncher.domain.habits.HabitShade
import com.elvisgastelum.einklauncher.domain.habits.HabitStats
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.lan.LanPages.Companion.escape
import com.elvisgastelum.einklauncher.lan.LanTasks.Companion.habitDayHref
import com.elvisgastelum.einklauncher.lan.LanTasks.Companion.habitsHref
import com.elvisgastelum.einklauncher.ui.tasks.dayDescription
import com.elvisgastelum.einklauncher.ui.tasks.habits.daysLabel
import com.elvisgastelum.einklauncher.ui.tasks.habits.doneOfDays
import com.elvisgastelum.einklauncher.ui.tasks.habits.habitLine
import com.elvisgastelum.einklauncher.ui.tasks.habits.howOftenLabel
import com.elvisgastelum.einklauncher.ui.tasks.habits.streakInWeeks
import com.elvisgastelum.einklauncher.ui.tasks.habits.streaks
import com.elvisgastelum.einklauncher.ui.tasks.habits.targetLabel
import com.elvisgastelum.einklauncher.ui.tasks.habits.weeksLabel
import com.elvisgastelum.einklauncher.ui.tasks.habits.yearSummary
import com.elvisgastelum.einklauncher.ui.tasks.monthCells
import com.elvisgastelum.einklauncher.ui.tasks.monthTitle
import com.elvisgastelum.einklauncher.ui.tasks.weekdayLetters
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

/** The views of a Habit tracker on the computer (`?view=`): its year (the default), this month, or the list. */
internal enum class HabitsMode(val param: String?, val label: String) {
    YEAR(null, "Year"),
    MONTH("month", "Month"),
    LIST("list", "List"),
    ;

    companion object {
        /** `month` and `list`; anything else, or none, is the year. */
        fun of(raw: String?): HabitsMode = entries.firstOrNull { it.param != null && it.param == raw } ?: YEAR
    }
}

/** What a Habit tracker's page shows: [project]'s habits from [read], in [mode]. */
internal data class HabitsView(val read: HabitsSnapshot, val project: Project, val mode: HabitsMode)

/**
 * The habits of a Habit tracker on the computer (design 04, "On the computer"), under the Tasks pages' top line: Year,
 * Month and List, then each habit (list order, [HabitRules.ofProject]) with its name, its line and its squares.
 *
 * - Year: the habit's whole year ([HabitHeatMap.year]) as week columns under the months' short names, and "Every day ·
 *   streak 12 · best 31 · 301 days this year", or for a count habit "8 a day · 6.1 a day on average · target met 212 days".
 * - Month: this month's days as on the phone's month page, with "Done 10 of 11 days".
 * - List: the phone's habit line and the last 7 days.
 *
 * Every square takes the phone's shade ([HabitStats]); a day before the habit's start is open, as on the phone's month
 * page. A day of this year up to today is a button that POSTs its date ([LanTasks.HABIT_DAY_PATH]), so a click ticks or
 * unticks it without a script; a later day, or one of another year, is only drawn. Names go through [escape].
 */
internal class LanHabitPages {

    fun content(view: HabitsView): String {
        val habits = HabitRules.ofProject(view.read.habits, view.project.id)
        val tabs = HabitsMode.entries.joinToString("", prefix = """<nav class="tabs" aria-label="View">""", postfix = "</nav>") { mode ->
            val current = if (mode == view.mode) """ aria-current="page"""" else ""
            """<a href="${escape(habitsHref(view.project.id, mode))}"$current>${escape(mode.label)}</a>"""
        }
        if (habits.isEmpty()) return tabs + "\n" + """<p class="empty">No habits yet.</p>"""
        val snapshot = view.read.tasks
        val month = if (view.mode == HabitsMode.MONTH) {
            "\n" + """<p class="sub" id="month">${escape(monthTitle(YearMonth.from(snapshot.calendar.today), snapshot.locale))}</p>"""
        } else {
            ""
        }
        return tabs + "\n" + """<p class="sub" id="hint">$FIX_HINT</p>""" + month + "\n" +
            habits.joinToString("\n") { habit(view, it) }
    }

    /** One habit: its name and line, and its squares in the view's form. */
    private fun habit(view: HabitsView, habit: Habit): String {
        val snapshot = view.read.tasks
        val calendar = snapshot.calendar
        val locale = snapshot.locale
        val days = view.read.history.of(habit.id)
        val (line, squares) = when (view.mode) {
            HabitsMode.YEAR -> yearLine(view, habit, days) to year(view, habit, days)
            HabitsMode.MONTH -> {
                val done = HabitStats.monthDone(habit, days, YearMonth.from(calendar.today), calendar.today)
                "Done ${doneOfDays(done)}" to month(view, habit, days)
            }
            HabitsMode.LIST -> habitLine(habit, days, calendar, locale) to week(view, habit, days)
        }
        return """<section class="habit" aria-labelledby="habit-${habit.id}"><div class="habit-head">""" +
            """<h2 class="habit-name" id="habit-${habit.id}">${escape(habit.name)}</h2>""" +
            """<p class="habit-line">${escape(line)}</p></div>""" + "\n" + squares + "</section>"
    }

    /** "Every day · streak 12 · best 31 · 301 days this year"; a count habit's "8 a day · 6.1 a day on average · target met 212 days". */
    private fun yearLine(view: HabitsView, habit: Habit, days: Map<LocalDate, Int>): String {
        val calendar = view.read.tasks.calendar
        val locale = view.read.tasks.locale
        val summary = yearSummary(habit, days, calendar, locale)
        if (habit.kind == HabitKind.COUNT) {
            val met = HabitStats.doneDays(habit, days, first = LocalDate.of(calendar.today.year, 1, 1), last = calendar.today)
            return "${targetLabel(habit.target)} · $summary on average · target met ${daysLabel(met)}"
        }
        val (streak, best) = streaks(habit, days, calendar)
        val count = { value: Int -> if (streakInWeeks(habit)) weeksLabel(value) else value.toString() }
        return "${howOftenLabel(habit.schedule, calendar, locale)} · streak ${count(streak)} · best ${count(best)} · $summary this year"
    }

    /** The year's week columns under one label cell per column: a month's short name over the column of its 1st. */
    private fun year(view: HabitsView, habit: Habit, days: Map<LocalDate, Int>): String {
        val snapshot = view.read.tasks
        val map = HabitHeatMap.year(habit, days, snapshot.calendar, snapshot.calendar.today.year)
        val labels = map.weeks.indices.joinToString("") { column ->
            val month = map.months.firstOrNull { it.first == column }?.second
            "<span>${month?.month?.getDisplayName(TextStyle.SHORT, snapshot.locale)?.let(::escape).orEmpty()}</span>"
        }
        val squares = map.weeks.flatten().joinToString("") { day -> square(view, habit, days, day.date, day.shade) }
        return """<form class="year" method="post" action="${escape(dayHref(view, habit, HabitsMode.YEAR))}">""" +
            """<div class="months" aria-hidden="true">$labels</div><div class="squares">$squares</div></form>"""
    }

    /** This month as on the phone's month page: the weekday letters, then each day with its number. */
    private fun month(view: HabitsView, habit: Habit, days: Map<LocalDate, Int>): String {
        val snapshot = view.read.tasks
        val today = snapshot.calendar.today
        val firstDay = snapshot.calendar.weekFields.firstDayOfWeek
        val letters = weekdayLetters(firstDay, snapshot.locale).joinToString("") { """<span class="wd" aria-hidden="true">${escape(it)}</span>""" }
        val cells = monthCells(YearMonth.from(today), firstDay).joinToString("") { date ->
            when {
                date == null -> "<span></span>"
                isFixable(date = date, today = today) -> {
                    val shade = HabitStats.shade(habit, days, date = date, today = today)
                    square(view, habit, days, date, shade, kind = "day", text = date.dayOfMonth.toString())
                }
                else -> """<span class="day future">${date.dayOfMonth}</span>"""
            }
        }
        return """<form class="month-days" method="post" action="${escape(dayHref(view, habit, HabitsMode.MONTH))}">$letters$cells</form>"""
    }

    /** The last 7 days, oldest first and today last, as on the phone's list. */
    private fun week(view: HabitsView, habit: Habit, days: Map<LocalDate, Int>): String {
        val today = view.read.tasks.calendar.today
        val shades = HabitStats.lastDays(habit, days, today)
        val squares = shades.withIndex().joinToString("") { (index, shade) ->
            square(view, habit, days, today.minusDays((shades.size - 1 - index).toLong()), shade)
        }
        return """<form class="week" method="post" action="${escape(dayHref(view, habit, HabitsMode.LIST))}">$squares</form>"""
    }

    /**
     * One day in [shade]: a button that POSTs its date when it can be fixed, on when done and part-way for a count short
     * of its target, as the phone's month page. Any other day is only drawn: in its shade (last year's days on the list in
     * early January), or as nothing when the map leaves it blank (days after today, and other years' days of the year's
     * first and last weeks).
     */
    private fun square(
        view: HabitsView,
        habit: Habit,
        days: Map<LocalDate, Int>,
        date: LocalDate,
        shade: HabitShade,
        kind: String = "sq",
        text: String = "",
    ): String {
        val today = view.read.tasks.calendar.today
        if (!isFixable(date = date, today = today)) {
            val drawn = if (shade == HabitShade.BLANK) "blank" else shadeClass(shade)
            return """<span class="$kind $drawn"></span>"""
        }
        val count = view.read.history.count(habit.id, date)
        val checked = when {
            HabitRules.isDone(habit, count) -> "true"
            count > 0 -> "mixed"
            else -> "false"
        }
        val classes = listOfNotNull(kind, shadeClass(shade), if (date == today) "today" else null).joinToString(" ")
        return """<button class="$classes" type="submit" name="date" value="$date" role="checkbox" aria-checked="$checked" """ +
            """aria-label="${escape(dayDescription(date, view.read.tasks.locale))}">$text</button>"""
    }

    private fun dayHref(view: HabitsView, habit: Habit, mode: HabitsMode): String =
        habitDayHref(projectId = view.project.id, habitId = habit.id, mode = mode)

    companion object {
        /** What the pages say a click does; the phone's month page says the same with "Tap". */
        const val FIX_HINT = "Click a past day to tick or untick it. Future days do nothing."

        /** A day the computer may fix: today or earlier, in today's year. [LanTasks] refuses any other. */
        fun isFixable(date: LocalDate, today: LocalDate): Boolean = !date.isAfter(today) && date.year == today.year

        /** The phone's four shades ([LanAssets.HABITS_STYLE]); a day before the habit's start is open, as an empty one. */
        fun shadeClass(shade: HabitShade): String = when (shade) {
            HabitShade.BLANK, HabitShade.EMPTY -> "s0"
            HabitShade.LIGHT -> "s1"
            HabitShade.DARK -> "s2"
            HabitShade.BLACK -> "s3"
        }
    }
}
