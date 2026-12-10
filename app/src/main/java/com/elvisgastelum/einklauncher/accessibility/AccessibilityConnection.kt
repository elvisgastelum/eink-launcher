package com.elvisgastelum.einklauncher.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Something that can perform an Android global action; the accessibility service in production. */
fun interface GlobalActionPerformer {
    fun performGlobalAction(action: Int): Boolean
}

/**
 * Link between the accessibility service and the rest of the app.
 *
 * Android creates the service, not the app, so the service reaches the app only through the
 * process-wide [process] instance.
 */
class AccessibilityConnection {
    private val lock = Any()
    private var performer: GlobalActionPerformer? = null
    private val connected = MutableStateFlow(false)

    /** True only while a performer is connected. */
    val isConnected: StateFlow<Boolean> get() = connected

    fun connect(performer: GlobalActionPerformer) {
        synchronized(lock) {
            this.performer = performer
            connected.value = true
        }
    }

    /** Clears the connection only when [performer] is the current one, so a stale service cannot drop a newer one. */
    fun disconnect(performer: GlobalActionPerformer) {
        synchronized(lock) {
            if (this.performer === performer) {
                this.performer = null
                connected.value = false
            }
        }
    }

    /** Returns false when nothing is connected or the performer fails; never throws. */
    fun perform(action: Int): Boolean {
        val current = synchronized(lock) { performer } ?: return false
        return try {
            current.performGlobalAction(action)
        } catch (_: RuntimeException) {
            false
        }
    }

    companion object {
        /** The process-wide connection the service and [AccessibilitySystemActions] share by default. */
        val process = AccessibilityConnection()
    }
}
