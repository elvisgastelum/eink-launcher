package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Instant

/**
 * Pure epic operations (MVP-131). A project holds its epics ([Project.epics]) and each task names its own by id
 * ([Task.epicId]). Each operation returns a new list and leaves other projects and tasks as they were.
 */
object EpicRules {
    /** The largest epic id that is stored; a larger one reads as unreadable. */
    const val MAX_ID: Long = Int.MAX_VALUE.toLong()

    private const val MINUTES_PER_HOUR = 60L

    /** Trimmed name, or null when blank. */
    fun normalizeName(name: String): String? = ProjectRules.normalizeName(name)

    /** Trimmed goal, or null when there is none. */
    fun normalizeGoal(goal: String?): String? = goal?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * The id for a new epic of [project]: never below its high mark ([Project.nextEpicId]), and above every epic it has,
     * every epic id its [tasks] still hold, and [storedIds], the ids of stored epics this build cannot read. So an id is
     * never given twice, and a new epic never takes in tasks that named a missing one.
     */
    fun nextId(project: Project, tasks: List<Task>, storedIds: Set<Long> = emptySet()): Long {
        val taken = project.epics.map { it.id } + storedIds +
            tasks.filter { it.projectId == project.id }.mapNotNull { it.epicId }
        return maxOf(project.nextEpicId ?: 1L, (taken.maxOrNull() ?: 0L) + 1)
    }

    /** Adds the epic [id] named [name] (trimmed) after the last one of project [projectId]; a blank name changes nothing. */
    fun create(projects: List<Project>, projectId: Long, id: Long, name: String, goal: String?): List<Project> {
        val normalized = normalizeName(name) ?: return projects
        val epic = Epic(id = id, name = normalized, goal = normalizeGoal(goal))
        return update(projects, projectId) { it.copy(epics = it.epics + epic, nextEpicId = id + 1) }
    }

    /** Gives epic [id] of project [projectId] a new [name] and [goal] (blank is none); a blank name changes nothing. */
    fun edit(projects: List<Project>, projectId: Long, id: Long, name: String, goal: String?): List<Project> {
        val normalized = normalizeName(name) ?: return projects
        return update(projects, projectId) { project ->
            project.copy(
                epics = project.epics.map {
                    if (it.id == id) it.copy(name = normalized, goal = normalizeGoal(goal)) else it
                },
            )
        }
    }

    /**
     * Takes epic [id] off project [projectId]; [clear] takes it off its tasks, which the caller does in the same edit. The
     * high mark goes above [id] first, so a file whose stored one is missing or too low never gives it again.
     */
    fun delete(projects: List<Project>, projectId: Long, id: Long): List<Project> =
        update(projects, projectId) { project ->
            if (project.epics.none { it.id == id }) {
                project
            } else {
                project.copy(
                    epics = project.epics.filter { it.id != id },
                    nextEpicId = maxOf(project.nextEpicId ?: 1L, id + 1),
                )
            }
        }

    /** Takes every task of [projectId] out of epic [epicId]; nothing else about them changes. */
    fun clear(tasks: List<Task>, projectId: Long, epicId: Long): List<Task> =
        tasks.map { if (it.projectId == projectId && it.epicId == epicId) it.copy(epicId = null) else it }

    /**
     * Puts task [id] in epic [epicId] while that task's project in [projects] lists it; otherwise nothing changes. Null
     * takes the task out of its epic.
     */
    fun setEpic(tasks: List<Task>, projects: List<Project>, id: Long, epicId: Long?): List<Task> = tasks.map { task ->
        val known = epicId == null ||
            projects.any { project -> project.id == task.projectId && project.epics.any { it.id == epicId } }
        if (task.id == id && known) task.copy(epicId = epicId) else task
    }

    /** The one of [epics] (its project's) [task] is in; null when it names none, or one that is not there. */
    fun epicOf(task: Task, epics: List<Epic>): Epic? = task.epicId?.let { id -> epics.firstOrNull { it.id == id } }

    /** The planned points of [tasks]; one without effort adds none. */
    fun points(tasks: List<Task>): Int = tasks.sumOf { EffortRules.normalize(it.effort) ?: 0 }

    /**
     * What [tasks], an epic's, add up to at [now]: planned and done points, the minutes spent (a running task's included,
     * [TimerRules.minutes]) and the estimate of the planned points not done at the project's [rate] ([leftMinutes]).
     */
    fun totals(tasks: List<Task>, rate: EffortRate, now: Instant): EpicTotals {
        val planned = points(tasks)
        val done = points(tasks.filter { it.isDone })
        return EpicTotals(
            planned = planned,
            done = done,
            spent = tasks.sumOf { TimerRules.minutes(it, now).toLong() }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            left = if (planned == 0) null else leftMinutes(planned - done, rate),
            finished = tasks.isNotEmpty() && tasks.all { it.isDone },
        )
    }

    /** The [totals] of each of [epics], a project's, in that order, over the ones of its [tasks] that are in it. */
    fun totalsByEpic(epics: List<Epic>, tasks: List<Task>, rate: EffortRate, now: Instant): List<Pair<Epic, EpicTotals>> {
        val byEpic = tasks.groupBy { epicOf(it, epics)?.id }
        return epics.map { it to totals(byEpic[it.id].orEmpty(), rate, now) }
    }

    /**
     * About how many minutes [points] take at [rate], as the design shows it: the nearest whole hour (half up) from one
     * hour on, the nearest minute below it, at least 1; 0 for no points. Whole numbers only.
     */
    fun leftMinutes(points: Int, rate: EffortRate): Int {
        if (points <= 0) return 0
        val minutes = points.toLong() * rate.minutes
        val nearestMinute = (2 * minutes + rate.points) / (2 * rate.points)
        if (nearestMinute < MINUTES_PER_HOUR) return nearestMinute.coerceAtLeast(1L).toInt()
        val hour = MINUTES_PER_HOUR * rate.points
        val nearestHour = (2 * minutes + hour) / (2 * hour)
        return (nearestHour * MINUTES_PER_HOUR).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun update(projects: List<Project>, id: Long, change: (Project) -> Project): List<Project> =
        projects.map { if (it.id == id) change(it) else it }
}
