package com.elvisgastelum.einklauncher.lan

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.MainActivity
import com.elvisgastelum.einklauncher.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LanSharingNotificationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun running(
        status: LanNameStatus = LanNameStatus.Announced,
        port: Int = 8080,
    ) = LanServerState.Running(
        address = if (port == 80) "http://192.168.1.5" else "http://192.168.1.5:$port",
        host = "192.168.1.5",
        port = port,
        pin = PIN,
        network = "Home",
        localHost = "hibreak.local",
        nameStatus = status,
    )

    private fun notification(state: LanServerState): Notification = lanSharingNotification(context, state)

    private fun Notification.text(key: String): String? = extras.getCharSequence(key)?.toString()

    @Test
    fun runningShowsTheTitleTheNameAddressAndTheIdleNote() {
        val n = notification(running())

        assertEquals("LAN sharing is on", n.text(Notification.EXTRA_TITLE))
        assertEquals("Open http://hibreak.local:8080 on your computer.", n.text(Notification.EXTRA_TEXT))
        assertEquals(
            "Open http://hibreak.local:8080 on your computer. It stops after 30 minutes with no computer connected.",
            n.text(Notification.EXTRA_BIG_TEXT),
        )
    }

    @Test
    fun runningHasOneStopSharingActionThatStopsTheService() {
        val n = notification(running())

        assertEquals(1, n.actions.size)
        val action = n.actions[0]
        assertEquals("Stop sharing", action.title.toString())
        val shadow = shadowOf(action.actionIntent)
        assertTrue(shadow.isService)
        val intent = shadow.savedIntent
        assertEquals(LanSharingService::class.java.name, intent.component?.className)
        assertEquals(LanSharingService.ACTION_STOP, intent.action)
    }

    @Test
    fun tappingOpensTheLanSharingScreenAndSwipingShowsItAgain() {
        val n = notification(running())

        val content = shadowOf(n.contentIntent)
        assertTrue(content.isActivity)
        assertEquals(MainActivity::class.java.name, content.savedIntent.component?.className)
        assertEquals(ACTION_OPEN_LAN_SHARING, content.savedIntent.action)

        val delete = shadowOf(n.deleteIntent)
        assertTrue(delete.isService)
        assertEquals(LanSharingService::class.java.name, delete.savedIntent.component?.className)
        assertEquals(LanSharingService.ACTION_SHOW, delete.savedIntent.action)
    }

    @Test
    fun isOngoingPublicOnTheSharingChannelWithTheSharingIcon() {
        val n = notification(running())

        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(LAN_SHARING_CHANNEL_ID, n.channelId)
        assertEquals(Notification.VISIBILITY_PUBLIC, n.visibility)
        assertEquals(R.drawable.ic_lan_sharing, n.smallIcon.resId)
    }

    @Test
    fun thePinNeverAppearsInTheNotification() {
        val n = notification(running())

        val shown = buildList {
            for (key in n.extras.keySet()) {
                when (val value = n.extras.get(key)) {
                    null -> Unit
                    is Array<*> -> value.forEach { add(it.toString()) }
                    else -> add(value.toString())
                }
            }
            n.actions.forEach { add(it.title.toString()) }
        }
        for (pin in listOf(PIN, "482 913", "482 913")) {
            assertFalse("PIN form '$pin' appears", shown.any { it.contains(pin) })
        }
    }

    @Test
    fun anUnavailableNameUsesTheIpAddress() {
        val n = notification(running(status = LanNameStatus.Unavailable))

        assertEquals("Open http://192.168.1.5:8080 on your computer.", n.text(Notification.EXTRA_TEXT))
    }

    @Test
    fun aNameInUseUsesTheIpAddress() {
        val n = notification(running(status = LanNameStatus.InUse))

        assertEquals("Open http://192.168.1.5:8080 on your computer.", n.text(Notification.EXTRA_TEXT))
    }

    @Test
    fun port80DropsThePortFromTheNameAddress() {
        val n = notification(running(port = 80))

        assertEquals("Open http://hibreak.local on your computer.", n.text(Notification.EXTRA_TEXT))
    }

    @Test
    fun startingShowsOnlyTheTitleAndStillOffersStopSharing() {
        val n = notification(LanServerState.Stopped())

        assertEquals("LAN sharing is on", n.text(Notification.EXTRA_TITLE))
        assertNull(n.text(Notification.EXTRA_TEXT))
        assertEquals(1, n.actions.size)
        assertEquals("Stop sharing", n.actions[0].title.toString())
    }

    @Test
    fun theChannelIsQuietNamedAndHasNoBadge() {
        ensureLanSharingChannel(context)

        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = manager.getNotificationChannel(LAN_SHARING_CHANNEL_ID)
        assertNotNull(channel)
        assertEquals("LAN sharing", channel.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        assertFalse(channel.canShowBadge())
    }

    private companion object {
        const val PIN = "482913"
    }
}
