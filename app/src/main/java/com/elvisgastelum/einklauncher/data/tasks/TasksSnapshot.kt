package com.elvisgastelum.einklauncher.data.tasks

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCalendar
import java.time.ZoneId
import java.util.Locale

/**
 * One read of the tasks file ([TasksRepository.snapshot]): every [projects] and [tasks] in stored order, and the
 * [calendar], [zone] and [locale] that give "today", the week rule and the date labels at the time of the read.
 */
data class TasksSnapshot(
    val projects: List<Project>,
    val tasks: List<Task>,
    val calendar: TaskCalendar,
    val zone: ZoneId,
    val locale: Locale,
)
