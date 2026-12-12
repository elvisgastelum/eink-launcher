package com.elvisgastelum.einklauncher.data.settings

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DeviceNameSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val uri = Settings.Global.getUriFor(Settings.Global.DEVICE_NAME)

    private fun observers() = shadowOf(context.contentResolver).getContentObservers(uri)

    /**
     * With no change to the phone's name, collecting still gives a first signal, and the observer is registered
     * by then. This test runs on one thread, so it cannot tell whether the signal was sent before or after the
     * registration; it pins only that the signal comes without a change.
     */
    @Test
    fun theAndroidSourceSendsAFirstSignalWithoutAChange() = runBlocking {
        var registeredAtSignal = false
        withTimeout(5_000) {
            DeviceNameSource.android(context).changes()
                .onEach { registeredAtSignal = observers().isNotEmpty() }
                .first()
        }
        assertTrue(registeredAtSignal)
    }

    @Test
    fun theObserverIsRemovedWhenCollectionStops() = runBlocking {
        withTimeout(5_000) { DeviceNameSource.android(context).changes().first() }
        assertTrue(observers().isEmpty())
    }
}
