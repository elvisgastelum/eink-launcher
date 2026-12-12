package com.elvisgastelum.einklauncher

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.os.UserManager
import com.elvisgastelum.einklauncher.notifications.NotificationListenerSource
import com.elvisgastelum.einklauncher.notifications.NotificationStatus
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    fun lanServerAnswersToTheNameSettingsShow() {
        Settings.Global.putString(context.contentResolver, Settings.Global.DEVICE_NAME, "Hibreak S")
        val container = AppContainer(context)
        assertEquals("hibreak-s", container.lanServerName())
        assertEquals("hibreak-s", container.settingsRepository.defaultLanName())
        assertEquals(
            container.lanServerName(),
            runBlocking { container.settingsRepository.settings.first().lanName },
        )
    }

    @Test
    fun aRenamedPhoneUpdatesTheNameSettingsShowAndTheServer() {
        val resolver = context.contentResolver
        Settings.Global.putString(resolver, Settings.Global.DEVICE_NAME, "Hibreak S")
        val container = AppContainer(context)
        val seen = MutableStateFlow<String?>(null)
        val collector = CoroutineScope(Dispatchers.IO).launch {
            container.settingsRepository.settings.collect { seen.value = it.lanName }
        }
        try {
            runBlocking { withTimeout(10_000) { seen.first { it == "hibreak-s" } } }
            Settings.Global.putString(resolver, Settings.Global.DEVICE_NAME, "Reader")
            runBlocking {
                withTimeout(10_000) {
                    while (seen.value != "reader") {
                        // Repeated, because the collector may not have registered its observer yet.
                        resolver.notifyChange(Settings.Global.getUriFor(Settings.Global.DEVICE_NAME), null)
                        shadowOf(Looper.getMainLooper()).idle()
                        delay(20)
                    }
                }
            }
            assertEquals("reader", container.lanServerName())
        } finally {
            runBlocking { collector.cancelAndJoin() }
        }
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
    fun optInServiceStubsReportUnavailable() {
        val container = AppContainer(context)
        assertEquals(NotificationStatus.Unavailable, container.notificationStatusSource.status.value)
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
