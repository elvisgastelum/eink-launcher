package com.elvisgastelum.einklauncher.lan

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LanSharingControllerTest {
    private val home = WifiState(name = "Home-5G", addresses = setOf(HOST))
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val server = FakeServer { scope.testScheduler.currentTime }
    private val wifi = FakeWifi(home)
    private val worker = QueueExecutor()
    private val controller = LanSharingController(server, wifi, worker, scope)

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun startSharesAndIsBusyUntilTheServerAnswers() {
        controller.start()
        assertTrue(controller.busy.value)

        worker.runAll()

        assertEquals(running(), controller.serverState.value)
        assertFalse(controller.busy.value)
        assertNull(controller.stopReason.value)
        assertEquals(1, server.starts)
    }

    @Test
    fun theSharingWatchNeverAsksForTheWifiName() {
        controller.start()
        worker.runAll()

        assertTrue(wifi.asked.isNotEmpty())
        assertTrue(wifi.asked.none { it })
    }

    @Test
    fun stopStopsTheServer() {
        controller.start()
        worker.runAll()

        controller.stop()
        assertTrue(controller.busy.value)
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertFalse(controller.busy.value)
        assertNull(controller.stopReason.value)
    }

    @Test
    fun stopBeforeTheStartRunsNeverOpensASocket() {
        controller.start()
        controller.stop()
        worker.runAll()

        assertEquals(0, server.starts)
        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertFalse(controller.busy.value)
    }

    @Test
    fun leavingWhileTheSocketIsBindingStopsTheServerRightAfter() {
        server.duringStart = { controller.stop() }

        controller.start()
        worker.runAll()

        assertEquals(1, server.starts)
        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertFalse(controller.busy.value)
        assertEquals(0, wifi.watchers)
    }

    @Test
    fun aStopFromAnotherThreadWhileBindingStillStopsTheServer() {
        val binding = CountDownLatch(1)
        val release = CountDownLatch(1)
        server.duringStart = {
            binding.countDown()
            release.await(5, TimeUnit.SECONDS)
        }
        val thread = Executors.newSingleThreadExecutor()
        val real = LanSharingController(server, wifi, thread, scope)

        real.start()
        assertTrue(binding.await(5, TimeUnit.SECONDS))
        real.stop()
        release.countDown()
        thread.submit {}.get(5, TimeUnit.SECONDS)
        thread.shutdown()

        assertEquals(LanServerState.Stopped(), real.serverState.value)
        assertFalse(real.busy.value)
    }

    @Test
    fun losingWifiWhileSharingStopsIt() {
        controller.start()
        worker.runAll()
        assertEquals(1, wifi.watchers)

        wifi.flow.value = null
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.WifiLost, controller.stopReason.value)
        assertEquals(0, wifi.watchers)
    }

    @Test
    fun movingToAnotherWifiStopsIt() {
        controller.start()
        worker.runAll()

        wifi.flow.value = WifiState(name = "Office", addresses = setOf("10.0.0.2"))
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.WifiChanged, controller.stopReason.value)
    }

    @Test
    fun movingToANetworkThatHandsOutTheSameAddressStopsIt() {
        wifi.flow.value = WifiState(name = "Home-5G", networks = mapOf("100" to setOf(HOST)))
        controller.start()
        worker.runAll()

        // Both networks for a moment, the new one with the same address: still the network the server bound on.
        wifi.flow.value = WifiState(name = "Office", networks = mapOf("100" to setOf(HOST), "101" to setOf(HOST)))
        worker.runAll()
        assertEquals(running(), controller.serverState.value)

        wifi.flow.value = WifiState(name = "Office", networks = mapOf("101" to setOf(HOST)))
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.WifiChanged, controller.stopReason.value)
    }

    @Test
    fun withTwoNetworksHoldingTheAddressAtStartItWatchesTheOneTheServerBoundOn() {
        val bound = running().copy(network = "100")
        server.nextStart = { bound }
        wifi.flow.value = WifiState(name = "Home-5G", networks = mapOf("100" to setOf(HOST), "101" to setOf(HOST)))
        controller.start()
        worker.runAll()
        assertEquals(bound, controller.serverState.value)

        // The phone settles on the other network, which hands out the same address; the socket is on the old one.
        wifi.flow.value = WifiState(name = "Office", networks = mapOf("101" to setOf(HOST)))
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.WifiChanged, controller.stopReason.value)
    }

    @Test
    fun theOtherNetworkGoingAwayKeepsSharingOnTheBoundOne() {
        val bound = running().copy(network = "100")
        server.nextStart = { bound }
        wifi.flow.value = WifiState(name = "Home-5G", networks = mapOf("100" to setOf(HOST), "101" to setOf(HOST)))
        controller.start()
        worker.runAll()

        wifi.flow.value = WifiState(name = "Home-5G", networks = mapOf("100" to setOf(HOST)))
        worker.runAll()

        assertEquals(bound, controller.serverState.value)
        assertNull(controller.stopReason.value)
    }

    @Test
    fun aWifiChangeThatKeepsTheAddressKeepsSharing() {
        controller.start()
        worker.runAll()

        wifi.flow.value = WifiState(name = "Office", addresses = setOf(HOST, "10.0.0.2"))
        worker.runAll()

        assertEquals(running(), controller.serverState.value)
        assertNull(controller.stopReason.value)
    }

    @Test
    fun startingOnAnAddressTheWifiNoLongerHasStopsAtOnce() {
        wifi.flow.value = WifiState(name = null, addresses = setOf("10.0.0.2"))

        controller.start()
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.WifiChanged, controller.stopReason.value)
        assertFalse(controller.busy.value)
    }

    @Test
    fun aStartWithoutWifiReportsWifiLost() {
        server.nextStart = { LanServerState.Stopped(LanFailure.NoWifi) }

        controller.start()
        worker.runAll()

        assertEquals(LanStopReason.WifiLost, controller.stopReason.value)
        assertFalse(controller.busy.value)
        assertEquals(0, wifi.watchers)
    }

    @Test
    fun noFreePortIsReported() {
        server.nextStart = { LanServerState.Stopped(LanFailure.PortUnavailable) }

        controller.start()
        worker.runAll()

        assertEquals(LanStopReason.PortUnavailable, controller.stopReason.value)
    }

    @Test
    fun noFreePortAfterTheWifiWentAwayIsWifiLost() {
        server.nextStart = {
            wifi.flow.value = null
            LanServerState.Stopped(LanFailure.PortUnavailable)
        }

        controller.start()
        worker.runAll()

        assertEquals(LanStopReason.WifiLost, controller.stopReason.value)
    }

    @Test
    fun aStartThatThrowsIsAServerError() {
        server.nextStart = { throw IllegalStateException("boom") }

        controller.start()
        worker.runAll()

        assertEquals(LanStopReason.ServerError, controller.stopReason.value)
        assertFalse(controller.busy.value)
    }

    @Test
    fun aStartThatThrowsAfterSayingRunningStopsTheServer() {
        server.nextStart = {
            server.state.value = running()
            throw java.util.concurrent.RejectedExecutionException("no accept thread")
        }

        controller.start()
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.ServerError, controller.stopReason.value)
        assertFalse(controller.busy.value)
        assertEquals(0, wifi.watchers)
    }

    @Test
    fun tooManyWrongPinsIsReported() {
        controller.start()
        worker.runAll()

        server.state.value = LanServerState.Stopped(LanFailure.TooManyWrongPins)

        assertEquals(LanStopReason.TooManyWrongPins, controller.stopReason.value)
        assertEquals(0, wifi.watchers)
    }

    @Test
    fun aReasonFromAnEarlierStopNeverOverwritesALaterStop() {
        controller.start()
        worker.runAll()

        wifi.flow.value = null
        controller.stop()
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertNull(controller.stopReason.value)
    }

    @Test
    fun aServerFailureWhileSharingIsReportedAndEndsTheWifiWatch() {
        controller.start()
        worker.runAll()

        server.state.value = LanServerState.Stopped(LanFailure.ServerError)
        worker.runAll()

        assertEquals(LanStopReason.ServerError, controller.stopReason.value)
        assertEquals(0, wifi.watchers)
    }

    @Test
    fun aStopForAReasonWhileSharingKeepsTheReason() {
        controller.start()
        worker.runAll()

        controller.stopBecause(LanStopReason.Idle)
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.Idle, controller.stopReason.value)
    }

    @Test
    fun aStopForAReasonWhenNotSharingGivesNoReason() {
        controller.stopBecause(LanStopReason.Idle)
        worker.runAll()

        assertNull(controller.stopReason.value)
        assertFalse(controller.busy.value)
    }

    @Test
    fun aStopForAReasonThatCutsAStartShortKeepsTheReason() {
        controller.start()
        controller.stopBecause(LanStopReason.ServerError)
        worker.runAll()

        assertEquals(0, server.starts)
        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.ServerError, controller.stopReason.value)
        assertFalse(controller.busy.value)
    }

    @Test
    fun startAndStopClearTheLastReason() {
        controller.start()
        worker.runAll()
        wifi.flow.value = null
        worker.runAll()
        assertEquals(LanStopReason.WifiLost, controller.stopReason.value)

        wifi.flow.value = home
        controller.start()
        assertNull(controller.stopReason.value)
        worker.runAll()

        controller.stopBecause(LanStopReason.Idle)
        worker.runAll()
        assertEquals(LanStopReason.Idle, controller.stopReason.value)
        controller.stop()
        assertNull(controller.stopReason.value)
    }

    @Test
    fun thirtyMinutesWithNoRequestStopsSharingAsIdle() {
        controller.start()
        worker.runAll()

        passMillis(LAN_IDLE_STOP_MILLIS - 1)
        assertTrue(server.state.value is LanServerState.Running)

        passMillis(1)
        assertTrue(controller.busy.value)
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.Idle, controller.stopReason.value)
        assertEquals(0, wifi.watchers)
    }

    @Test
    fun aRequestPutsTheIdleStopOff() {
        controller.start()
        worker.runAll()

        passMillis(20 * MINUTE)
        server.activity.hold().close()
        passMillis(LAN_IDLE_STOP_MILLIS - 1)
        worker.runAll()
        assertTrue(server.state.value is LanServerState.Running)

        passMillis(1)
        worker.runAll()

        assertEquals(LanStopReason.Idle, controller.stopReason.value)
    }

    @Test
    fun anOpenRequestOrPageKeepsSharingOnHoweverLongItTakes() {
        controller.start()
        worker.runAll()
        passMillis(MINUTE)
        val upload = server.activity.hold()

        passMillis(3 * 60 * MINUTE)
        worker.runAll()
        assertTrue(server.state.value is LanServerState.Running)

        upload.close()
        passMillis(LAN_IDLE_STOP_MILLIS)
        worker.runAll()

        assertEquals(LanStopReason.Idle, controller.stopReason.value)
    }

    @Test
    fun idleTimeCountsFromEachStart() {
        controller.start()
        worker.runAll()
        passMillis(25 * MINUTE)
        controller.stop()
        worker.runAll()

        controller.start()
        worker.runAll()
        passMillis(LAN_IDLE_STOP_MILLIS - 1)
        worker.runAll()
        assertTrue(server.state.value is LanServerState.Running)

        passMillis(1)
        worker.runAll()
        assertEquals(LanStopReason.Idle, controller.stopReason.value)
    }

    @Test
    fun theIdleWatchEndsWithSharing() {
        controller.start()
        worker.runAll()
        controller.stop()
        worker.runAll()
        val stops = server.stops

        passMillis(2 * LAN_IDLE_STOP_MILLIS)
        worker.runAll()

        assertEquals(stops, server.stops)
        assertNull(controller.stopReason.value)
        assertFalse(controller.busy.value)
    }

    @Test
    fun anIdleStopRacingAnOwnerStopKeepsNoReason() {
        controller.start()
        worker.runAll()

        passMillis(LAN_IDLE_STOP_MILLIS)
        controller.stop()
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertNull(controller.stopReason.value)
    }

    @Test
    fun aSecondStartWhileBusyIsIgnored() {
        controller.start()
        controller.start()
        worker.runAll()

        assertEquals(1, server.starts)
        assertEquals(running(), controller.serverState.value)
    }

    @Test
    fun aNewPinFromTheServerShows() {
        controller.start()
        worker.runAll()

        server.state.value = running(pin = "105726")

        assertEquals(running(pin = "105726"), controller.serverState.value)
    }

    /** A server whose requests the test makes through [activity], timed by [now] (the test's virtual time). */
    private class FakeServer(now: () -> Long) : LanServerControl {
        override val state = MutableStateFlow<LanServerState>(LanServerState.Stopped())
        override val activity = LanActivity(now)
        var stops = 0
        var nextStart: () -> LanServerState = { running() }
        var duringStart: () -> Unit = {}
        var starts = 0

        override fun start(): LanServerState {
            starts++
            duringStart()
            if (state.value is LanServerState.Running) return state.value
            return nextStart().also { state.value = it }
        }

        override fun stop() {
            stops++
            state.value = LanServerState.Stopped()
        }
    }

    private class FakeWifi(initial: WifiState?) : WifiWatcher {
        val flow = MutableStateFlow(initial)
        var watchers = 0
        val asked = mutableListOf<Boolean>()

        override fun current(): WifiState? = flow.value

        override fun updates(includeName: Boolean): Flow<WifiState?> =
            flow.onStart {
                watchers++
                asked += includeName
            }.onCompletion { watchers-- }
    }

    /** Runs queued tasks only when asked, in order, so each test decides exactly when the worker runs. */
    private class QueueExecutor : Executor {
        private val tasks = ArrayDeque<Runnable>()

        override fun execute(command: Runnable) {
            tasks += command
        }

        fun runAll() {
            while (tasks.isNotEmpty()) tasks.removeFirst().run()
        }
    }

    /** Moves the test's virtual time, which is also the server's activity clock, and runs what came due. */
    private fun passMillis(millis: Long) {
        scope.advanceTimeBy(millis)
        scope.runCurrent()
    }

    private companion object {
        const val HOST = "192.168.1.5"
        const val MINUTE = 60_000L

        fun running(pin: String = "482913") = LanServerState.Running("http://$HOST:8080", HOST, 8080, pin)
    }
}
