package com.elvisgastelum.einklauncher.lan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** [LanLive] with a clock the test moves and no thread: the test takes the thread's steps itself. */
class LanLiveTest {
    private val limits = LiveLimits()
    private val laptop = InetAddress.getByName("192.168.1.20")
    private var now = 0L
    private var threads = 0
    private var subscriptions = 0
    private var signalFromPhone: (() -> Unit)? = null
    private val live = LanLive(limits, nanoTime = { now }, startThread = { threads++ }) { signal ->
        subscriptions++
        signalFromPhone = signal
        AutoCloseable { subscriptions-- }
    }

    /** A page that shows [shown] of something now at [current]. */
    private inner class Page(
        shown: String = "a",
        var current: String = shown,
        val client: InetAddress = laptop,
        glance: (() -> Long)? = null,
    ) : LiveLine {
        val answers = mutableListOf<String>()
        var ended = 0
        var gone = false
        var allowed = true
        var looks = 0
        val watch = LiveWatch(known = shown, isAllowed = { allowed }, glance = glance) {
            looks++
            current
        }

        fun connect(): Boolean {
            val place = live.admit(client, watch) ?: return false
            return live.start(place, this)
        }

        override fun answer(revision: String) {
            if (gone) throw IOException("Broken pipe")
            answers += revision
        }

        override fun isGone() = gone

        override fun end() {
            ended++
        }
    }

    private fun after(millis: Long) {
        now += TimeUnit.MILLISECONDS.toNanos(millis)
        live.step()
    }

    @Test
    fun aChangeAnswersTheWaitingPageWithOnlyItsNewRevision() {
        val page = Page()
        assertTrue(page.connect())
        after(5_000)
        assertEquals("nothing changed yet", emptyList<String>(), page.answers)

        page.current = "b"
        live.signal()
        after(limits.settleMillis)

        assertEquals(listOf("b"), page.answers)
        assertEquals(1, page.ended)
        assertEquals(0, live.size)
    }

    @Test
    fun manyQuickChangesGiveOneAnswerAndTheLastOneIsNotLost() {
        val page = Page()
        page.connect()
        after(5_000)
        repeat(50) {
            page.current = "change $it"
            live.signal()
            after(limits.settleMillis / 100)
        }
        assertEquals("the burst is still settling", emptyList<String>(), page.answers)
        after(limits.settleMillis)

        assertEquals(listOf("change 49"), page.answers)
    }

    @Test
    fun aSignalThatChangesNothingThePageShowsAnswersNothing() {
        val page = Page()
        page.connect()
        after(5_000)
        live.signal()
        after(limits.settleMillis)

        assertEquals(emptyList<String>(), page.answers)
        assertEquals(1, live.size)
    }

    @Test
    fun aChangeBetweenTheLoadAndTheConnectionIsFoundWithoutAnySignal() {
        val page = Page(shown = "a", current = "b")
        page.connect()
        after(limits.firstLookMillis)

        assertEquals(listOf("b"), page.answers)
    }

    @Test
    fun aPageThatKeepsChangingIsAnsweredAboutOnceASecond() {
        val page = Page(shown = "a", current = "b")
        page.connect()
        live.signal()
        after(limits.firstLookMillis - 1)
        assertEquals(emptyList<String>(), page.answers)
        after(1)
        assertEquals(listOf("b"), page.answers)
    }

    @Test
    fun aChangeSignalledDuringALookIsLookedAtAgain() {
        lateinit var page: Page
        var looks = 0
        page = Page()
        val watch = LiveWatch(known = "a", isAllowed = { true }) {
            // The phone saves right after this look read the old revision.
            if (++looks == 1) {
                live.signal()
                "a"
            } else {
                "b"
            }
        }
        live.start(live.admit(laptop, watch)!!, page)
        after(limits.firstLookMillis)
        assertEquals(emptyList<String>(), page.answers)
        after(limits.settleMillis)

        assertEquals(listOf("b"), page.answers)
    }

    @Test
    fun aConnectionEndsAfterItsLifeWithTheSameRevisionSoALostComputerIsNoticed() {
        val page = Page()
        page.connect()
        after(limits.lifeMillis - 1)
        assertEquals(0, page.ended)
        after(1)

        assertEquals(listOf("a"), page.answers)
        assertEquals(1, page.ended)
    }

    @Test
    fun aPageThatIsGoneWhenItsAnswerIsSentStillEnds() {
        val page = Page()
        page.connect()
        page.gone = true
        after(limits.lifeMillis)

        assertEquals(1, page.ended)
        assertEquals(0, live.size)
    }

    @Test
    fun aRecheckEndsOnlyTheConnectionsNoLongerAllowedAndSendsThemNothing() {
        val signedOut = Page()
        val signedIn = Page()
        signedOut.connect()
        signedIn.connect()
        after(5_000)
        signedOut.allowed = false
        live.recheck()
        after(0)

        assertEquals(1, signedOut.ended)
        assertEquals(emptyList<String>(), signedOut.answers)
        assertEquals(0, signedIn.ended)
    }

    @Test
    fun aPageNoLongerAllowedIsToldNothingAboutAChange() {
        val page = Page()
        page.connect()
        after(5_000)
        page.current = "b"
        page.allowed = false
        live.signal()
        after(limits.settleMillis)

        assertEquals(emptyList<String>(), page.answers)
        assertEquals(1, page.ended)
    }

