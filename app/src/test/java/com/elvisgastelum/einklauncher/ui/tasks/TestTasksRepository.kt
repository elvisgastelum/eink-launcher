package com.elvisgastelum.einklauncher.ui.tasks

import com.elvisgastelum.einklauncher.data.tasks.TasksDataStore
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import java.io.File

/** A tasks repository over its own file in [dir]; cancelling [job] (after the test) closes the store. */
internal fun testTasksRepository(job: Job, dir: File): TasksRepository =
    TasksRepository(TasksDataStore.create(CoroutineScope(Dispatchers.IO + job), File(dir, "tasks.preferences_pb")))
