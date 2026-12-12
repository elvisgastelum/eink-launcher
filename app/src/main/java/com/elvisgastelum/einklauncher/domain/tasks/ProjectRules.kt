package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Instant

/** Pure project list operations; each returns a new list and leaves untouched projects as they were. */
object ProjectRules {
    /** Projects by manual order, then id: the order of the project pop-up. */
    fun sorted(projects: List<Project>): List<Project> = projects.sortedWith(compareBy({ it.order }, { it.id }))

    /** The project Tasks opens on: the first To-do project in [sorted] order, else the first project; null when there are none. */
    fun firstToOpen(projects: List<Project>): Project? {
        val sorted = sorted(projects)
        return sorted.firstOrNull { it.type == ProjectType.TO_DO } ?: sorted.firstOrNull()
    }

    /** Trimmed name, or null when blank. */
    fun normalizeName(name: String): String? = name.trim().takeIf { it.isNotEmpty() }

    /** Appends a project named [name] (trimmed) of [type] after the last one; a blank name leaves the list unchanged. */
    fun create(projects: List<Project>, id: Long, name: String, type: ProjectType, now: Instant): List<Project> {
        val normalized = normalizeName(name) ?: return projects
        val order = (projects.maxOfOrNull { it.order } ?: 0L) + 1
        return projects + Project(id = id, name = normalized, type = type, order = order, createdAt = now)
    }

    /** A blank name leaves the list unchanged. */
    fun rename(projects: List<Project>, id: Long, name: String): List<Project> {
        val normalized = normalizeName(name) ?: return projects
        return projects.map { if (it.id == id) it.copy(name = normalized) else it }
    }

    /** Only the type changes: the project's tasks and every field they store stay as they are. */
    fun setType(projects: List<Project>, id: Long, type: ProjectType): List<Project> =
        projects.map { if (it.id == id) it.copy(type = type) else it }

    fun delete(projects: List<Project>, id: Long): List<Project> = projects.filter { it.id != id }

    /**
     * The id for a new project: above every project's id, above every task's project id (so a task whose project is
     * missing never joins a new one) and at least [storedNext], the stored high mark, so a deleted project's id is never
     * given again. 2 for an empty store, as Inbox is 1.
     */
    fun nextId(projects: List<Project>, tasks: List<Task>, storedNext: Long?): Long = maxOf(
        storedNext ?: (Project.INBOX_ID + 1),
        (projects.maxOfOrNull { it.id } ?: 0L) + 1,
        (tasks.maxOfOrNull { it.projectId } ?: 0L) + 1,
    )
}
