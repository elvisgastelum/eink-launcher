package com.elvisgastelum.einklauncher.data.tasks.checklist

import com.elvisgastelum.einklauncher.domain.tasks.Project
import com.elvisgastelum.einklauncher.domain.tasks.Task
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * The Checklist fields (MVP-133) of a stored project or task entry, for ProjectCodec and TaskCodec. Every field is
 * optional and written only when set, so an entry without them is stored exactly as before, and a missing or malformed
 * value reads as its default without dropping the entry. The names are stable:
 * a project's `date` (ISO date), `groups` (array of names, in their order) and `lastGroup` (a name); a task's `group`
 * (a name). They are written under every project type, so changing the type and back keeps them.
 */
internal object ChecklistCodec {
    fun writeProject(entry: JSONObject, project: Project) {
        project.date?.let { entry.put("date", it.toString()) }
        if (project.groups.isNotEmpty()) entry.put("groups", JSONArray(project.groups))
        project.lastGroup?.let { entry.put("lastGroup", it) }
    }

    /** Group names are trimmed; blank, non-text and repeated ones are skipped. */
    fun readProject(entry: JSONObject, project: Project): Project = project.copy(
        date = readDate(entry.opt("date")),
        groups = (entry.opt("groups") as? JSONArray)
            ?.let { array -> (0 until array.length()).mapNotNull { readName(array.opt(it)) }.distinct() }
            .orEmpty(),
        lastGroup = readName(entry.opt("lastGroup")),
    )

    fun writeTask(entry: JSONObject, task: Task) {
        task.group?.let { entry.put("group", it) }
    }

    fun readTask(entry: JSONObject, task: Task): Task = task.copy(group = readName(entry.opt("group")))

    private fun readDate(value: Any?): LocalDate? = try {
        (value as? String)?.let(LocalDate::parse)
    } catch (_: DateTimeParseException) {
        null
    }

    private fun readName(value: Any?): String? = (value as? String)?.trim()?.takeIf { it.isNotEmpty() }
}