    @Test
    fun oneComputerGetsOnlyItsShareAndAnotherStillConnects() {
        repeat(limits.perClient) { assertTrue(Page().connect()) }
        assertFalse(Page().connect())

        assertTrue(Page(client = InetAddress.getByName("192.168.1.21")).connect())
    }

    @Test
    fun allComputersTogetherGetOnlyTheTotal() {
        repeat(limits.total) { assertTrue(Page(client = InetAddress.getByName("192.168.1.${100 + it}")).connect()) }

        assertFalse(Page(client = InetAddress.getByName("192.168.1.99")).connect())
    }

    @Test
    fun aClosedPageGivesItsPlaceToTheOneThatReplacesIt() {
        val pages = List(limits.perClient) { Page() }
        pages.forEach { it.connect() }
        pages[1].gone = true

        assertTrue(Page().connect())
        assertEquals(1, pages[1].ended)
        assertEquals(0, pages[0].ended)
    }

    @Test
    fun aPlaceThatNeverStartsIsFreedOnClose() {
        val places = List(limits.perClient) { live.admit(laptop, Page().watch)!! }
        assertNull(live.admit(laptop, Page().watch))
        places.first().close()

        assertNotNull(live.admit(laptop, Page().watch))
    }

    @Test
    fun aFolderIsLookedAtOnlyWhenAGlanceDiffers() {
        var modified = 1L
        val page = Page(glance = { modified })
        page.connect()
        after(limits.firstLookMillis)
        assertEquals(1, page.looks)
        after(limits.glanceMillis)
        after(limits.glanceMillis)
        assertEquals("the folder looks the same", 1, page.looks)

        modified = 2
        page.current = "b"
        after(limits.glanceMillis)

        assertEquals(listOf("b"), page.answers)
    }

    @Test
    fun aRevisionThatCannotBeReadKeepsThePageWaiting() {
        var broken = true
        val page = Page()
        val watch = LiveWatch(known = "a", isAllowed = { true }) { if (broken) error("storage is gone") else "b" }
        live.start(live.admit(laptop, watch)!!, page)
        after(limits.firstLookMillis)
        assertEquals(0, page.ended)
        broken = false
        live.signal()
        after(limits.settleMillis)

        assertEquals(listOf("b"), page.answers)
    }

    @Test
    fun closingEndsEveryConnectionAtOnceAndTakesNoMore() {
        val page = Page()
        page.connect()
        val late = live.admit(laptop, Page().watch)!!
        live.close()

        assertEquals(1, page.ended)
        assertEquals(emptyList<String>(), page.answers)
        assertFalse("a connection that was about to start", live.start(late, Page()))
        assertFalse(Page().connect())
    }

    @Test
    fun withNoPageConnectedNothingRunsAndNothingIsListenedTo() {
        assertEquals("no thread before the first page", 0, threads)
        val page = Page()
        page.connect()
        assertEquals(1, threads)
        live.step()
        assertEquals(1, subscriptions)

        page.current = "b"
        signalFromPhone!!()
        after(limits.firstLookMillis)
        assertEquals(1, page.ended)
        assertEquals("the page is about to come back", 1, subscriptions)
        now += TimeUnit.MILLISECONDS.toNanos(limits.lingerMillis)

        assertNull("the thread ends", live.step())
        assertEquals(0, subscriptions)
        assertTrue(Page().connect())
        assertEquals("and starts again for the next page", 2, threads)
    }

    @Test
    fun theThreadSleepsUntilTheNextThingToDo() {
        val page = Page()
        page.connect()
        after(limits.firstLookMillis)

        // Nothing is due before the connection ends: no wake-ups in between for a Tasks page.
        assertEquals(TimeUnit.MILLISECONDS.toNanos(limits.lifeMillis - limits.firstLookMillis), live.step())
    }

    @Test
    fun aPlaceStillStartingDoesNotKeepTheThreadSpinning() {
        val page = Page()
        page.connect()
        live.admit(laptop, Page().watch)
        page.current = "b"
        live.signal()
        after(limits.firstLookMillis)
        now += TimeUnit.MILLISECONDS.toNanos(limits.lingerMillis)

        assertEquals(TimeUnit.MILLISECONDS.toNanos(limits.lingerMillis), live.step())
    }

    @Test
    fun aThreadThatCannotStartEndsItsPageAndTheNextPageStillGetsOne() {
        var refusals = 1
        var started: Runnable? = null
        val flaky = LanLive(limits, nanoTime = { now }, startThread = {
            if (refusals-- > 0) throw OutOfThreads()
            started = it
        })
        val first = Page()
        try {
            flaky.start(flaky.admit(laptop, first.watch)!!, first)
            fail("The failure is not hidden")
        } catch (e: OutOfThreads) {
            // As the server's worker sees it.
        }
        assertEquals("its hold is closed", 1, first.ended)
        assertEquals(0, flaky.size)

        val second = Page()
        assertTrue(flaky.start(flaky.admit(laptop, second.watch)!!, second))
        assertNotNull("a thread serves it", started)
    }

    private class OutOfThreads : RuntimeException("unable to create native thread")

    @Test
    fun aBrokenListenerEndsTheConnectionsInsteadOfHoldingThemOpen() {
        lateinit var thread: Runnable
        val broken = LanLive(limits, nanoTime = { now }, startThread = { thread = it }) { error("no listener") }
        val page = Page()
        broken.start(broken.admit(laptop, page.watch)!!, page)
        thread.run()

        assertEquals(1, page.ended)
        assertEquals(0, broken.size)
    }
}
