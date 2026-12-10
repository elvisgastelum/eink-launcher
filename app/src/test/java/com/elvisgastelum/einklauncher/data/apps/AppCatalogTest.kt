package com.elvisgastelum.einklauncher.data.apps

import android.content.ComponentName
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * LauncherApps is faked: Robolectric's shadow only notifies the current user and never
 * dispatches onPackageChanged, so it cannot exercise profiles or renames.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppCatalogTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jobs = mutableListOf<Job>()
    private val catalogs = mutableListOf<AppCatalog>()

    @After
    fun tearDown() {
        catalogs.forEach { it.close() }
        runBlocking { jobs.forEach { it.cancelAndJoin() } }
    }

    private class FakeSource : LauncherAppsSource {
        @Volatile var available: List<Long> = listOf(PERSONAL)
        val apps = ConcurrentHashMap<Long, List<LauncherActivity>>()
        val listeners = CopyOnWriteArrayList<LauncherAppsSource.Listener>()

        /** Runs inside [activities] after the snapshot is taken, to hold a reload mid-flight. */
        @Volatile var duringLoad: (() -> Unit)? = null

        override fun availableProfiles() = available

        override fun activities(userSerial: Long): List<LauncherActivity> {
            val snapshot = apps[userSerial].orEmpty()
            duringLoad?.invoke()
            return snapshot
        }

        override fun hasActivities(packageName: String, userSerial: Long) =
            apps[userSerial].orEmpty().any { it.component.packageName == packageName }

        override fun register(listener: LauncherAppsSource.Listener) { listeners += listener }

        override fun unregister(listener: LauncherAppsSource.Listener) { listeners -= listener }

        fun set(serial: Long, vararg activities: LauncherActivity) { apps[serial] = activities.toList() }

        fun add(serial: Long, activity: LauncherActivity) { apps[serial] = apps[serial].orEmpty() + activity }

        fun uninstall(packageName: String, serial: Long) {
            apps[serial] = apps[serial].orEmpty().filterNot { it.component.packageName == packageName }
            listeners.forEach { it.onPackageRemoved(packageName, serial) }
        }

        fun changed() = listeners.forEach { it.onAppsChanged() }
    }

    private val source = FakeSource()
    private val settings: SettingsRepository by lazy {
        val job = Job().also { jobs += it }
        SettingsRepository(
            SettingsDataStore.create(
                CoroutineScope(Dispatchers.IO + job),
                File(tmp.root, "settings.preferences_pb"),
            ),
        )
    }

    private fun catalog(): AppCatalog {
        val job = Job().also { jobs += it }
        return AppCatalog(
            source = source,
            settings = settings,
            ownPackageName = OWN_PACKAGE,
            scope = CoroutineScope(Dispatchers.Default + job),
            loadDispatcher = Dispatchers.IO,
            locale = { Locale.US },
        ).also { catalogs += it }
    }

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30_000) { block() } }

    private suspend fun AppCatalog.awaitApps(predicate: (List<AppEntry>) -> Boolean = { true }) =
        apps.filterNotNull().first(predicate)

    private suspend fun AppCatalog.awaitLabels(vararg labels: String) =
        awaitApps { list -> list.map { it.label } == labels.toList() }

    @Test
    fun listsAppsOfAvailableProfilesSortedWithCollatorExcludingOwnPackage() = test {
        source.available = listOf(PERSONAL, WORK)
        source.set(PERSONAL, app("zebra", "Zebra"), app("apple", "apple"), app("eclair", "Éclair"),
            app(OWN_PACKAGE, "E-ink Launcher"), app("phone", "Phone", system = true))
        source.set(WORK, app("banana", "banana"), app("zebra", "Zebra"))

        val list = catalog().awaitApps()

        assertEquals(listOf("apple", "banana", "Éclair", "Phone", "Zebra", "Zebra"), list.map { it.label })
        assertEquals(listOf(key("zebra", PERSONAL), key("zebra", WORK)), list.filter { it.label == "Zebra" }.map { it.key })
        assertTrue(list.single { it.label == "Phone" }.isSystemApp)
        assertFalse(list.single { it.label == "apple" }.isSystemApp)
        assertTrue(list.none { it.key.componentName()?.packageName == OWN_PACKAGE })
    }

    @Test
    fun skipsProfilesThatAreNotAvailable() = test {
        source.available = listOf(PERSONAL)
        source.set(PERSONAL, app("apple", "Apple"))
        source.set(WORK, app("banana", "Banana"))
        val catalog = catalog()
        catalog.awaitLabels("Apple")

        source.available = listOf(PERSONAL, WORK)
        source.changed()
        catalog.awaitLabels("Apple", "Banana")
    }

    @Test
    fun flagsHiddenAppsAndKeepsThemListed() = test {
        source.set(PERSONAL, app("apple", "Apple"), app("banana", "Banana"))
        val catalog = catalog()
        catalog.awaitLabels("Apple", "Banana")

        settings.setHidden(key("banana"), true)

        val list = catalog.awaitApps { list -> list.any { it.isHidden } }
        assertEquals(listOf(false, true), list.map { it.isHidden })
    }

    @Test
    fun addedAppAppearsInSortedPosition() = test {
        source.set(PERSONAL, app("apple", "Apple"), app("cherry", "Cherry"))
        val catalog = catalog()
        catalog.awaitLabels("Apple", "Cherry")

        source.add(PERSONAL, app("banana", "Banana"))
        source.changed()

        catalog.awaitLabels("Apple", "Banana", "Cherry")
    }

    @Test
    fun removedAppDisappearsAndItsFavoriteHiddenFlagAndLabelAreDropped() = test {
        source.set(PERSONAL, app("apple", "Apple"), app("banana", "Banana"))
        settings.addFavorite(key("apple"))
        settings.addFavorite(key("banana"))
        settings.setCustomLabel(key("banana"), "Fruit")
        settings.setCustomLabel(key("apple"), "Red")
        val second = AppKey.of(ComponentName("banana", "banana.Second"), PERSONAL)
        settings.setHidden(second, true)
        val catalog = catalog()
        catalog.awaitLabels("Fruit", "Red")

        source.uninstall("banana", PERSONAL)

        catalog.awaitLabels("Red")
        awaitCondition { settings.favorites.first() == listOf(key("apple")) }
        assertEquals(mapOf(key("apple") to "Red"), settings.customLabels.first())
        assertTrue(settings.hiddenApps.first().isEmpty())
    }

    @Test
    fun uninstallFromWorkProfileKeepsPersonalProfileSettings() = test {
        source.available = listOf(PERSONAL, WORK)
        source.set(PERSONAL, app("banana", "Banana"))
        source.set(WORK, app("banana", "Banana"))
        settings.addFavorite(key("banana", PERSONAL))
        settings.addFavorite(key("banana", WORK))
        settings.setCustomLabel(key("banana", PERSONAL), "Mine")
        settings.setCustomLabel(key("banana", WORK), "Work")
        settings.setHidden(AppKey.of(ComponentName("banana", "banana.Second"), PERSONAL), true)
        settings.setHidden(AppKey.of(ComponentName("banana", "banana.Second"), WORK), true)
        val catalog = catalog()
        catalog.awaitLabels("Mine", "Work")

        source.uninstall("banana", WORK)

        catalog.awaitLabels("Mine")
        awaitCondition { settings.favorites.first() == listOf(key("banana", PERSONAL)) }
        assertEquals(mapOf(key("banana", PERSONAL) to "Mine"), settings.customLabels.first())
        assertEquals(
            setOf(AppKey.of(ComponentName("banana", "banana.Second"), PERSONAL)),
            settings.hiddenApps.first(),
        )
    }

    @Test
    fun appMissingFromReloadKeepsItsSettings() = test {
        source.available = listOf(PERSONAL, WORK)
        source.set(PERSONAL, app("apple", "Apple"))
        source.set(WORK, app("banana", "Banana"))
        settings.addFavorite(key("apple"))
        settings.addFavorite(key("banana", WORK))
        settings.setCustomLabel(key("apple"), "Red")
        val catalog = catalog()
        catalog.awaitLabels("Banana", "Red")

        // Unavailable/suspended package and a locked or paused profile: gone from the list only.
        source.set(PERSONAL)
        source.available = listOf(PERSONAL)
        source.changed()

        catalog.awaitApps { it.isEmpty() }
        drainRemovals()
        assertEquals(listOf(key("apple"), key("banana", WORK)), settings.favorites.first())
        assertEquals(mapOf(key("apple") to "Red"), settings.customLabels.first())
    }

    @Test
    fun removedEventForPackageThatStillHasActivitiesKeepsSettings() = test {
        source.set(PERSONAL, app("apple", "Apple"))
        settings.addFavorite(key("apple"))
        val catalog = catalog()
        catalog.awaitLabels("Apple")

        // e.g. an archived app: the event fires but the launcher entry stays.
        source.listeners.forEach { it.onPackageRemoved("apple", PERSONAL) }

        drainRemovals()
        assertEquals(listOf(key("apple")), settings.favorites.first())
        catalog.awaitLabels("Apple")
    }

    @Test
    fun appUpdateKeepsSettings() = test {
        source.set(PERSONAL, app("apple", "Apple"))
        settings.addFavorite(key("apple"))
        settings.setCustomLabel(key("apple"), "Red")
        val catalog = catalog()
        catalog.awaitLabels("Red")

        source.changed()

        drainRemovals()
        assertEquals(listOf(key("apple")), settings.favorites.first())
        assertEquals(mapOf(key("apple") to "Red"), settings.customLabels.first())
    }

    @Test
    fun ownLabelChangeUpdatesAndResorts() = test {
        source.set(PERSONAL, app("apple", "Apple"), app("banana", "Banana"))
        val catalog = catalog()
        catalog.awaitLabels("Apple", "Banana")

        source.set(PERSONAL, app("apple", "Zucchini"), app("banana", "Banana"))
        source.changed()

        catalog.awaitLabels("Banana", "Zucchini")
    }

    @Test
    fun customLabelSetAndClearedUpdatesAndResorts() = test {
        source.set(PERSONAL, app("apple", "Apple"), app("banana", "Banana"))
        val catalog = catalog()
        catalog.awaitLabels("Apple", "Banana")

        settings.setCustomLabel(key("apple"), "Zucchini")
        catalog.awaitLabels("Banana", "Zucchini")

        settings.setCustomLabel(key("apple"), null)
        catalog.awaitLabels("Apple", "Banana")
    }

    @Test
    fun staleReloadNeverOverwritesNewerList() = test {
        source.set(PERSONAL, app("apple", "Apple"))
        val catalog = catalog()
        catalog.awaitLabels("Apple")

        val release = CountDownLatch(1)
        val staleReturned = CountDownLatch(1)
        val first = AtomicBoolean(true)
        source.duringLoad = {
            if (first.compareAndSet(true, false)) {
                release.await(10, TimeUnit.SECONDS)
                staleReturned.countDown()
            }
        }
        source.set(PERSONAL, app("banana", "Stale"))
        source.changed()
        delay(SETTLE_MS) // the first reload now holds the stale snapshot

        source.set(PERSONAL, app("cherry", "Fresh"))
        source.changed()
        catalog.awaitLabels("Fresh")

        release.countDown()
        assertTrue(staleReturned.await(10, TimeUnit.SECONDS))
        delay(SETTLE_MS)
        assertEquals(listOf("Fresh"), catalog.apps.value?.map { it.label })
    }

    @Test
    fun closeStopsListening() = test {
        source.set(PERSONAL, app("apple", "Apple"))
        val catalog = catalog()
        catalog.awaitLabels("Apple")
        assertEquals(1, source.listeners.size)

        catalog.close()

        assertTrue(source.listeners.isEmpty())
    }

    /**
     * Removals run in event order, so once a later sentinel uninstall has been applied, every
     * earlier event has been handled too; asserting "nothing was deleted" is then meaningful.
     */
    private suspend fun drainRemovals() {
        val sentinel = AppKey.of(ComponentName("sentinel", "sentinel.Main"), PERSONAL)
        settings.setCustomLabel(sentinel, "Sentinel")
        source.uninstall("sentinel", PERSONAL)
        awaitCondition { sentinel !in settings.customLabels.first() }
    }

    private suspend fun awaitCondition(condition: suspend () -> Boolean) {
        while (!condition()) delay(10)
    }

    private companion object {
        const val PERSONAL = 0L
        const val WORK = 10L
        const val OWN_PACKAGE = "com.elvisgastelum.einklauncher"
        const val SETTLE_MS = 300L

        fun app(pkg: String, label: String, system: Boolean = false) =
            LauncherActivity(ComponentName(pkg, "$pkg.Main"), label, system)

        fun key(pkg: String, serial: Long = PERSONAL) = AppKey.of(ComponentName(pkg, "$pkg.Main"), serial)
    }
}
