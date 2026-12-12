package com.elvisgastelum.einklauncher.lan

import java.util.concurrent.atomic.AtomicBoolean

/**
 * What computers are doing with sharing, for the idle stop ([LAN_IDLE_STOP_MILLIS]): when one last asked for anything
 * and what is still open. The server opens a [hold] for every signed-in request and every PIN the lockout counts,
 * until its answer has gone out, so a long upload or download is never idle; signed-out probes open none. A page that stays connected to the phone (the live connection of
 * MVP-113) opens one for as long as it is connected, so an open page counts too. [touch] marks a moment of activity
 * without holding. [now] is a monotonic clock in milliseconds. Any thread.
 */
class LanActivity(private val now: () -> Long) {
    /** How many holds are open. Guarded by `this`. */
    private var open = 0

    /** When the last hold opened or closed, or the last [touch] or [restart]. Guarded by `this`. */
    private var lastAt = now()

    /** Counts idle time from now, as when sharing starts. Holds still open stay open. */
    @Synchronized
    fun restart() {
        lastAt = now()
    }

    /** Marks activity now. */
    @Synchronized
    fun touch() {
        lastAt = now()
    }

    /** Counts as activity from now until the returned hold is closed; closing it again does nothing. */
    fun hold(): AutoCloseable {
        synchronized(this) {
            open++
            lastAt = now()
        }
        val closed = AtomicBoolean(false)
        return AutoCloseable {
            if (closed.compareAndSet(false, true)) {
                synchronized(this) {
                    open--
                    lastAt = now()
                }
            }
        }
    }

    /** Milliseconds with nothing open and nothing asked: 0 while a hold is open. */
    @Synchronized
    fun idleMillis(): Long = if (open > 0) 0 else (now() - lastAt).coerceAtLeast(0)
}
