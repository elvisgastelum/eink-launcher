package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import java.time.Clock

/**
 * The one-time move to projects. While the file has no project data (no [TasksKeys.STORE_VERSION], projects or project
 * tasks), it creates Inbox, a To-do project
 * stamped with [clock]'s time, and puts in it every task stored under the old `tasks` key exactly as today's reader
 * reads it: id, text, priority, due date, order and done time are kept, and malformed entries are skipped as before.
 *
 * DataStore runs it before the first read or write of the file, and writes its result with the version in one atomic
 * edit, so an interrupted move leaves the old data as the only data and simply runs again on the next start. It adds
 * keys only: the old ones, malformed or unknown values included, stay as they were, so a downgraded build still reads
 * its tasks. Once the version is set it does nothing.
 */
internal class InboxMove(private val clock: Clock) : DataMigration<Preferences> {
    // Any project data means the move already ran: it never runs over it, even if the version were lost.
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        currentData[TasksKeys.STORE_VERSION] == null &&
            currentData[TasksKeys.PROJECTS] == null &&
            currentData[TasksKeys.PROJECT_TASKS] == null

    override suspend fun migrate(currentData: Preferences): Preferences {
        val inbox = Project(
            id = Project.INBOX_ID,
            name = Project.INBOX_NAME,
            type = ProjectType.TO_DO,
            order = Project.INBOX_ORDER,
            createdAt = clock.instant(),
        )
        val tasks = TaskCodec.decode(currentData[TasksKeys.LEGACY_TASKS], TaskCodec.LEGACY_FORMAT_VERSION)
            .map { it.copy(projectId = inbox.id) }
        return currentData.toMutablePreferences().apply {
            this[TasksKeys.PROJECTS] = ProjectCodec.encode(listOf(inbox))
            if (tasks.isNotEmpty()) this[TasksKeys.PROJECT_TASKS] = TaskCodec.encode(tasks)
            this[TasksKeys.STORE_VERSION] = TaskCodec.FORMAT_VERSION
        }.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}
