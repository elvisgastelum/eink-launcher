package com.elvisgastelum.einklauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import com.elvisgastelum.einklauncher.accessibility.LauncherAccessibilityService
import com.elvisgastelum.einklauncher.notifications.LauncherNotificationListener
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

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

    @Test
    fun notificationListenerIsBoundByPermissionAndNotExported() {
        val info = serviceInfo(LauncherNotificationListener::class.java)
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", info.permission)
        assertFalse(info.exported)
    }

    @Test
    fun accessibilityServiceIsBoundByPermissionAndNotExported() {
        val info = serviceInfo(LauncherAccessibilityService::class.java)
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", info.permission)
        assertFalse(info.exported)
    }

    @Test
    fun accessibilityConfigSubscribesToNoEventsAndReadsNoWindowContent() {
        val parser = context.resources.getXml(R.xml.accessibility_service_config)
        while (parser.eventType != XmlPullParser.START_TAG) parser.next()
        assertEquals("accessibility-service", parser.name)
        val ns = "http://schemas.android.com/apk/res/android"
        val eventTypes = parser.getAttributeValue(ns, "accessibilityEventTypes")
        assertTrue("No event types may be subscribed", eventTypes == null || eventTypes == "0")
        assertEquals("false", parser.getAttributeValue(ns, "canRetrieveWindowContent"))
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
            "com.elvisgastelum.einklauncher.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
        )
    }
}
