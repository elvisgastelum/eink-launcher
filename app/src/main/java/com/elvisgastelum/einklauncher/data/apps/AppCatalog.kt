package com.elvisgastelum.einklauncher.data.apps

import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

/**
 * Every launchable activity in every available profile, merged with the user's hidden flags and
 * custom labels, sorted A-Z with a collator for the current locale. Lists apps through
 * LauncherApps only, so it needs no QUERY_ALL_PACKAGES.
 *
 * Stored settings of an app are deleted only on a real package-removed event for its profile,
 * and only when the package has no launchable activity left there; an app that is merely
 * missing from a reload (unavailable, suspended, locked or paused profile) keeps them.
 *
 * Collection runs in [scope]; cancel it, after [close], to stop the catalog.
 */
class AppCatalog(
    private val source: LauncherAppsSource,
    private val settings: SettingsRepository,
    private val ownPackageName: String,
    scope: CoroutineScope,
    private val loadDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val locale: () -> Locale = Locale::getDefault,
) : AutoCloseable {
    private data class InstalledApp(val key: AppKey, val label: String, val isSystemApp: Boolean)
    private data class Removal(val packageName: String, val userSerial: Long)

    // Each event bumps the counter; StateFlow conflates bursts and transformLatest cancels the
    // reload in flight, so a slow, stale reload can never overwrite a newer list.
    private val reloadRequests = MutableStateFlow(0L)
    private val removals = Channel<Removal>(Channel.UNLIMITED)

    private val listener = object : LauncherAppsSource.Listener {
        override fun onPackageRemoved(packageName: String, userSerial: Long) {
            removals.trySend(Removal(packageName, userSerial))
            requestReload()
        }

        override fun onAppsChanged() = requestReload()
    }

    init {
        // Listen before the first load, so an install during it still triggers a reload.
        source.register(listener)
        // One consumer keeps removals in event order.
        scope.launch { for (removal in removals) forget(removal) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val installed = reloadRequests.transformLatest {
        val loaded = withContext(loadDispatcher) { loadOrNull() }
        if (loaded != null) emit(loaded)
    }

    /** Null until the first load finishes. */
    val apps: StateFlow<List<AppEntry>?> =
        combine(installed, settings.hiddenApps, settings.customLabels, ::toEntries)
            .stateIn(scope, SharingStarted.Eagerly, null)

    /** Stops listening for package events. Idempotent. */
    override fun close() {
        source.unregister(listener)
        removals.close()
    }

    private fun requestReload() = reloadRequests.update { it + 1 }

    /** Null when the profiles cannot be read; the previous list then stays. */
    private fun loadOrNull(): List<InstalledApp>? {
        val profiles = try {
            source.availableProfiles()
        } catch (e: RuntimeException) {
            return null
        }
        return profiles.flatMap { serial ->
            // A profile that fails (e.g. removed mid-call) is skipped, not fatal.
            val activities = try {
                source.activities(serial)
            } catch (e: RuntimeException) {
                emptyList()
            }
            activities
                .filter { it.component.packageName != ownPackageName }
                .mapNotNull { activity ->
                    AppKey.ofOrNull(activity.component, serial)
                        ?.let { InstalledApp(it, activity.label, activity.isSystemApp) }
                }
        }.distinctBy { it.key }
    }

    private fun toEntries(
        installed: List<InstalledApp>,
        hidden: Set<AppKey>,
        customLabels: Map<AppKey, String>,
    ): List<AppEntry> {
        val collator = Collator.getInstance(locale())
        return installed
            .map { app ->
                AppEntry(
                    key = app.key,
                    label = customLabels[app.key] ?: app.label,
                    isSystemApp = app.isSystemApp,
                    isHidden = app.key in hidden,
                )
            }
            .sortedWith(
                compareBy<AppEntry, String>(collator) { it.label }
                    .thenBy { it.key.userSerial }
                    .thenBy { it.key.flattenedComponent },
            )
    }

    private suspend fun forget(removal: Removal) {
        try {
            // An archived app sends the same event but keeps its launcher entry; keep its data.
            val stillListed = withContext(loadDispatcher) {
                source.hasActivities(removal.packageName, removal.userSerial)
            }
            if (!stillListed) settings.removeAppDataForPackage(removal.packageName, removal.userSerial)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keeping stale settings is safer than losing the consumer; later removals still run.
        }
    }
}
