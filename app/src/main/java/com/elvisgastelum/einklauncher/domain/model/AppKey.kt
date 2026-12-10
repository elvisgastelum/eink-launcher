package com.elvisgastelum.einklauncher.domain.model

import android.content.ComponentName

/**
 * Stable identity of a launchable activity for one Android user profile.
 *
 * Keys favorites, custom labels and hidden apps. The [serialized] form is persisted, so its
 * format (`<flattened ComponentName>#<user serial>`) must never change. The serial is split off
 * at the last '#', so a '#' inside the component is fine; a newline is not, because favorites
 * are stored newline-separated.
 */
data class AppKey(
    /** [ComponentName.flattenToString] output, e.g. `com.example/.MainActivity`. */
    val flattenedComponent: String,
    /** `UserManager.getSerialNumberForUser`, which, unlike a UserHandle id, survives reboots. */
    val userSerial: Long,
) {
    init {
        require(flattenedComponent.isNotBlank()) { "flattenedComponent must not be blank" }
        require('\n' !in flattenedComponent) { "flattenedComponent must not contain a newline" }
        require(userSerial >= 0) { "userSerial must not be negative" }
    }

    /** Persisted form; parse it back with [parse]. */
    val serialized: String get() = "$flattenedComponent$SEPARATOR$userSerial"

    /** The component this key points at, or null when the flattened form is malformed. */
    fun componentName(): ComponentName? = ComponentName.unflattenFromString(flattenedComponent)

    companion object {
        private const val SEPARATOR = '#'

        fun of(component: ComponentName, userSerial: Long): AppKey =
            AppKey(component.flattenToString(), userSerial)

        /** Like [of], but returns null for a component that cannot be keyed instead of throwing. */
        fun ofOrNull(component: ComponentName, userSerial: Long): AppKey? =
            runCatching { of(component, userSerial) }.getOrNull()

        /** Inverse of [serialized]; returns null for anything malformed instead of throwing. */
        fun parse(serialized: String): AppKey? {
            val at = serialized.lastIndexOf(SEPARATOR)
            if (at <= 0) return null
            val serial = serialized.substring(at + 1).toLongOrNull() ?: return null
            return runCatching { AppKey(serialized.substring(0, at), serial) }.getOrNull()
        }
    }
}
