package com.elvisgastelum.einklauncher.ui.lan

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Android 17 (SDK 37) asks for the local network permission; Android 16 (SDK 36) has none. Robolectric 4.18.1 runs
 * SDK 37 only on Java 21 and these tests run on Java 17, so they run on SDK 35 and give the access the Android version.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidLocalNetworkAccessTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun onAndroid(sdkInt: Int) = AndroidLocalNetworkAccess(app, sdkInt)

    @Test
    fun android16NeitherAsksNorBlocks() {
        val access = onAndroid(36)
        assertTrue(access.granted())
        assertFalse(access.shouldAsk())
    }

    @Test
    fun android16StaysAllowedAfterAnAnswer() {
        val access = onAndroid(36)
        access.answered(askAgain = false)
        assertTrue(access.granted())
        assertFalse(access.shouldAsk())
    }

    @Test
    fun android17WithoutThePermissionIsNotAllowedAndStartAsks() {
        val access = onAndroid(37)
        assertFalse(access.granted())
        assertTrue(access.shouldAsk())
    }

    @Test
    fun android17WithThePermissionIsAllowedAndStopsAsking() {
        val access = onAndroid(37)
        shadowOf(app).grantPermissions(ACCESS_LOCAL_NETWORK)
        assertTrue(access.granted())
        assertFalse(access.shouldAsk())
    }

    @Test
    fun aRefusalAndroidWillAskAgainForKeepsAsking() {
        val access = onAndroid(37)
        access.answered(askAgain = true)
        assertTrue(access.shouldAsk())
        assertFalse(access.granted())
    }

    @Test
    fun aRefusalAndroidKeepsStopsAskingButAGrantInSettingsAllowsIt() {
        val access = onAndroid(37)
        access.answered(askAgain = false)
        assertFalse(access.shouldAsk())
        shadowOf(app).grantPermissions(ACCESS_LOCAL_NETWORK)
        assertTrue(access.granted())
    }

    @Test
    fun anAnswerWhileAllowedIsNotARefusal() {
        val access = onAndroid(37)
        shadowOf(app).grantPermissions(ACCESS_LOCAL_NETWORK)
        access.answered(askAgain = false)
        shadowOf(app).denyPermissions(ACCESS_LOCAL_NETWORK)
        assertTrue(access.shouldAsk())
    }

    @Test
    fun theNameIsAndroidsOwnPermission() {
        assertEquals(Manifest.permission.ACCESS_LOCAL_NETWORK, ACCESS_LOCAL_NETWORK)
    }
}
