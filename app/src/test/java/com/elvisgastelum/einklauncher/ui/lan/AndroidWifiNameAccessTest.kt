package com.elvisgastelum.einklauncher.ui.lan

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidWifiNameAccessTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val access = AndroidWifiNameAccess(app)

    private val fine = Manifest.permission.ACCESS_FINE_LOCATION
    private val coarse = Manifest.permission.ACCESS_COARSE_LOCATION

    @Test
    fun withoutPreciseLocationTheNameIsHiddenAndTheScreenAsks() {
        assertFalse(access.granted())
        assertTrue(access.shouldAsk())
    }

    @Test
    fun preciseLocationGivesTheNameAndTheScreenStopsAsking() {
        shadowOf(app).grantPermissions(fine, coarse)
        assertTrue(access.granted())
        assertFalse(access.shouldAsk())
    }

    @Test
    fun approximateLocationAloneKeepsTheNameHidden() {
        shadowOf(app).grantPermissions(coarse)
        assertFalse(access.granted())
        assertTrue(access.shouldAsk())
    }

    @Test
    fun aRefusalAndroidWillAskAgainForKeepsAsking() {
        access.answered(askAgain = true)
        assertTrue(access.shouldAsk())
    }

    @Test
    fun aRefusalAndroidKeepsStopsAskingButAGrantInSettingsStillShowsTheName() {
        access.answered(askAgain = false)
        assertFalse(access.shouldAsk())
        shadowOf(app).grantPermissions(fine)
        assertTrue(access.granted())
    }

    @Test
    fun anAnswerWhileAllowedIsNotARefusal() {
        shadowOf(app).grantPermissions(fine)
        access.answered(askAgain = false)
        shadowOf(app).denyPermissions(fine)
        assertTrue(access.shouldAsk())
    }
}
