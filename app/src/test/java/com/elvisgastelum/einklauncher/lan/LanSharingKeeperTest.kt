package com.elvisgastelum.einklauncher.lan

import java.util.concurrent.Executor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The sharing service's keeper over a real [LanSharingController]: the screen starts sharing on the controller, then the
 * service; the keeper shows the notification at once, holds the phone awake, and ends the service once sharing ends.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LanSharingKeeperTest {
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val server = Server { scope.testScheduler.currentTime }
    private val wifi = Wifi()
    private val worker = QueueExecutor()
    private val controller = LanSharingController(server, wifi, worker, scope)
    private val host = Host()
    private val keeper = LanSharingKeeper(controller, host, scope)

    @After
    fun tearDown() {
        scope.cancel()
    }

    /** What the screen does on Start sharing, then the service's start command. */
    private fun startFromTheScreen() {
        controller.start()
        keeper.keep()
    }

    @Test
    fun theNotificationShowsAtOnceWithoutAnAddressAndThePhoneStaysAwake() {
        startFromTheScreen()

        assertEquals(listOf<LanServerState>(LanServerState.Stopped()), host.shown)
        assertTrue(host.awake)
        assertTrue(keeper.keeping)
        assertEquals(0, host.ends)
    }

    @Test
    fun theNotificationShowsTheAddressOnceSharingRuns() {
        startFromTheScreen()
        worker.runAll()

        assertEquals(RUNNING, host.shown.last())
        assertTrue(host.awake)
        assertEquals(0, host.ends)
    }

    @Test
    fun stopOnTheScreenEndsTheService() {
        startFromTheScreen()
        worker.runAll()

        controller.stop()
        worker.runAll()

        assertEquals(1, host.ends)
        assertFalse(host.awake)
        assertFalse(keeper.keeping)
    }

    @Test
    fun stopInTheNotificationStopsSharingWithNoReasonAndEndsTheService() {
        startFromTheScreen()
        worker.runAll()

        keeper.stop()
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertNull(controller.stopReason.value)
        assertEquals(1, host.ends)
        assertFalse(host.awake)
    }

    @Test
    fun theIdleStopEndsTheServiceAndKeepsItsReason() {
        startFromTheScreen()
        worker.runAll()

        scope.advanceTimeBy(LAN_IDLE_STOP_MILLIS)
        scope.runCurrent()
        worker.runAll()

        assertEquals(LanStopReason.Idle, controller.stopReason.value)
        assertEquals(1, host.ends)
        keeper.destroyed()
        assertEquals(LanStopReason.Idle, controller.stopReason.value)
    }

    @Test
    fun losingTheWifiEndsTheService() {
        startFromTheScreen()
        worker.runAll()

        wifi.flow.value = null
        worker.runAll()

        assertEquals(LanStopReason.WifiLost, controller.stopReason.value)
        assertEquals(1, host.ends)
    }

    @Test
    fun aStartThatFailsEndsTheService() {
        server.nextStart = { LanServerState.Stopped(LanFailure.PortUnavailable) }
        startFromTheScreen()
        worker.runAll()

        assertEquals(LanStopReason.PortUnavailable, controller.stopReason.value)
        assertEquals(1, host.ends)
        assertFalse(host.awake)
    }

    @Test
    fun aStartThatAlreadyEndedEndsTheServiceRightAfterShowingTheNotification() {
        server.nextStart = { LanServerState.Stopped(LanFailure.NoWifi) }
        controller.start()
        worker.runAll()

        keeper.keep()

        assertEquals(1, host.shown.size)
        assertEquals(1, host.ends)
        assertFalse(keeper.keeping)
    }

    @Test
    fun aSecondStartCommandShowsTheNotificationAgainAndKeepsOneWatch() {
        startFromTheScreen()
        worker.runAll()

        keeper.keep()
        assertEquals(RUNNING, host.shown.last())

        controller.stop()
        worker.runAll()
        assertEquals(1, host.ends)
    }

    @Test
    fun aStartCommandAfterTheServiceEndedKeepsTheNewSharing() {
        startFromTheScreen()
        worker.runAll()
        controller.stop()
        worker.runAll()
        assertEquals(1, host.ends)

        // Stop then a quick Start: Android keeps the same service for the newer start command.
        startFromTheScreen()
        worker.runAll()

        assertTrue(keeper.keeping)
        assertTrue(host.awake)
        assertEquals(RUNNING, host.shown.last())
        controller.stop()
        worker.runAll()
        assertEquals(2, host.ends)
        assertFalse(host.awake)
    }

    @Test
    fun aStartCommandAfterARefusalShowsAgain() {
        host.refuse = true
        startFromTheScreen()
        worker.runAll()
        assertEquals(1, host.ends)

        host.refuse = false
        startFromTheScreen()
        worker.runAll()

        assertEquals(RUNNING, host.shown.last())
        assertTrue(keeper.keeping)
    }

    @Test
    fun aNewPinOrNameShowsAgain() {
        startFromTheScreen()
        worker.runAll()
        val renamed = RUNNING.copy(nameStatus = LanNameStatus.InUse)

        server.state.value = renamed

        assertEquals(renamed, host.shown.last())
    }

    @Test
    fun aSwipedAwayNotificationShowsAgainWhileSharingRuns() {
        startFromTheScreen()
        worker.runAll()
        val shown = host.shown.size

        keeper.reshow()

        assertEquals(shown + 1, host.shown.size)
    }

    @Test
    fun nothingShowsAgainOnceSharingEnded() {
        startFromTheScreen()
        worker.runAll()
        controller.stop()
        worker.runAll()
        val shown = host.shown.size

        keeper.reshow()
        keeper.stop()
        worker.runAll()

        assertEquals(shown, host.shown.size)
        assertEquals(1, host.ends)
    }

    @Test
    fun aServiceDestroyedWhileSharingStopsSharing() {
        startFromTheScreen()
        worker.runAll()

        keeper.destroyed()
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.ServerError, controller.stopReason.value)
        assertFalse(host.awake)
    }

    @Test
    fun aServiceDestroyedAfterSharingEndedLeavesANewStartAlone() {
        startFromTheScreen()
        worker.runAll()
        controller.stop()
        worker.runAll()

        // The owner starts again before the old service is gone.
        controller.start()
        worker.runAll()
        keeper.destroyed()
        worker.runAll()

        assertEquals(RUNNING, controller.serverState.value)
    }

    @Test
    fun aNotificationAndroidRefusesStopsSharingAndEndsTheService() {
        host.refuse = true
        startFromTheScreen()
        worker.runAll()

        assertEquals(LanServerState.Stopped(), controller.serverState.value)
        assertEquals(LanStopReason.ServerError, controller.stopReason.value)
        assertEquals(1, host.ends)
        assertFalse(host.awake)
    }

    private class Host : LanSharingKeeper.Host {
        val shown = mutableListOf<LanServerState>()
        var awake = false
        var ends = 0
        var refuse = false

        override fun show(state: LanServerState) {
            if (refuse) throw IllegalStateException("Android refused the foreground service")
            shown += state
        }

        override fun keepAwake(on: Boolean) {
            awake = on
        }

        override fun end() {
            ends++
        }
    }

    private class Server(now: () -> Long) : LanServerControl {
        override val state = MutableStateFlow<LanServerState>(LanServerState.Stopped())
        override val activity = LanActivity(now)
        var nextStart: () -> LanServerState = { RUNNING }

        override fun start(): LanServerState {
            if (state.value is LanServerState.Running) return state.value
            return nextStart().also { state.value = it }
        }

        override fun stop() {
            state.value = LanServerState.Stopped()
        }
    }

    private class Wifi : WifiWatcher {
        val flow = MutableStateFlow<WifiState?>(WifiState(name = null, addresses = setOf(HOST)))

        override fun current(): WifiState? = flow.value

        override fun updates(includeName: Boolean): Flow<WifiState?> = flow
    }

    private class QueueExecutor : Executor {
        private val tasks = ArrayDeque<Runnable>()

        override fun execute(command: Runnable) {
            tasks += command
        }

        fun runAll() {
            while (tasks.isNotEmpty()) tasks.removeFirst().run()
        }
    }

    private companion object {
        const val HOST = "192.168.1.5"
        val RUNNING = LanServerState.Running(
            "http://$HOST:8080",
            HOST,
            8080,
            "482913",
            localHost = "hibreak.local",
            nameStatus = LanNameStatus.Announced,
        )
    }
}
