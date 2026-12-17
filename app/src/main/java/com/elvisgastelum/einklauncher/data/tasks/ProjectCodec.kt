package com.elvisgastelum.einklauncher.data.tasks

import com.elvisgastelum.einklauncher.data.tasks.checklist.ChecklistCodec
import com.elvisgastelum.einklauncher.data.tasks.shopping.ShoppingCodec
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
        projects.forEach { array.put(toJson(it)) }
        return array.toString()
    }

    /**
     * Writes [projects] over the stored [json] without losing what this build cannot read: every stored entry [decode]
     * skips (an unknown type from a newer build, a blank name, a repeated id, a non-object) stays as it was, in its place.
     * A readable entry takes its new value from [projects] in its stored place, and goes when its id is no longer in
     * [projects] (a deleted project), together with every unreadable entry carrying that id. Projects not stored yet
     * follow at the end. A stored value that is not a JSON array is replaced by [projects].
     */
    fun encodeOver(json: String?, projects: List<Project>): String {
        val stored = parse(json) ?: return encode(projects)
        val next = projects.associateBy { it.id }
        val removed = decode(json).map { it.id }.filter { it !in next }.toSet()
        val readable = mutableSetOf<Long>()
        val array = JSONArray()
        for (index in 0 until stored.length()) {
            val raw = stored.opt(index)
            val entry = raw as? JSONObject
            if (entry.idOrNull() in removed) continue
            val project = decodeEntry(entry)
            if (project != null && readable.add(project.id)) {
                array.put(toJson(next.getValue(project.id), stored = entry))
            } else {
                array.put(raw)
            }
        }
        projects.filter { it.id !in readable }.forEach { array.put(toJson(it)) }
        return array.toString()
    }

    /** Every number id stored in [json], readable entries or not, so a new project never takes one of them. */
    fun storedIds(json: String?): Set<Long> {
        val stored = parse(json) ?: return emptySet()
        return (0 until stored.length()).mapNotNull { (stored.opt(it) as? JSONObject).idOrNull() }.toSet()
    }

    /** The ids of the epics stored in the entry [decode] reads project [id] from, readable or not (MVP-131). */
    fun storedEpicIds(json: String?, id: Long): Set<Long> {
        val stored = parse(json) ?: return emptySet()
        return (0 until stored.length()).mapNotNull { stored.optJSONObject(it) }
            .firstOrNull { decodeEntry(it)?.id == id }?.let(EpicCodec::storedIds).orEmpty()
    }

    /** [project]'s entry; [stored] is the one it replaces, which holds the epics this build cannot read. */
    private fun toJson(project: Project, stored: JSONObject? = null): JSONObject = JSONObject()
        .put("id", project.id)
        .put("name", project.name)
        .put("type", project.type.storageId)
        .put("order", project.order)
        .put("createdAt", project.createdAt.toString())
        .also { ChecklistCodec.writeProject(it, project) }
        // Shopping (MVP-132): optional, written only once set, so an entry without it is stored as before.
        .apply { project.shopping?.let { put(ShoppingCodec.KEY, ShoppingCodec.toJson(it)) } }
        // Epics (MVP-131): optional, written last and only when set.
        .also { EpicCodec.writeProject(it, project, stored) }

    private fun parse(json: String?): JSONArray? {
        if (json.isNullOrBlank()) return null
        return try {
            JSONArray(json)
        } catch (_: JSONException) {
            null
        }
    }

    private fun JSONObject?.idOrNull(): Long? = (this?.opt("id") as? Number)?.toLong()

    /**
     * Malformed payloads read as no projects; an entry without a number id or order, a non-blank name, a known type or a
     * created time is skipped instead of failing, and a repeated id keeps the first. A missing or malformed `shopping`
     * object reads as none ([ShoppingCodec]).
     */
    fun decode(json: String?): List<Project> {
        val array = parse(json) ?: return emptyList()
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
        return ChecklistCodec.readProject(
            entry,
            Project(
                id = id,
                name = name,
                type = type,
                order = order,
                createdAt = createdAt,
                // Shopping (MVP-132): read whatever the type, so changing the type away and back keeps it.
                shopping = ShoppingCodec.fromJson(entry.opt(ShoppingCodec.KEY)),
            ),
        ).let { EpicCodec.readProject(entry, it) }
    }
}
