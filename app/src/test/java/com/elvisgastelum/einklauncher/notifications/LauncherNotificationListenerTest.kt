package com.elvisgastelum.einklauncher.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Process
import android.os.UserManager
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.EinkLauncherApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LauncherNotificationListenerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val service = Robolectric.buildService(LauncherNotificationListener::class.java).create().get()
    private val source =
        (context as EinkLauncherApplication).container.notificationStatusSource as NotificationListenerSource
    private val serial = context.getSystemService(UserManager::class.java)
        .getSerialNumberForUser(Process.myUserHandle())

    private fun sbn(id: Int, pkg: String = "com.example.reader", flags: Int = 0): StatusBarNotification {
        val notification = Notification().apply { this.flags = flags }
        return StatusBarNotification(
            pkg, pkg, id, null, 1000, 1, 0, notification, Process.myUserHandle(), 0L,
        )
    }

    private fun awaitStatus(expected: NotificationStatus) = runBlocking {
        withTimeout(5_000) { source.status.first { it == expected } }
    }

    @Test
    fun unavailableUntilConnected() {
        assertEquals(NotificationStatus.Unavailable, source.status.value)
    }

    @Test
    fun connectWithoutNotificationsIsAvailable() {
        service.onListenerConnected()
        awaitStatus(NotificationStatus.Available(0, emptySet()))
    }

    @Test
    fun postAndRemoveUpdateTotalAndApps() {
        val app = NotificationApp("com.example.reader", serial)
        service.onListenerConnected()
        val first = sbn(1)
        service.onNotificationPosted(first)
        service.onNotificationPosted(sbn(2))
        awaitStatus(NotificationStatus.Available(2, setOf(app)))
        service.onNotificationRemoved(first)
        awaitStatus(NotificationStatus.Available(1, setOf(app)))
    }

    @Test
    fun ongoingAndGroupSummaryAreNotCounted() {
        service.onListenerConnected()
        service.onNotificationPosted(sbn(1, flags = Notification.FLAG_ONGOING_EVENT))
        service.onNotificationPosted(sbn(2, flags = Notification.FLAG_GROUP_SUMMARY))
        val app = NotificationApp("com.example.mail", serial)
        service.onNotificationPosted(sbn(3, pkg = "com.example.mail"))
        awaitStatus(NotificationStatus.Available(1, setOf(app)))
    }

    @Test
    fun disconnectIsUnavailableAndRequestsOneRebind() {
        val requested = mutableListOf<ComponentName>()
        service.rebind = { requested += it }
        service.onListenerConnected()
        awaitStatus(NotificationStatus.Available(0, emptySet()))
        service.onListenerDisconnected()
        awaitStatus(NotificationStatus.Unavailable)
        assertEquals(listOf(ComponentName(context, LauncherNotificationListener::class.java)), requested)
    }
}
