package com.elvisgastelum.einklauncher.data.apps

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import java.util.concurrent.ConcurrentHashMap

/**
 * [LauncherAppsSource] and [MainActivityStarter] over the platform LauncherApps. Package visibility
 * comes from the MAIN/LAUNCHER `<queries>` entry in the manifest, not QUERY_ALL_PACKAGES.
 */
class AndroidLauncherAppsSource(context: Context) : LauncherAppsSource, MainActivityStarter {
    private val appContext = context.applicationContext
    private val launcherApps = appContext.getSystemService(LauncherApps::class.java)
    private val userManager = appContext.getSystemService(UserManager::class.java)
    private val registrations = ConcurrentHashMap<LauncherAppsSource.Listener, Registration>()

    private class Registration(val callback: LauncherApps.Callback, val receiver: BroadcastReceiver)

    override fun availableProfiles(): List<Long> =
        launcherApps.profiles.filter(::isAvailable).map(userManager::getSerialNumberForUser).filter { it >= 0 }

    override fun activities(userSerial: Long): List<LauncherActivity> {
        val user = userManager.getUserForSerialNumber(userSerial) ?: return emptyList()
        return launcherApps.getActivityList(null, user).map { info ->
            LauncherActivity(
                component = info.componentName,
                label = info.label?.toString().orEmpty().ifBlank { info.componentName.packageName },
                isSystemApp = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            )
        }
    }

    // An unknown profile answers true so its data is kept rather than deleted.
    override fun hasActivities(packageName: String, userSerial: Long): Boolean {
        val user = userManager.getUserForSerialNumber(userSerial) ?: return true
        return launcherApps.getActivityList(packageName, user).isNotEmpty()
    }

    override fun startMainActivity(component: ComponentName, userSerial: Long, options: Bundle?): Boolean {
        val user = userManager.getUserForSerialNumber(userSerial) ?: return false
        launcherApps.startMainActivity(component, user, null, options)
        return true
    }

    override fun register(listener: LauncherAppsSource.Listener) {
        val callback = object : LauncherApps.Callback() {
            // Never sent for an update. Known gap: an admin hiding an app
            // (DevicePolicyManager.setApplicationHidden) also arrives here, so its settings are
            // dropped as if it were uninstalled.
            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                val serial = userManager.getSerialNumberForUser(user)
                if (serial >= 0) listener.onPackageRemoved(packageName, serial) else listener.onAppsChanged()
            }

            override fun onPackageAdded(packageName: String, user: UserHandle) = listener.onAppsChanged()

            override fun onPackageChanged(packageName: String, user: UserHandle) = listener.onAppsChanged()

            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
                listener.onAppsChanged()

            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
                listener.onAppsChanged()

            override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) =
                listener.onAppsChanged()

            override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) =
                listener.onAppsChanged()
        }
        // Profile lock, pause and locale changes reach no LauncherApps callback.
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = listener.onAppsChanged()
        }
        if (registrations.putIfAbsent(listener, Registration(callback, receiver)) != null) return
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        appContext.registerReceiver(receiver, profileAndLocaleFilter(), Context.RECEIVER_NOT_EXPORTED)
    }

    override fun unregister(listener: LauncherAppsSource.Listener) {
        val registration = registrations.remove(listener) ?: return
        launcherApps.unregisterCallback(registration.callback)
        appContext.unregisterReceiver(registration.receiver)
    }

    private fun isAvailable(user: UserHandle): Boolean = try {
        userManager.isUserUnlocked(user) && !userManager.isQuietModeEnabled(user)
    } catch (e: SecurityException) {
        false
    }

    private fun profileAndLocaleFilter() = IntentFilter().apply {
        addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
        addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
        addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
        addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
        addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
        addAction(Intent.ACTION_LOCALE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            addAction(Intent.ACTION_PROFILE_ADDED)
            addAction(Intent.ACTION_PROFILE_REMOVED)
            addAction(Intent.ACTION_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
            addAction(Intent.ACTION_PROFILE_INACCESSIBLE)
        }
    }
}
