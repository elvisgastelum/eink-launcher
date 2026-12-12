package com.elvisgastelum.einklauncher.lan

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.lan.FakeLanSharing
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanSharingServiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val originalControllerFor = LanSharingService.controllerFor
    private val fake = FakeLanSharing()
    private var nextStartId = 1

    init {
        LanSharingService.controllerFor = { fake.controller }
    }

    @After
    fun tearDown() {
        LanSharingService.controllerFor = originalControllerFor
        fake.close()
    }

    private fun created(): ServiceController<LanSharingService> =
        Robolectric.buildService(LanSharingService::class.java).create().also { idle() }

    private fun ServiceController<LanSharingService>.command(action: String): ServiceController<LanSharingService> {
        withIntent(Intent(context, LanSharingService::class.java).setAction(action))
        startCommand(0, nextStartId++)
        idle()
        return this
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun wakeLock(): PowerManager.WakeLock? = ShadowPowerManager.getLatestWakeLock()

    private fun title(notification: Notification) =
        notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    private fun text(notification: Notification) =
        notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    @Test
    fun startActionKeepsSharingInTheForegroundWithTheAddressAndAWakeLock() {
        fake.controller.start()
        val controller = created().command(LanSharingService.ACTION_START)
        val shadow = shadowOf(controller.get())

        assertEquals(LanSharingService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        val notification = shadow.lastForegroundNotification
        assertNotNull(notification)
        assertEquals("LAN sharing is on", title(notification))
        assertEquals("Open http://192.168.1.5:8080 on your computer.", text(notification))
        val lock = wakeLock()
        assertNotNull(lock)
        assertTrue(lock!!.isHeld)
        assertTrue(shadowOf(lock).tag.contains("lan-sharing"))
        assertFalse(shadow.isStoppedBySelf)
        assertTrue(fake.server.isRunning)
    }

    @Test
    fun stopActionStopsSharingAndEndsTheService() {
        fake.controller.start()
        val controller = created().command(LanSharingService.ACTION_START)
        val shadow = shadowOf(controller.get())

        controller.command(LanSharingService.ACTION_STOP)

        assertFalse(fake.server.isRunning)
        assertEquals(1, fake.server.stops)
        assertNull(fake.controller.stopReason.value)
        assertTrue(shadow.isStoppedBySelf)
        assertTrue(shadow.isForegroundStopped)
        assertTrue(shadow.notificationShouldRemoved)
        assertFalse(wakeLock()!!.isHeld)
    }

    @Test
    fun showActionPostsTheNotificationAgainWhileSharingRuns() {
        fake.controller.start()
        val controller = created().command(LanSharingService.ACTION_START)
        val shadow = shadowOf(controller.get())
        val first = shadow.lastForegroundNotification

        controller.command(LanSharingService.ACTION_SHOW)

        assertNotSame(first, shadow.lastForegroundNotification)
        assertEquals(LanSharingService.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        assertEquals("LAN sharing is on", title(shadow.lastForegroundNotification))
        assertFalse(shadow.isStoppedBySelf)
        assertTrue(fake.server.isRunning)
        assertTrue(wakeLock()!!.isHeld)
    }

    @Test
    fun showActionWithNothingKeptPostsNothingAndStopsTheService() {
        val controller = created().command(LanSharingService.ACTION_SHOW)
        val shadow = shadowOf(controller.get())

        assertNull(shadow.lastForegroundNotification)
        assertTrue(shadow.isStoppedBySelf)
        assertNull(wakeLock())
    }

    @Test
    fun stopActionWithNothingKeptStopsTheServiceAndLeavesSharingAlone() {
        val controller = created().command(LanSharingService.ACTION_STOP)

        assertTrue(shadowOf(controller.get()).isStoppedBySelf)
        assertEquals(0, fake.server.starts)
        assertEquals(0, fake.server.stops)
        assertNull(fake.controller.stopReason.value)
    }

    @Test
    fun destroyingTheServiceWhileSharingRunsStopsSharingAndReleasesTheWakeLock() {
        fake.controller.start()
        val controller = created().command(LanSharingService.ACTION_START)
        assertTrue(wakeLock()!!.isHeld)

        controller.destroy()
        idle()

        assertFalse(fake.server.isRunning)
        assertEquals(1, fake.server.stops)
        assertEquals(LanStopReason.ServerError, fake.controller.stopReason.value)
        assertFalse(wakeLock()!!.isHeld)
    }

    @Test
    fun sharingStoppedFromTheScreenEndsTheService() {
        fake.controller.start()
        val controller = created().command(LanSharingService.ACTION_START)
        val shadow = shadowOf(controller.get())

        fake.controller.stop()
        idle()

        assertTrue(shadow.isStoppedBySelf)
        assertTrue(shadow.isForegroundStopped)
        assertTrue(shadow.notificationShouldRemoved)
        assertFalse(wakeLock()!!.isHeld)
    }

    @Test
    fun endingAfterSeveralCommandsStopsWithTheNewestStartId() {
        fake.controller.start()
        val controller = created()
            .command(LanSharingService.ACTION_START)
            .command(LanSharingService.ACTION_SHOW)
        val shadow = shadowOf(controller.get())

        fake.controller.stop()
        idle()

        assertTrue(shadow.isStoppedBySelf)
        assertEquals(2, shadow.stopSelfResultId)
    }

    @Test
    fun theWifiGoingEndsTheServiceAndKeepsTheReason() {
        fake.controller.start()
        val controller = created().command(LanSharingService.ACTION_START)
        val shadow = shadowOf(controller.get())

        fake.wifi.flow.value = null
        idle()

        assertFalse(fake.server.isRunning)
        assertEquals(LanStopReason.WifiLost, fake.controller.stopReason.value)
        assertTrue(shadow.isStoppedBySelf)
        assertTrue(shadow.notificationShouldRemoved)
        assertFalse(wakeLock()!!.isHeld)
    }
}
