package com.elvisgastelum.einklauncher.data.tasks

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.ProjectType
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.format.DateTimeParseException

/** Stored shape of the project list: one JSON array with one object per project. */
internal object ProjectCodec {
    fun encode(projects: List<Project>): String {
        val array = JSONArray()
        projects.forEach { project ->
            array.put(
                JSONObject()
                    .put("id", project.id)
                    .put("name", project.name)
                    .put("type", project.type.storageId)
                    .put("order", project.order)
                    .put("createdAt", project.createdAt.toString()),
            )
        }
        return array.toString()
    }

    /**
     * Malformed payloads read as no projects; an entry without a number id or order, a non-blank name, a known type or a
     * created time is skipped instead of failing, and a repeated id keeps the first.
     */
    fun decode(json: String?): List<Project> {
        if (json.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(json)
        } catch (_: JSONException) {
            return emptyList()
        }
        val seen = mutableSetOf<Long>()
        val projects = mutableListOf<Project>()
        for (index in 0 until array.length()) {
            val project = decodeEntry(array.optJSONObject(index)) ?: continue
            if (seen.add(project.id)) projects += project
        }
        return projects
    }

    private fun decodeEntry(entry: JSONObject?): Project? {
        if (entry == null) return null
        val id = (entry.opt("id") as? Number)?.toLong() ?: return null
        val order = (entry.opt("order") as? Number)?.toLong() ?: return null
        val name = (entry.opt("name") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val type = ProjectType.fromStorageId(entry.opt("type") as? String) ?: return null
        val createdAt = try {
            (entry.opt("createdAt") as? String)?.let(Instant::parse)
        } catch (_: DateTimeParseException) {
            null
        } ?: return null
        return Project(id = id, name = name, type = type, order = order, createdAt = createdAt)
    }
}
