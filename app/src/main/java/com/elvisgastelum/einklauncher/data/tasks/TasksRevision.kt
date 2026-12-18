package com.elvisgastelum.einklauncher.data.tasks

import androidx.datastore.preferences.core.Preferences
import java.security.MessageDigest

/**
 * A mark of everything the tasks file holds: the same [id] means nothing changed, a different one that something did.
 * [id] is a hash, so it holds no text. [isTimerRunning] says some task's minutes are going up by themselves.
 */
data class TasksRevision(val id: String, val isTimerRunning: Boolean) {
    internal companion object {
        private const val ID_BYTES = 12

        /** The tab last used on the phone is left out: no other page shows it. */
        fun of(prefs: Preferences, isTimerRunning: Boolean): TasksRevision {
            val digest = MessageDigest.getInstance("SHA-256")
            prefs.asMap().filterKeys { it != TasksKeys.LAST_TAB }.entries.sortedBy { it.key.name }.forEach { (key, value) ->
                for (part in listOf(key.name, value.toString())) {
                    val bytes = part.toByteArray(Charsets.UTF_8)
                    digest.update("${bytes.size}:".toByteArray(Charsets.US_ASCII))
                    digest.update(bytes)
                }
            }
            return TasksRevision(digest.digest().take(ID_BYTES).joinToString("") { "%02x".format(it) }, isTimerRunning)
        }
    }
}
