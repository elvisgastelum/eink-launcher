package com.elvisgastelum.einklauncher.domain.tasks.checklist

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TimerRules
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure Checklist rules (MVP-133): steps in groups the user names, one optional date per project, and Reset. The group
 * list, its order, the date and the group used last live on the [Project]; each step names its group ([Task.group]).
 * Each function returns a new list and leaves untouched projects and tasks as they were.
 */
object ChecklistRules {
    /** How many of a checklist's steps are done, of all its steps. */
    data class Progress(val done: Int, val total: Int)

    /** Trimmed group name, or null when blank. */
    fun normalizeGroup(name: String): String? = name.trim().takeIf { it.isNotEmpty() }

    /**
     * A checklist's [tasks] in screen order: the steps without a group first, then group by group in [groups] order,
     * then the groups [groups] does not list in the order their first step comes, so no step is ever hidden. Within a
     * group, steps keep their manual order; done steps stay in their place.
     */
    fun steps(tasks: List<Task>, groups: List<String>): List<Task> {
        val byOrder = tasks.sortedWith(compareBy<Task>({ it.order }, { it.id }))
        val shown = (groups + byOrder.mapNotNull { it.group }).distinct()
        return byOrder.filter { it.group == null } + shown.flatMap { group -> byOrder.filter { it.group == group } }
    }

    /** The group header over each step of [steps] (screen order) that starts a group: step id to group name. */
    fun groupStarts(steps: List<Task>): Map<Long, String> {
        val seen = mutableSetOf<String>()
        return steps.mapNotNull { step -> step.group?.takeIf(seen::add)?.let { step.id to it } }.toMap()
    }

    /** The group Add puts the next step in: the group used last while the project still lists it; null for none. */
    fun addTarget(project: Project): String? = project.lastGroup?.takeIf { it in project.groups }

    /**
     * Adds the group [name] (trimmed) after the last group of project [id] and makes it the group used last. A name
     * the project lists already, in any case, adds nothing and makes that group the one used last. A blank name
     * changes nothing.
     */
    fun addGroup(projects: List<Project>, id: Long, name: String): List<Project> {
        val normalized = normalizeGroup(name) ?: return projects
        return projects.map { project ->
            if (project.id != id) return@map project
            val existing = project.groups.firstOrNull { it.equals(normalized, ignoreCase = true) }
            if (existing != null) {
                project.copy(lastGroup = existing)
            } else {
                project.copy(groups = project.groups + normalized, lastGroup = normalized)
            }
        }
    }

    /** Makes [name] the group used last of project [id]; a group the project does not list changes nothing. */
    fun useGroup(projects: List<Project>, id: Long, name: String): List<Project> =
        projects.map { if (it.id == id && name in it.groups) it.copy(lastGroup = name) else it }

    /** Sets or, with null, clears the one date of project [id]. */
    fun setDate(projects: List<Project>, id: Long, date: LocalDate?): List<Project> =
        projects.map { if (it.id == id) it.copy(date = date) else it }

    /**
     * Reset: unticks every step of [projectId] ([TimerRules.reopen]). It deletes nothing and changes no other field or
     * project.
     */
    fun reset(tasks: List<Task>, projectId: Long): List<Task> =
        tasks.map { if (it.projectId == projectId) TimerRules.reopen(it) else it }

    fun progress(steps: List<Task>): Progress = Progress(done = steps.count { it.isDone }, total = steps.size)

    /** Whole days from [today] to [date]: 0 on the day, negative once it has passed. */
    fun daysUntil(date: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, date)
}
