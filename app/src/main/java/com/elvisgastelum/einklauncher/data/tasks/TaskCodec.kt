package com.elvisgastelum.einklauncher.data.tasks

import com.elvisgastelum.einklauncher.data.tasks.checklist.ChecklistCodec
import com.elvisgastelum.einklauncher.domain.tasks.DevelopmentState
import com.elvisgastelum.einklauncher.domain.tasks.EffortRules
import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskPriority
import com.elvisgastelum.einklauncher.domain.tasks.TimerRules
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingData
import com.elvisgastelum.einklauncher.domain.tasks.shopping.ShoppingRules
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
     * state, MVP-127) is written only when set, and an unknown or missing one reads as none and is kept by [encodeOver];
     * `group` (a Checklist step's group, MVP-133) is written only when set, and a missing or unreadable one reads as none;
     * a Shopping item's `amount` and `aisle` (MVP-132) are written only when set, and a missing or malformed one reads as
     * none; a Development task's planned `effort` (MVP-128) is written only when set, and a missing one, or a value off
     * [EffortRules.SCALE], reads as none; its time spent (MVP-129), `minutes` (a whole number from 1 to
     * [TimerRules.MAX_MINUTES]) and `startedAt` (an instant, while it runs), is written only when set, and a missing,
     * malformed or out of range one reads as none.
     */
    const val FORMAT_VERSION = 2

    fun encode(tasks: List<Task>): String = encode(tasks, emptyMap())

    /**
     * Writes [tasks] over the stored [json] without losing a `state` this build cannot read (a state from a newer build,
     * or a value that is not text): a task that reads as no state keeps the value its stored entry has, until it gets a
     * state of its own. Only `state` is kept; other fields are written from [tasks].
     */
    fun encodeOver(json: String?, tasks: List<Task>): String = encode(tasks, unreadStates(json))

    private fun encode(tasks: List<Task>, keptStates: Map<Long, Any>): String {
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
            val state: Any? = task.state?.storageId ?: keptStates[task.id]
            state?.let { entry.put("state", it) }
            ChecklistCodec.writeTask(entry, task)
            // Shopping (MVP-132): optional, written only when set, so a task without them is stored as before.
            task.amount?.let { entry.put("amount", it) }
            task.aisle?.let { entry.put("aisle", it) }
            // Planned effort (MVP-128): optional, written last and only when set.
            task.effort?.let { entry.put("effort", it) }
            // Time spent (MVP-129): optional, after effort, written only when set.
            task.spentMinutes.takeIf { it > 0 }?.let { entry.put("minutes", it) }
            task.startedAt?.let { entry.put("startedAt", it.toString()) }
            array.put(entry)
        }
        return array.toString()
    }

    /**
     * Malformed payloads or entries are dropped or defaulted instead of failing. A [LEGACY_FORMAT_VERSION] payload puts
     * every task in Inbox; a later one reads each task's project, and a missing or malformed project reads as Inbox.
     */
    fun decode(json: String?, version: Int): List<Task> {
        val array = parse(json) ?: return emptyList()
        val readsProject = version > LEGACY_FORMAT_VERSION
        val seen = mutableSetOf<Long>()
        val tasks = mutableListOf<Task>()
        for (index in 0 until array.length()) {
            val task = decodeEntry(array.optJSONObject(index), readsProject) ?: continue
            if (seen.add(task.id)) tasks += task
        }
        return tasks
    }

    /** The stored `state` of each task, by id, that [decode] reads as no state: the entry [decode] keeps for that id. */
    private fun unreadStates(json: String?): Map<Long, Any> {
        val array = parse(json) ?: return emptyMap()
        val seen = mutableSetOf<Long>()
        val states = mutableMapOf<Long, Any>()
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index)
            val task = decodeEntry(entry, readsProject = true) ?: continue
            if (!seen.add(task.id) || task.state != null) continue
            entry?.opt("state")?.let { states[task.id] = it }
        }
        return states
    }

    private fun parse(json: String?): JSONArray? {
        if (json.isNullOrBlank()) return null
        return try {
            JSONArray(json)
        } catch (_: JSONException) {
            null
        }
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
            // Shopping (MVP-132): a missing or malformed value reads as none.
            amount = entry.optNumber("amount")?.takeIf { it in 1..ShoppingData.MAX_AMOUNT }?.toInt(),
            aisle = ShoppingRules.normalizeAisle(entry.opt("aisle") as? String),
            // Planned effort (MVP-128): a value off the scale, or not a number, reads as none.
            effort = (entry.opt("effort") as? Number)?.toDouble()?.let { stored ->
                EffortRules.SCALE.firstOrNull { it.toDouble() == stored }
            },
            // Time spent (MVP-129): minutes that are not a whole number from 0 to MAX_MINUTES (a larger one included),
            // or a start that is not an instant, read as none.
            spentMinutes = (entry.opt("minutes") as? Number)?.toDouble()
                ?.takeIf { it == Math.floor(it) && it >= 0 && it <= TimerRules.MAX_MINUTES }?.toInt() ?: 0,
            startedAt = try {
                (entry.opt("startedAt") as? String)?.let(Instant::parse)
            } catch (_: DateTimeParseException) {
                null
            },
        ).let { ChecklistCodec.readTask(entry, it) }
    }

    private fun JSONObject.optNumber(name: String): Long? = (opt(name) as? Number)?.toLong()
}
