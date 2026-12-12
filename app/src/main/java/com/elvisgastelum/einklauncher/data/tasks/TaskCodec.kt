package com.elvisgastelum.einklauncher.data.tasks

import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Stored shape of the task list: one JSON array with one object per task. */
internal object TaskCodec {
    /** The shape before projects, stored under `tasks`: no project field, so every task reads as an Inbox task. */
    const val LEGACY_FORMAT_VERSION = 1

    /**
     * Today's shape, stored under `project_tasks`: adds `project`. Bump it when the shape changes and migrate older
     * payloads in [decode]. An optional field that older builds can skip needs no bump: `state` (a Development task's
     * state, MVP-127) is written only when set, and an unknown or missing one reads as none.
     */
    const val FORMAT_VERSION = 2

    fun encode(tasks: List<Task>): String {
        val array = JSONArray()
        tasks.forEach { task ->
            val entry = JSONObject()
                .put("id", task.id)
                .put("project", task.projectId)
                .put("text", task.text)
                .put("priority", task.priority.storageId)
                .put("order", task.order)
            task.dueDate?.let { entry.put("due", it.toString()) }
            task.doneAt?.let { entry.put("doneAt", it.toString()) }
            // Optional, added with Development projects (MVP-127): only tasks that have a state store one.
            task.state?.let { entry.put("state", it.storageId) }
            array.put(entry)
        }
        return array.toString()
    }

    /**
     * Malformed payloads or entries are dropped or defaulted instead of failing. A [LEGACY_FORMAT_VERSION] payload puts
     * every task in Inbox; a later one reads each task's project, and a missing or malformed project reads as Inbox.
     */
    fun decode(json: String?, version: Int): List<Task> {
        if (json.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(json)
        } catch (_: JSONException) {
            return emptyList()
        }
        val readsProject = version > LEGACY_FORMAT_VERSION
        val seen = mutableSetOf<Long>()
        val tasks = mutableListOf<Task>()
        for (index in 0 until array.length()) {
            val task = decodeEntry(array.optJSONObject(index), readsProject) ?: continue
            if (seen.add(task.id)) tasks += task
        }
        return tasks
    }

    private fun decodeEntry(entry: JSONObject?, readsProject: Boolean): Task? {
        if (entry == null) return null
        val id = entry.optNumber("id") ?: return null
        val order = entry.optNumber("order") ?: return null
        val text = entry.optString("text", "").trim().takeIf { entry.opt("text") is String && it.isNotEmpty() }
            ?: return null
        return Task(
            id = id,
            text = text,
            priority = TaskPriority.fromStorageId(entry.optString("priority", "")),
            dueDate = try {
                (entry.opt("due") as? String)?.let(LocalDate::parse)
            } catch (_: DateTimeParseException) {
                null
            },
            order = order,
            doneAt = try {
                (entry.opt("doneAt") as? String)?.let(Instant::parse)
            } catch (_: DateTimeParseException) {
                null
            },
            projectId = entry.optNumber("project")?.takeIf { readsProject } ?: Project.INBOX_ID,
            state = DevelopmentState.fromStorageId(entry.opt("state") as? String),
        )
    }

    private fun JSONObject.optNumber(name: String): Long? = (opt(name) as? Number)?.toLong()
}
