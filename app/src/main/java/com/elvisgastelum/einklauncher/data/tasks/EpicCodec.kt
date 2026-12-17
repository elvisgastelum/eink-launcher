package com.elvisgastelum.einklauncher.data.tasks

import com.elvisgastelum.einklauncher.domain.tasks.Epic
import com.elvisgastelum.einklauncher.domain.tasks.EpicRules
import com.elvisgastelum.einklauncher.domain.tasks.Project
import org.json.JSONArray
import org.json.JSONObject

/**
 * The epic fields (MVP-131) of a stored project or task entry, for ProjectCodec and TaskCodec. Every field is optional
 * and written last and only when set, so an entry without them is stored exactly as before. The names are stable: a
 * project's `epics` (an array of objects with `id`, `name` and an optional `goal`, in the order they were made) and
 * `nextEpic` (the least id a new epic can take); a task's `epic` (an epic id). They are kept under every project type.
 * An id is a whole number from 1 to [EpicRules.MAX_ID]; anything else is unreadable: it reads as none and stays stored.
 */
internal object EpicCodec {
    const val TASK_KEY = "epic"
    private const val EPICS_KEY = "epics"
    private const val NEXT_KEY = "nextEpic"

    /** Writes [project]'s epics into its new [entry], keeping what this build cannot read in the [stored] one. */
    fun writeProject(entry: JSONObject, project: Project, stored: JSONObject?) {
        epicsOver(stored?.opt(EPICS_KEY), project.epics)?.let { entry.put(EPICS_KEY, it) }
        val next: Any? = project.nextEpicId ?: stored?.opt(NEXT_KEY)?.takeIf { readId(it) == null }
        next?.let { entry.put(NEXT_KEY, it) }
    }

    fun readProject(entry: JSONObject, project: Project): Project {
        val epics = entry.opt(EPICS_KEY) as? JSONArray
        val read = epics?.let { array -> (0 until array.length()).mapNotNull { readEpic(array.opt(it)) } }.orEmpty()
        return project.copy(epics = read.distinctBy { it.id }, nextEpicId = readId(entry.opt(NEXT_KEY)))
    }

    /** Every valid epic id stored in a project's [entry], readable epics or not, so a new epic never takes one. */
    fun storedIds(entry: JSONObject): Set<Long> {
        val array = entry.opt(EPICS_KEY) as? JSONArray ?: return emptySet()
        return (0 until array.length()).mapNotNull { storedId(array.opt(it)) }.toSet()
    }

    /** [value] as an epic id; null when it is not a whole number from 1 to [EpicRules.MAX_ID]. */
    fun readId(value: Any?): Long? = (value as? Number)?.toDouble()
        ?.takeIf { it == Math.floor(it) && it >= 1 && it <= EpicRules.MAX_ID }?.toLong()

    private fun storedId(value: Any?): Long? = readId((value as? JSONObject)?.opt("id"))

    private fun readEpic(value: Any?): Epic? {
        val entry = value as? JSONObject ?: return null
        val id = readId(entry.opt("id")) ?: return null
        val name = (entry.opt("name") as? String)?.let(EpicRules::normalizeName) ?: return null
        return Epic(id = id, name = name, goal = EpicRules.normalizeGoal(entry.opt("goal") as? String))
    }

    /** [epic]'s entry; a goal that is not text in the [stored] one it replaces stays until the epic has a goal of its own. */
    private fun toJson(epic: Epic, stored: JSONObject? = null): JSONObject {
        val goal: Any? = epic.goal ?: stored?.opt("goal")?.takeIf { it !is String }
        return JSONObject()
            .put("id", epic.id)
            .put("name", epic.name)
            .apply { goal?.let { put("goal", it) } }
    }

    /**
     * [epics] written over the [stored] value as [ProjectCodec.encodeOver] writes projects: a readable entry takes its new
     * value in its place and goes when its epic was deleted, with every unreadable entry carrying that id; every other
     * unreadable entry stays in its place; new epics follow. Null when there is nothing to store. A stored value that is
     * not an array stays until the project has an epic.
     */
    private fun epicsOver(stored: Any?, epics: List<Epic>): Any? {
        val array = JSONArray()
        val written = mutableSetOf<Long>()
        if (stored is JSONArray) {
            val next = epics.associateBy { it.id }
            val removed = (0 until stored.length()).mapNotNull { readEpic(stored.opt(it))?.id }.filter { it !in next }.toSet()
            for (index in 0 until stored.length()) {
                val raw = stored.opt(index)
                if (storedId(raw) in removed) continue
                val epic = readEpic(raw)?.let { next[it.id] }
                array.put(if (epic != null && written.add(epic.id)) toJson(epic, raw as? JSONObject) else raw)
            }
            if (stored.length() == 0 && epics.isEmpty()) return stored
        } else if (epics.isEmpty()) {
            return stored
        }
        epics.filter { it.id !in written }.forEach { array.put(toJson(it)) }
        return array.takeIf { it.length() > 0 }
    }
}
