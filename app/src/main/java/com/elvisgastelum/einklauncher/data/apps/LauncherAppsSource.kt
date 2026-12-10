package com.elvisgastelum.einklauncher.data.apps

import android.content.ComponentName

/**
 * The slice of [android.content.pm.LauncherApps] the catalog needs, keyed by user serial so the
 * catalog never touches UserHandle. Production uses [AndroidLauncherAppsSource]; tests fake it,
 * because Robolectric's LauncherApps shadow never dispatches onPackageChanged and only notifies
 * the current user.
 */
interface LauncherAppsSource {
    /** Serials of the profiles whose apps can be listed right now: unlocked and not in quiet mode. */
    fun availableProfiles(): List<Long>

    /** Launchable (MAIN/LAUNCHER) activities of one profile. */
    fun activities(userSerial: Long): List<LauncherActivity>

    /** True while [packageName] still has a launchable activity in that profile (e.g. archived). */
    fun hasActivities(packageName: String, userSerial: Long): Boolean

    fun register(listener: Listener)

    fun unregister(listener: Listener)

    /** Callbacks may arrive on any thread. */
    interface Listener {
        /** A package was uninstalled from one profile; not sent for app updates. */
        fun onPackageRemoved(packageName: String, userSerial: Long)

        /**
         * Anything else that can change the list: install, update, enable/disable, packages
         * available/unavailable, suspended/unsuspended, a profile locked/unlocked or paused,
         * or a locale change. Never a reason to delete stored settings.
         */
        fun onAppsChanged()
    }
}

data class LauncherActivity(
    val component: ComponentName,
    val label: String,
    val isSystemApp: Boolean,
)
