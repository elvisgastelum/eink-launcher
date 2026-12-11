package com.elvisgastelum.einklauncher.data.tasks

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
    /** Bump it when the stored shape changes and migrate older payloads in [decode]. */
    const val FORMAT_VERSION = 1

    fun encode(tasks: List<Task>): String {
        val array = JSONArray()
        tasks.forEach { task ->
            val entry = JSONObject()
                .put("id", task.id)
                .put("text", task.text)
                .put("priority", task.priority.storageId)
                .put("order", task.order)
            task.dueDate?.let { entry.put("due", it.toString()) }
            task.doneAt?.let { entry.put("doneAt", it.toString()) }
            array.put(entry)
        }
        return array.toString()
    }

    /** Malformed payloads or entries are dropped or defaulted instead of failing. */
    @Suppress("UNUSED_PARAMETER")
    fun decode(json: String?, version: Int): List<Task> {
        if (json.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(json)
        } catch (_: JSONException) {
            return emptyList()
        }
        // Every version up to FORMAT_VERSION reads the same today; a future migration branches on [version] here.
        val seen = mutableSetOf<Long>()
        val tasks = mutableListOf<Task>()
        for (index in 0 until array.length()) {
            val task = decodeEntry(array.optJSONObject(index)) ?: continue
            if (seen.add(task.id)) tasks += task
        }
        return tasks
    }

    private fun decodeEntry(entry: JSONObject?): Task? {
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
        )
    }

    private fun JSONObject.optNumber(name: String): Long? = (opt(name) as? Number)?.toLong()
}
