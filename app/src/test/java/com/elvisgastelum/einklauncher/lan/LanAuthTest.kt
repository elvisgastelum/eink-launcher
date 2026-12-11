package com.elvisgastelum.einklauncher.lan

import java.security.SecureRandom
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanAuthTest {
    private var now = 0L
    private val slept = mutableListOf<Long>()
    private val renewedPins = mutableListOf<String>()
    private var lockouts = 0

    /** By default sleeping moves the fake clock, like a real wait would. */
    private fun auth(
        random: SecureRandom = SequenceRandom(482913, 105726, 777),
        sleepMovesClock: Boolean = true,
    ) = LanAuth(
        random = random,
        nanoTime = { now },
        sleep = { nanos ->
            slept += nanos
            if (sleepMovesClock) now += nanos
        },
        onPinRenewed = { renewedPins += it },
        onTooManyWrongPins = { lockouts++ },
    )

    @Test
    fun pinIsSixRandomDigitsWithLeadingZerosKept() {
        assertEquals("482913", auth().pin)
        assertEquals("000042", auth(SequenceRandom(42)).pin)
        val real = LanAuth(SecureRandom(), nanoTime = System::nanoTime)
        assertTrue(real.pin.matches(Regex("[0-9]{6}")))
    }

    @Test
    fun correctPinOpensASessionWithA256BitToken() {
        val auth = auth()
        val check = auth.checkPin("482913")
        assertTrue(check is PinCheck.Accepted)
        val token = (check as PinCheck.Accepted).sessionToken
        assertEquals(32, Base64.getUrlDecoder().decode(token).size)
        assertTrue(auth.isSignedIn(listOf("other", token)))
        assertFalse(auth.isSignedIn(listOf("other")))
        assertFalse(auth.isSignedIn(emptyList()))
    }

    @Test
    fun separatorsInAPastedPinAreIgnored() {
        assertTrue(auth().checkPin(" 482 913 ") is PinCheck.Accepted)
        assertTrue(auth().checkPin("482-913") is PinCheck.Accepted)
    }

    @Test
    fun wrongPinsCountDownTriesLeft() {
        val auth = auth()
        assertEquals(PinCheck.Wrong(4), auth.checkPin("111111"))
        assertEquals(PinCheck.Wrong(3), auth.checkPin("111111"))
        assertEquals(3, auth.triesLeft)
    }

    @Test
    fun fiveWrongPinsMakeANewPinAndReportIt() {
        val auth = auth()
        repeat(4) { assertTrue(auth.checkPin("000000") is PinCheck.Wrong) }
        assertEquals(PinCheck.PinRenewed, auth.checkPin("000000"))
        assertEquals("105726", auth.pin)
        assertEquals(listOf("105726"), renewedPins)
        assertEquals(LanAuth.MAX_WRONG_PINS, auth.triesLeft)
        assertEquals(PinCheck.Wrong(4), auth.checkPin("482913"))
        assertTrue(auth.checkPin("105726") is PinCheck.Accepted)
    }

    @Test
    fun renewedPinNeverRepeatsTheOldOne() {
        val auth = auth(SequenceRandom(482913, 482913, 3))
        repeat(LanAuth.MAX_WRONG_PINS) { auth.checkPin("999999") }
        assertEquals("000003", auth.pin)
    }

    @Test
    fun aCorrectPinResetsTheTriesLeft() {
        val auth = auth()
        auth.checkPin("111111")
        auth.checkPin("482913")
        assertEquals(LanAuth.MAX_WRONG_PINS, auth.triesLeft)
    }

    @Test
    fun malformedInputUsesNoTryAndNoWait() {
        val auth = auth()
        listOf("", "12345", "1234567", "abcdef", "12345a", "١٢٣٤٥٦").forEach {
            assertEquals("'$it'", PinCheck.Malformed, auth.checkPin(it))
        }
        assertEquals(LanAuth.MAX_WRONG_PINS, auth.triesLeft)
        assertTrue(slept.isEmpty())
    }

    @Test
    fun aCheckSoonerThanTheGapWaitsForItsTurn() {
        val auth = auth()
        assertEquals(PinCheck.Wrong(4), auth.checkPin("111111"))
        now += LanAuth.MIN_CHECK_INTERVAL_NANOS / 2
        assertEquals(PinCheck.Wrong(3), auth.checkPin("111111"))
        assertEquals(listOf(LanAuth.MIN_CHECK_INTERVAL_NANOS / 2), slept)
        assertEquals(LanAuth.MIN_CHECK_INTERVAL_NANOS, now)
    }

    @Test
    fun onlyOneCheckWaitsAtATimeAndTheRestAreRefusedWithoutUsingATry() {
        val auth = auth(sleepMovesClock = false)
        assertEquals(PinCheck.Wrong(4), auth.checkPin("111111"))
        assertEquals(PinCheck.Wrong(3), auth.checkPin("111111"))
        // A third check would wait two gaps: it is refused, even with the right PIN.
        assertEquals(PinCheck.TooSoon, auth.checkPin("482913"))
        assertEquals(3, auth.triesLeft)
        now += LanAuth.MIN_CHECK_INTERVAL_NANOS * 2
        assertTrue(auth.checkPin("482913") is PinCheck.Accepted)
    }

    @Test
    fun signedInBrowsersStaySignedInWhenThePinIsRenewed() {
        val auth = auth()
        val token = (auth.checkPin("482913") as PinCheck.Accepted).sessionToken
        repeat(LanAuth.MAX_WRONG_PINS) { auth.checkPin("000000") }
        assertNotEquals("482913", auth.pin)
        assertTrue(auth.isSignedIn(listOf(token)))
    }

    @Test
    fun endingAllSessionsSignsEveryoneOut() {
        val auth = auth()
        val token = (auth.checkPin("482913") as PinCheck.Accepted).sessionToken
        auth.endAllSessions()
        assertFalse(auth.isSignedIn(listOf(token)))
    }

    @Test
    fun theThirdNewPinStopsEveryCheckInsteadAfterFifteenWrongPins() {
        // Only two new PINs are ever made: SequenceRandom fails if a third is asked for.
        val auth = auth(SequenceRandom(482913, 105726, 333333))
        repeat(2) {
            repeat(LanAuth.MAX_WRONG_PINS - 1) { assertTrue(auth.checkPin("000000") is PinCheck.Wrong) }
            assertEquals(PinCheck.PinRenewed, auth.checkPin("000000"))
        }
        repeat(LanAuth.MAX_WRONG_PINS - 1) { assertTrue(auth.checkPin("000000") is PinCheck.Wrong) }
        assertEquals(0, lockouts)
        assertFalse(auth.isTooManyWrongPins)

        assertEquals(PinCheck.TooManyWrongPins, auth.checkPin("000000"))

        assertEquals(listOf("105726", "333333"), renewedPins)
        assertEquals(1, lockouts)
        assertTrue(auth.isTooManyWrongPins)
        // Not even the right PIN is checked any more, and no further try waits for a turn.
        val sleeps = slept.size
        assertEquals(PinCheck.TooManyWrongPins, auth.checkPin("333333"))
        assertEquals(PinCheck.TooManyWrongPins, auth.checkPin("000000"))
        assertEquals(sleeps, slept.size)
        assertEquals(1, lockouts)
    }

    @Test
    fun aRightPinBetweenRoundsDoesNotResetTheCountOfNewPins() {
        val auth = auth(SequenceRandom(482913, 105726, 333333))
        repeat(LanAuth.MAX_WRONG_PINS) { auth.checkPin("000000") }
        assertTrue(auth.checkPin("105726") is PinCheck.Accepted)
        repeat(LanAuth.MAX_WRONG_PINS) { auth.checkPin("000000") }
        assertTrue(auth.checkPin("333333") is PinCheck.Accepted)
        repeat(LanAuth.MAX_WRONG_PINS - 1) { auth.checkPin("000000") }
        assertEquals(PinCheck.TooManyWrongPins, auth.checkPin("000000"))
    }

    @Test
    fun tooManyWrongPinsSignsEveryoneOut() {
        val auth = auth(SequenceRandom(482913, 105726, 333333))
        val token = (auth.checkPin("482913") as PinCheck.Accepted).sessionToken
        repeat(LanAuth.MAX_WRONG_PINS_PER_SESSION) { auth.checkPin("000000") }
        assertTrue(auth.isTooManyWrongPins)
        assertFalse(auth.isSignedIn(listOf(token)))
    }

    @Test
    fun rightPinsInBetweenNeverResetTheWrongPinTotal() {
        // No new PIN is made here: SequenceRandom fails if one is asked for.
        val auth = auth(SequenceRandom(482913))
        repeat(3) {
            repeat(LanAuth.MAX_WRONG_PINS - 1) { assertTrue(auth.checkPin("000000") is PinCheck.Wrong) }
            assertTrue(auth.checkPin("482913") is PinCheck.Accepted)
        }
        repeat(2) { assertTrue(auth.checkPin("000000") is PinCheck.Wrong) }

        assertEquals(PinCheck.TooManyWrongPins, auth.checkPin("000000"))
        assertEquals(1, lockouts)
    }


    @Test
    fun theLastRowOfWrongPinsSaysItStopsSharingInsteadOfMakingANewPin() {
        val auth = auth(SequenceRandom(482913, 105726, 333333))
        repeat(2 * LanAuth.MAX_WRONG_PINS) { auth.checkPin("000000") }
        assertEquals(PinCheck.Wrong(4, stopsSharing = true), auth.checkPin("000000"))
        // Earlier rows end in a new PIN, and say only the tries left.
        val fresh = auth(SequenceRandom(482913, 105726))
        assertEquals(PinCheck.Wrong(4), fresh.checkPin("000000"))
    }


    @Test
    fun aNewPinThatGetsLessThanAFullRowSaysHowManyWrongPinsAreLeft() {
        val auth = auth(SequenceRandom(482913, 105726))
        repeat(2) {
            repeat(LanAuth.MAX_WRONG_PINS - 1) { auth.checkPin("000000") }
            assertTrue(auth.checkPin("482913") is PinCheck.Accepted)
        }
        auth.checkPin("000000")
        assertTrue(auth.checkPin("482913") is PinCheck.Accepted)
        repeat(LanAuth.MAX_WRONG_PINS - 1) { assertTrue(auth.checkPin("000000") is PinCheck.Wrong) }

        assertEquals(PinCheck.PinRenewedNearStop(1), auth.checkPin("000000"))
        assertEquals(listOf("105726"), renewedPins)
        assertEquals(PinCheck.TooManyWrongPins, auth.checkPin("000000"))
    }

}
