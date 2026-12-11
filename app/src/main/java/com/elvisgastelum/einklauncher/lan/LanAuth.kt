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

    /**
     * The PIN was wrong; after [triesLeft] more wrong PINs a new PIN is made or, when [stopsSharing], sharing
     * stops.
     */
    data class Wrong(val triesLeft: Int, val stopsSharing: Boolean = false) : PinCheck

    /** The PIN was wrong for the last time; a new PIN was made and reported to the phone. */
    data object PinRenewed : PinCheck

    /**
     * Like [PinRenewed], but the new PIN gets fewer than a full row of tries: [untilStop] more wrong PINs
     * stop sharing.
     */
    data class PinRenewedNearStop(val untilStop: Int) : PinCheck

    /** The entry was not 6 digits; no try was used. */
    data object Malformed : PinCheck

    /** Another check is already waiting its turn; this one was not checked and used no try. */
    data object TooSoon : PinCheck

    /**
     * The [LanAuth.MAX_WRONG_PINS_PER_SESSION]th wrong PIN of this sharing session, counted whatever right
     * PINs came in between: every check is refused from now on, every browser is signed out, and the server
     * stops sharing.
     */
    data object TooManyWrongPins : PinCheck
}

/**
 * The PIN and the signed-in browsers for one sharing session. A new instance (a new PIN, no sessions) is
 * made every time sharing starts, and [endAllSessions] runs when it stops.
 *
 * Guessing is slowed three ways: [MAX_WRONG_PINS] wrong PINs in a row make a new PIN, PIN checks from
 * all browsers together run at most once per [MIN_CHECK_INTERVAL_NANOS], and the
 * [MAX_WRONG_PINS_PER_SESSION]th wrong PIN since sharing started stops sharing ([PinCheck.TooManyWrongPins],
 * reported to [onTooManyWrongPins]), so at most two new PINs are ever made and one browser cannot keep the
 * owner out by renewing the PIN every few seconds. A right PIN starts a new row for the PIN, but never
 * lowers the count since sharing started. A check that comes too early waits for its turn, unless another
 * check is already waiting, so a person typing never sees a refusal.
 */
class LanAuth(
    private val random: SecureRandom,
    private val nanoTime: () -> Long,
    private val sleep: (nanos: Long) -> Unit = ::sleepNanos,
    private val onPinRenewed: (pin: String) -> Unit = {},
    private val onTooManyWrongPins: () -> Unit = {},
) {
    private val lock = Any()
    private val sessions: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** The time the next PIN check may run, or null before the first check. */
    private var nextSlotNanos: Long? = null

    /** The current PIN: six digits, leading zeros kept. */
    @Volatile
    var pin: String = newPin(avoid = null)
        private set

    /** Wrong PINs in a row still allowed before a new PIN is made; a right PIN starts a new row. */
    @Volatile
    var triesLeft: Int = MAX_WRONG_PINS
        private set

    /** Wrong PINs entered since sharing started; a right PIN never lowers it. Guarded by [lock]. */
    private var wrongPins = 0

    /** True once [MAX_WRONG_PINS_PER_SESSION] wrong PINs were entered; it never turns back. */
    @Volatile
    var isTooManyWrongPins: Boolean = false
        private set

    /**
     * Checks [input] against the PIN. Everything but ASCII digits is dropped first, so a pasted
     * "482 913" or "482-913" counts as its digits. The comparison takes the same time for any 6 digits.
     */
    fun checkPin(input: String): PinCheck {
        if (isTooManyWrongPins) return PinCheck.TooManyWrongPins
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
            if (isTooManyWrongPins) {
                // Another check that waited its turn reached the limit first.
                return PinCheck.TooManyWrongPins
            } else if (MessageDigest.isEqual(digits.toByteArray(Charsets.US_ASCII), pin.toByteArray(Charsets.US_ASCII))) {
                triesLeft = MAX_WRONG_PINS
                PinCheck.Accepted(newSessionToken().also { sessions += it })
            } else {
                wrongPins += 1
                val untilStop = MAX_WRONG_PINS_PER_SESSION - wrongPins
                if (untilStop <= 0) {
                    isTooManyWrongPins = true
                    triesLeft = 0
                    sessions.clear()
                    PinCheck.TooManyWrongPins
                } else if (triesLeft > 1) {
                    triesLeft -= 1
                    // Whichever comes first: a new PIN, or the end of sharing.
                    if (untilStop <= triesLeft) PinCheck.Wrong(untilStop, stopsSharing = true) else PinCheck.Wrong(triesLeft)
                } else {
                    pin = newPin(avoid = pin)
                    triesLeft = MAX_WRONG_PINS
                    renewedPin = pin
                    if (untilStop < MAX_WRONG_PINS) PinCheck.PinRenewedNearStop(untilStop) else PinCheck.PinRenewed
                }
            }
        }
        // Outside the lock, so the listeners may take their own locks.
        renewedPin?.let(onPinRenewed)
        if (result == PinCheck.TooManyWrongPins) onTooManyWrongPins()
        return result
    }

    /** True when any of [tokens] belongs to a signed-in browser. */
    fun isSignedIn(tokens: List<String>): Boolean =
        !isTooManyWrongPins && tokens.any { it.length == TOKEN_CHARS && it in sessions }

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

        /**
         * The wrong PIN that stops sharing, counted since sharing started whatever right PINs came in
         * between. 15 wrong PINs in a row make two new PINs, and the 15th stops sharing instead of a third.
         */
        const val MAX_WRONG_PINS_PER_SESSION = 15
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
