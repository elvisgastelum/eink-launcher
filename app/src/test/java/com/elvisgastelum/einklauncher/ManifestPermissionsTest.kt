package com.elvisgastelum.einklauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import com.elvisgastelum.einklauncher.lan.LanSharingService
import com.elvisgastelum.einklauncher.notifications.LauncherNotificationListener
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ManifestPermissionsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun requestedPermissions(): Set<String> {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        return info.requestedPermissions?.toSet().orEmpty()
    }

    @Test
    fun requestsDeletePackages() {
        assertTrue(requestedPermissions().contains("android.permission.REQUEST_DELETE_PACKAGES"))
    }

    /** LAN sharing (MVP-76) serves files on the Wi-Fi network and needs to find the Wi-Fi address. */
    @Test
    fun requestsInternetAndNetworkStateForLanSharing() {
        val requested = requestedPermissions()
        assertTrue(requested.contains("android.permission.INTERNET"))
        assertTrue(requested.contains("android.permission.ACCESS_NETWORK_STATE"))
    }

    /**
     * LAN sharing (MVP-79) shares all of shared storage, read and write, as the owner chose, so it needs All files
     * access. The owner turns it on from the LAN sharing screen; this deliberately replaces the old "no All files
     * access" check.
     */
    @Test
    fun requestsAllFilesAccessForLanSharing() {
        assertTrue(requestedPermissions().contains("android.permission.MANAGE_EXTERNAL_STORAGE"))
    }

    /**
     * The page's `<name>.local` (MVP-80) is answered with the launcher's own Multicast DNS responder, which needs a
     * Wi-Fi multicast lock to hear computers ask for the name. A normal permission, granted at install, and the lock
     * is held only while sharing runs; this deliberately extends the allowlist by that one permission.
     */
    @Test
    fun requestsWifiMulticastForTheLanName() {
        assertTrue(requestedPermissions().contains("android.permission.CHANGE_WIFI_MULTICAST_STATE"))
    }

    @Test
    fun doesNotRequestQueryAllPackages() {
        assertFalse(requestedPermissions().contains("android.permission.QUERY_ALL_PACKAGES"))
    }

    /**
     * The LAN sharing screen shows the Wi-Fi name (MVP-90), which Android gives only to apps with precise location
     * access; apps targeting Android 12 or later must ask for approximate location with it. This deliberately replaces
     * the old "no location" check. There is no background location, and the name comes from ConnectivityManager, so
     * neither ACCESS_WIFI_STATE nor NEARBY_WIFI_DEVICES is needed.
     */
    @Test
    fun requestsPreciseLocationOnlyForTheWifiName() {
        val requested = requestedPermissions()
        assertTrue(requested.contains("android.permission.ACCESS_FINE_LOCATION"))
        assertTrue(requested.contains("android.permission.ACCESS_COARSE_LOCATION"))
        assertFalse(requested.contains("android.permission.ACCESS_BACKGROUND_LOCATION"))
        assertFalse(requested.contains("android.permission.NEARBY_WIFI_DEVICES"))
        assertFalse(requested.contains("android.permission.ACCESS_WIFI_STATE"))
    }

    @Test
    fun requestsOnlyAllowlistedPermissions() {
        val unexpected = requestedPermissions() - ALLOWLIST
        assertTrue("Unexpected permissions: $unexpected", unexpected.isEmpty())
    }

    @Test
    fun mainActivityIsHomeAndSingleTask() {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addCategory(Intent.CATEGORY_DEFAULT)
            .setPackage(context.packageName)
        val matches = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val main = matches.firstOrNull { it.activityInfo.name == MainActivity::class.java.name }
        assertTrue("MainActivity must resolve as HOME", main != null)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, main!!.activityInfo.launchMode)
    }

    private fun serviceInfo(cls: Class<*>) = context.packageManager.getServiceInfo(
        ComponentName(context, cls),
        PackageManager.GET_META_DATA,
    )

    /**
     * LAN sharing (MVP-108) keeps running with the phone locked or on another screen until the owner stops it or 30
     * minutes pass with no computer connected, in a foreground service of the specialUse type (no other type fits a
     * local web page the owner opens on their computer; specialUse has no time limit). Both are normal permissions
     * granted at install; this deliberately extends the allowlist.
     */
    @Test
    fun requestsForegroundServicePermissionsToKeepLanSharingRunning() {
        val requested = requestedPermissions()
        assertTrue(requested.contains("android.permission.FOREGROUND_SERVICE"))
        assertTrue(requested.contains("android.permission.FOREGROUND_SERVICE_SPECIAL_USE"))
    }

    /**
     * A foreground service does not keep the processor running; a partial wake lock, held only while sharing runs,
     * keeps the server and the name answering with the screen off (Android keeps a foreground service's wake locks in
     * Doze). A normal permission.
     */
    @Test
    fun requestsWakeLockSoLanSharingAnswersWithTheScreenOff() {
        assertTrue(requestedPermissions().contains("android.permission.WAKE_LOCK"))
    }

    /**
     * A runtime permission Start sharing asks for with Android's dialog, so "LAN sharing is on" shows with Stop
     * sharing; sharing runs without it too.
     */
    @Test
    fun requestsPostNotificationsForTheLanSharingNotification() {
        assertTrue(requestedPermissions().contains("android.permission.POST_NOTIFICATIONS"))
    }

    /**
     * On Android 17 (API 37) apps that target it may accept connections from the Wi-Fi and send or receive multicast
     * (the `<name>.local` answers) only with ACCESS_LOCAL_NETWORK, a runtime permission Start sharing asks for. Android
     * 16 and lower have no such permission, so the declaration is limited to API 37 and later; this deliberately
     * extends the allowlist.
     */
    @Test
    fun requestsLocalNetworkAccessOnlyFromAndroid17() {
        // PackageManager does not report a permission's minSdkVersion, so read the declaration from the manifest source.
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        assertTrue("ACCESS_LOCAL_NETWORK is not declared", manifest.contains("android.permission.ACCESS_LOCAL_NETWORK"))
        val before = manifest.substringBefore("android.permission.ACCESS_LOCAL_NETWORK")
        val element = manifest.substring(before.lastIndexOf("<uses-permission")).substringBefore("/>")
        assertTrue(element.contains("android:minSdkVersion=\"37\""))
        assertFalse(element.contains("maxSdkVersion"))
    }

    @Test
    fun lanSharingServiceIsNotExportedAndIsASpecialUseForegroundService() {
        val info = serviceInfo(LanSharingService::class.java)
        assertFalse(info.exported)
        assertNull(info.permission)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, info.foregroundServiceType)
        // Robolectric's PackageManager does not support getProperty, so read the declaration from the manifest source.
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        val service = manifest.substringAfter(".lan.LanSharingService").substringBefore("</service>")
        assertTrue(service.contains("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"))
    }

    @Test
    fun notificationListenerIsBoundByPermissionAndNotExported() {
        val info = serviceInfo(LauncherNotificationListener::class.java)
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", info.permission)
        assertFalse(info.exported)
    }

    @Test
    fun declaresNoAccessibilityService() {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SERVICES or PackageManager.GET_META_DATA,
        )
        info.services.orEmpty().forEach {
            assertTrue("${it.name} is an accessibility service", it.permission != "android.permission.BIND_ACCESSIBILITY_SERVICE")
            assertTrue("${it.name} has accessibility meta-data", it.metaData?.keySet().orEmpty().none { k -> k.startsWith("android.accessibilityservice") })
        }
        // PackageManager does not report intent filters of a service, so read the declaration from the manifest source.
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        assertFalse(manifest.contains("BIND_ACCESSIBILITY_SERVICE"))
        assertFalse(manifest.contains("android.accessibilityservice.AccessibilityService"))
        assertFalse(manifest.contains("android.accessibilityservice"))
    }

    @Test
    fun bundlesNoAccessibilityServiceConfig() {
        assertEquals(0, context.resources.getIdentifier("accessibility_service_config", "xml", context.packageName))
    }

    private companion object {
        val ALLOWLIST = setOf(
            "android.permission.REQUEST_DELETE_PACKAGES",
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.CHANGE_WIFI_MULTICAST_STATE",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.WAKE_LOCK",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.ACCESS_LOCAL_NETWORK",
            "com.elvisgastelum.einklauncher.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
    }
}
