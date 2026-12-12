package com.elvisgastelum.einklauncher.data.tasks

import com.elvisgastelum.einklauncher.domain.habits.HabitHistory
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Stored shape of every habit's history (`habit_history`): one JSON object keyed by habit id, each holding its days
 * (ISO dates) with that day's count, such as `{"2":{"2026-12-11":8,"2026-12-12":5}}`. Only days with a count above 0
 * are stored. Every day is kept: nothing prunes it.
 */
internal object HabitHistoryCodec {
    /** Malformed payloads read as no history; a habit, day or count this build cannot read is skipped. */
    fun decode(json: String?): HabitHistory {
        val stored = parse(json) ?: return HabitHistory()
        val counts = mutableMapOf<Long, Map<LocalDate, Int>>()
        for (key in stored.keys()) {
            val id = key.toLongOrNull() ?: continue
            val days = stored.opt(key) as? JSONObject ?: continue
            val read = mutableMapOf<LocalDate, Int>()
            for (day in days.keys()) {
                val date = day.toDateOrNull() ?: continue
                val count = (days.opt(day) as? Int)?.takeIf { it > 0 } ?: continue
                read[date] = count
            }
            if (read.isNotEmpty()) counts[id] = read
        }
        return HabitHistory(counts)
    }

    /** Every number id stored in [json] as a habit key, so a new habit never takes one of them. */
    fun storedIds(json: String?): Set<Long> = parse(json)?.keys()?.asSequence()?.mapNotNull { it.toLongOrNull() }?.toSet().orEmpty()

    /**
     * [json] with [habitId]'s count on [date] set to [count]; a count of 0 removes the day, and a habit left with no day
     * goes. Every other stored entry stays as it was, readable or not. Null when nothing is left. A stored value that is
     * not a JSON object is replaced.
     */
    fun withCount(json: String?, habitId: Long, date: LocalDate, count: Int): String? {
        val stored = parse(json) ?: JSONObject()
        val key = habitId.toString()
        val days = stored.opt(key) as? JSONObject ?: JSONObject()
        if (count > 0) days.put(date.toString(), count) else days.remove(date.toString())
        if (days.length() > 0) stored.put(key, days) else stored.remove(key)
        return stored.takeIf { it.length() > 0 }?.toString()
    }

    /** [json] without the days of [habitIds]; every other entry stays as it was. Null when nothing is left. */
    fun without(json: String?, habitIds: Set<Long>): String? {
        val stored = parse(json) ?: return json
        habitIds.forEach { stored.remove(it.toString()) }
        return stored.takeIf { it.length() > 0 }?.toString()
    }

    private fun parse(json: String?): JSONObject? {
        if (json.isNullOrBlank()) return null
        return try {
            JSONObject(json)
        } catch (_: JSONException) {
            null
        }
    }

    private fun String.toDateOrNull(): LocalDate? = try {
        LocalDate.parse(this)
    } catch (_: DateTimeParseException) {
        null
    }
}
