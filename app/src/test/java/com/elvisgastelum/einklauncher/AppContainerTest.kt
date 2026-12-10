package com.elvisgastelum.einklauncher

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager
import android.accessibilityservice.AccessibilityService
import com.elvisgastelum.einklauncher.accessibility.AccessibilityConnection
import com.elvisgastelum.einklauncher.accessibility.GlobalAction
import com.elvisgastelum.einklauncher.accessibility.GlobalActionPerformer
import com.elvisgastelum.einklauncher.notifications.NotificationListenerSource
import com.elvisgastelum.einklauncher.notifications.NotificationStatus
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowUserManager

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppContainerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun settingsRepositoryIsASingleInstance() {
        val container = AppContainer(context)
        assertSame(container.settingsRepository, container.settingsRepository)
    }

    @Test
    fun appCatalogIsASingleInstance() {
        val container = AppContainer(context)
        assertSame(container.appCatalog, container.appCatalog)
    }

    @Test
    fun appLauncherIsASingleInstance() {
        val container = AppContainer(context)
        assertSame(container.appLauncher, container.appLauncher)
    }

    @Test
    fun refreshControllerIsASingleInstance() {
        val container = AppContainer(context)
        assertSame(container.refreshController, container.refreshController)
    }

    @Test
    fun notificationStatusSourceIsASingleInstance() {
        val container = AppContainer(context)
        assertSame(container.notificationStatusSource, container.notificationStatusSource)
    }

    @Test
    fun systemActionsIsASingleInstance() {
        val container = AppContainer(context)
        assertSame(container.systemActions, container.systemActions)
    }

    @Test
    fun optInServiceStubsReportUnavailable() {
        val container = AppContainer(context)
        assertEquals(NotificationStatus.Unavailable, container.notificationStatusSource.status.value)
        assertFalse(container.systemActions.isEnabled.value)
        GlobalAction.entries.forEach { assertFalse(container.systemActions.perform(it)) }
    }

    @Test
    fun systemActionsAreBackedByTheAccessibilityService() {
        val received = mutableListOf<Int>()
        val performer = GlobalActionPerformer { received += it; true }
        AccessibilityConnection.process.connect(performer)
        try {
            val container = AppContainer(context)
            assertTrue(container.systemActions.isEnabled.value)
            assertTrue(container.systemActions.perform(GlobalAction.LOCK_SCREEN))
            assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN), received)
        } finally {
            AccessibilityConnection.process.disconnect(performer)
        }
    }

    @Test
    fun applicationOwnsTheContainer() {
        val container = (context as EinkLauncherApplication).container
        assertSame(container.settingsRepository, container.settingsRepository)
        assertSame(container.appCatalog, container.appCatalog)
    }

    @Test
    fun containersShareOneDataStore() {
        val first = AppContainer(context)
        val second = AppContainer(context)
        // DataStore throws IllegalStateException when a second instance is active on the same file.
        runBlocking {
            withTimeout(5_000) {
                first.settingsRepository.hiddenApps.first()
                second.settingsRepository.hiddenApps.first()
            }
        }
    }

    @Test
    @Config(shadows = [FakeLauncherActivityInfo::class])
    fun appCatalogLoadsAppsFromTheSystem() {
        val component = ComponentName("com.example.reader", "com.example.reader.MainActivity")
        val activity = Shadow.newInstanceOf(LauncherActivityInfo::class.java)
        Shadow.extract<FakeLauncherActivityInfo>(activity).component = component
        shadowOf(context.getSystemService(LauncherApps::class.java))
            .addActivity(Process.myUserHandle(), activity)
        // The source lists only unlocked profiles, and Robolectric starts the user locked.
        shadowOf(context.getSystemService(UserManager::class.java))
            .setUserState(Process.myUserHandle(), ShadowUserManager.UserState.STATE_RUNNING_UNLOCKED)

        val catalog = AppContainer(context).appCatalog
        try {
            // Times out unless the catalog is backed by the platform LauncherApps.
            runBlocking {
                withTimeout(5_000) {
                    catalog.apps.first { apps -> apps.orEmpty().any { it.key.componentName() == component } }
                }
            }
        } finally {
            catalog.close()
        }
    }

    @Test
    fun notificationStatusSourceIsListenerBacked() {
        val source = AppContainer(context).notificationStatusSource
        assertTrue(source is NotificationListenerSource)
        (source as NotificationListenerSource).onConnected(emptyList())
        runBlocking {
            withTimeout(5_000) { source.status.first { it == NotificationStatus.Available(0, emptySet()) } }
        }
    }
}

/** LauncherActivityInfo has no public constructor, so this shadow supplies what the source reads. */
@Implements(LauncherActivityInfo::class)
class FakeLauncherActivityInfo {
    lateinit var component: ComponentName

    @Implementation
    fun getComponentName(): ComponentName = component

    @Implementation
    fun getLabel(): CharSequence = "Reader"

    @Implementation
    fun getApplicationInfo(): ApplicationInfo = ApplicationInfo()
}
