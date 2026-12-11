package com.elvisgastelum.einklauncher.domain.tasks

import java.time.Duration
import java.time.Instant

/** How long a done task stays before auto clear deletes it. */
enum class AutoClearDelay(val days: Int) {
    ONE_DAY(1),
    TWO_DAYS(2),
    FIVE_DAYS(5),
    SEVEN_DAYS(7),
    ;

    companion object {
        /** Preset delay the first time auto clear is turned on. */
        val DEFAULT = SEVEN_DAYS

        /** Null when [days] is not one of the offered delays. */
        fun fromDays(days: Int?): AutoClearDelay? = entries.firstOrNull { it.days == days }
    }
}

/** Off by default, with a 7-day delay preset. */
data class AutoClear(
    val enabled: Boolean = false,
    val delay: AutoClearDelay = AutoClearDelay.DEFAULT,
) {
    /** True when auto clear is on and [task] was done at least [delay] days (24 h each) before [now]. */
    fun shouldDelete(task: Task, now: Instant): Boolean {
        val doneAt = task.doneAt ?: return false
        return enabled && !doneAt.plus(Duration.ofDays(delay.days.toLong())).isAfter(now)
    }
}
