package com.elvisgastelum.einklauncher.data.tasks

import com.elvisgastelum.einklauncher.domain.habits.Habit
import com.elvisgastelum.einklauncher.domain.habits.HabitGroup
import com.elvisgastelum.einklauncher.domain.habits.HabitKind
import com.elvisgastelum.einklauncher.domain.habits.HabitRules
import com.elvisgastelum.einklauncher.domain.habits.HabitSchedule
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Stored shape of the habit list (`habits`): one JSON array with one object per habit, such as
 * `{"id":2,"project":5,"name":"Water","kind":"count","target":8,"often":"days","days":[1,3,6],"group":"morning","order":2,"since":"2026-12-12"}`.
 * `kind` is `yes_no` or `count`; `target` is stored for a count habit only. `often` is `every_day`, `days` (with `days`, ISO
 * weekday numbers, Monday 1) or `times_a_week` (with `times`). `group` (`morning` or `evening`) is left out for none.
 * `since` is the local day the habit was made.
 */
internal object HabitCodec {
    fun encode(habits: List<Habit>): String {
        val array = JSONArray()
        habits.forEach { array.put(toJson(it)) }
        return array.toString()
    }

    /**
     * Writes [habits] over the stored [json] as [ProjectCodec.encodeOver] does for projects, so nothing this build cannot
     * read is lost: every stored entry [decode] skips (an unknown kind or group from a newer build, a repeated id) stays as
     * it was, in its place. A readable entry takes its new value from [habits] in its stored place, and goes when its id is
     * no longer in [habits], together with every unreadable entry carrying that id. Entries of [deletedProject], readable
     * or not, go too. Habits not stored yet follow at the end. A stored value that is not a JSON array is replaced.
     */
    fun encodeOver(json: String?, habits: List<Habit>, deletedProject: Long? = null): String {
        val stored = parse(json) ?: return encode(habits)
        val next = habits.associateBy { it.id }
        val removed = decode(json).map { it.id }.filter { it !in next }.toSet()
        val readable = mutableSetOf<Long>()
        val array = JSONArray()
        for (index in 0 until stored.length()) {
            val raw = stored.opt(index)
            val entry = raw as? JSONObject
            if (entry.number("id") in removed) continue
            if (deletedProject != null && entry.number("project") == deletedProject) continue
            val habit = decodeEntry(entry)
            if (habit != null && readable.add(habit.id)) {
                array.put(toJson(next.getValue(habit.id)))
            } else {
                array.put(raw)
            }
        }
        habits.filter { it.id !in readable }.forEach { array.put(toJson(it)) }
        return array.toString()
    }

    /** Every number id stored in [json], readable entries or not, so a new habit never takes one of them. */
    fun storedIds(json: String?): Set<Long> = entries(json).mapNotNull { it.number("id") }.toSet()

    /** The number id of every stored entry of [projectId], readable or not. */
    fun idsOfProject(json: String?, projectId: Long): Set<Long> =
        entries(json).filter { it.number("project") == projectId }.mapNotNull { it.number("id") }.toSet()

    /**
     * Malformed payloads read as no habits; an entry this build cannot read (see the class) is skipped instead of failing,
     * and a repeated id keeps the first.
     */
    fun decode(json: String?): List<Habit> {
        val array = parse(json) ?: return emptyList()
        val seen = mutableSetOf<Long>()
        val habits = mutableListOf<Habit>()
        for (index in 0 until array.length()) {
            val habit = decodeEntry(array.optJSONObject(index)) ?: continue
            if (seen.add(habit.id)) habits += habit
        }
        return habits
    }

    private fun toJson(habit: Habit): JSONObject {
        val entry = JSONObject()
            .put("id", habit.id)
            .put("project", habit.projectId)
            .put("name", habit.name)
            .put("kind", habit.kind.storageId)
        if (habit.kind == HabitKind.COUNT) entry.put("target", habit.target)
        when (val schedule = habit.schedule) {
            HabitSchedule.EveryDay -> entry.put("often", EVERY_DAY)
            is HabitSchedule.Days -> entry.put("often", DAYS)
                .put("days", JSONArray(schedule.days.map { it.value }.sorted()))
            is HabitSchedule.TimesAWeek -> entry.put("often", TIMES_A_WEEK).put("times", schedule.times)
        }
        habit.group?.let { entry.put("group", it.storageId) }
        return entry.put("order", habit.order).put("since", habit.since.toString())
    }

    private fun decodeEntry(entry: JSONObject?): Habit? {
        if (entry == null) return null
        val id = entry.number("id") ?: return null
        val project = entry.number("project") ?: return null
        val order = entry.number("order") ?: return null
        val name = (entry.opt("name") as? String)?.let(HabitRules::normalizeName) ?: return null
        val kind = HabitKind.fromStorageId(entry.opt("kind") as? String) ?: return null
        val target = when (kind) {
            HabitKind.YES_NO -> 1
            HabitKind.COUNT -> entry.int("target")?.takeIf { it in 1..HabitRules.MAX_TARGET } ?: return null
        }
        val schedule = decodeSchedule(entry) ?: return null
        val group = when (val raw = entry.opt("group")) {
            null, JSONObject.NULL -> null
            else -> HabitGroup.fromStorageId(raw as? String) ?: return null
        }
        val since = try {
            (entry.opt("since") as? String)?.let(LocalDate::parse)
        } catch (_: DateTimeParseException) {
            null
        } ?: return null
        return Habit(id, project, name, kind, target, schedule, group, order, since)
    }

    private fun decodeSchedule(entry: JSONObject): HabitSchedule? = when (entry.opt("often")) {
        EVERY_DAY -> HabitSchedule.EveryDay
        DAYS -> {
            val array = entry.opt("days") as? JSONArray
            val days = array?.let { (0 until it.length()).map { index -> (it.opt(index) as? Int)?.takeIf { day -> day in 1..7 } } }
            if (days == null || days.isEmpty() || null in days) null else HabitSchedule.Days(days.map { DayOfWeek.of(it!!) }.toSet())
        }
        TIMES_A_WEEK -> entry.int("times")?.takeIf { it in 1..HabitSchedule.MAX_TIMES_A_WEEK }?.let(HabitSchedule::TimesAWeek)
        else -> null
    }

    private fun parse(json: String?): JSONArray? {
        if (json.isNullOrBlank()) return null
        return try {
            JSONArray(json)
        } catch (_: JSONException) {
            null
        }
    }

    private fun entries(json: String?): List<JSONObject> {
        val stored = parse(json) ?: return emptyList()
        return (0 until stored.length()).mapNotNull { stored.opt(it) as? JSONObject }
    }

    private fun JSONObject?.number(name: String): Long? = (this?.opt(name) as? Number)?.toLong()

    /** A whole number stored as a JSON int. */
    private fun JSONObject.int(name: String): Int? = opt(name) as? Int

    private const val EVERY_DAY = "every_day"
    private const val DAYS = "days"
    private const val TIMES_A_WEEK = "times_a_week"
}
