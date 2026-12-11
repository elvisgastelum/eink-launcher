package com.elvisgastelum.einklauncher.lan

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** The answer to one PIN entry. */
sealed interface PinCheck {
    /** The PIN was right; [sessionToken] goes in the session cookie. */
    data class Accepted(val sessionToken: String) : PinCheck

    /** The PIN was wrong; [triesLeft] more wrong PINs are allowed before a new one is made. */
    data class Wrong(val triesLeft: Int) : PinCheck

    /** The PIN was wrong for the last time; a new PIN was made and reported to the phone. */
    data object PinRenewed : PinCheck

    /** The entry was not 6 digits; no try was used. */
    data object Malformed : PinCheck

    /** Another check is already waiting its turn; this one was not checked and used no try. */
    data object TooSoon : PinCheck
}

/**
 * The PIN and the signed-in browsers for one sharing session. A new instance (a new PIN, no sessions) is
 * made every time sharing starts, and [endAllSessions] runs when it stops.
 *
 * Guessing is slowed two ways: [MAX_WRONG_PINS] wrong PINs make a new PIN, and PIN checks from all
 * browsers together run at most once per [MIN_CHECK_INTERVAL_NANOS]. A check that comes too early waits
 * for its turn, unless another check is already waiting, so a person typing never sees a refusal.
 */
class LanAuth(
    private val random: SecureRandom,
    private val nanoTime: () -> Long,
    private val sleep: (nanos: Long) -> Unit = ::sleepNanos,
    private val onPinRenewed: (pin: String) -> Unit = {},
) {
    private val lock = Any()
    private val sessions: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** The time the next PIN check may run, or null before the first check. */
    private var nextSlotNanos: Long? = null

    /** The current PIN: six digits, leading zeros kept. */
    @Volatile
    var pin: String = newPin(avoid = null)
        private set

    /** Wrong PINs still allowed before a new PIN is made. */
    @Volatile
    var triesLeft: Int = MAX_WRONG_PINS
        private set

    /**
     * Checks [input] against the PIN. Everything but ASCII digits is dropped first, so a pasted
     * "482 913" or "482-913" counts as its digits. The comparison takes the same time for any 6 digits.
     */
    fun checkPin(input: String): PinCheck {
        val digits = input.filter { it in '0'..'9' }
        if (digits.length != PIN_LENGTH) return PinCheck.Malformed

        val waitNanos = synchronized(lock) {
            val now = nanoTime()
            val slot = nextSlotNanos?.let { maxOf(it, now) } ?: now
            if (slot - now > MIN_CHECK_INTERVAL_NANOS) return PinCheck.TooSoon
            nextSlotNanos = slot + MIN_CHECK_INTERVAL_NANOS
            slot - now
        }
        if (waitNanos > 0) sleep(waitNanos)

        var renewedPin: String? = null
        val result = synchronized(lock) {
            if (MessageDigest.isEqual(digits.toByteArray(Charsets.US_ASCII), pin.toByteArray(Charsets.US_ASCII))) {
                triesLeft = MAX_WRONG_PINS
                PinCheck.Accepted(newSessionToken().also { sessions += it })
            } else if (triesLeft > 1) {
                triesLeft -= 1
                PinCheck.Wrong(triesLeft)
            } else {
                pin = newPin(avoid = pin)
                triesLeft = MAX_WRONG_PINS
                renewedPin = pin
                PinCheck.PinRenewed
            }
        }
        // Outside the lock, so the listener may take its own locks.
        renewedPin?.let(onPinRenewed)
        return result
    }

    /** True when any of [tokens] belongs to a signed-in browser. */
    fun isSignedIn(tokens: List<String>): Boolean = tokens.any { it.length == TOKEN_CHARS && it in sessions }

    /** Signs every browser out; called when sharing stops. */
    fun endAllSessions() {
        sessions.clear()
    }

    private fun newPin(avoid: String?): String {
        while (true) {
            val candidate = String.format(Locale.ROOT, "%06d", random.nextInt(PIN_SPACE))
            if (candidate != avoid) return candidate
        }
    }

    private fun newSessionToken(): String {
        val bytes = ByteArray(TOKEN_BYTES)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    companion object {
        const val PIN_LENGTH = 6
        const val MAX_WRONG_PINS = 5
        const val MIN_CHECK_INTERVAL_NANOS = 1_000_000_000L
        private const val PIN_SPACE = 1_000_000

        /** 256 random bits per session. */
        private const val TOKEN_BYTES = 32
        private const val TOKEN_CHARS = 43
    }
}

private fun sleepNanos(nanos: Long) {
    Thread.sleep(nanos / 1_000_000, (nanos % 1_000_000).toInt())
}
