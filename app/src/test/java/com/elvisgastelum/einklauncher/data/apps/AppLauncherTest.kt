package com.elvisgastelum.einklauncher.data.apps

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.nomotion.noAnimationOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** LauncherApps sits behind [MainActivityStarter]; Robolectric's shadow cannot target a profile. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppLauncherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val component = ComponentName("com.example", "com.example.Main")

    private class Launch(val component: ComponentName, val userSerial: Long, val options: Bundle?)

    private class FakeStarter(
        private val result: Boolean = true,
        private val failure: Throwable? = null,
    ) : MainActivityStarter {
        val launches = mutableListOf<Launch>()

        override fun startMainActivity(component: ComponentName, userSerial: Long, options: Bundle?): Boolean {
            launches += Launch(component, userSerial, options)
            failure?.let { throw it }
            return result
        }
    }

    private fun entry(key: AppKey = AppKey.of(component, 10)) =
        AppEntry(key = key, label = "Example", isSystemApp = false, isHidden = false)

    @Test
    fun launchPassesComponentAndUserSerialAndReturnsTrue() {
        val starter = FakeStarter()

        assertTrue(AppLauncher(starter).launch(context, entry()))

        val launch = starter.launches.single()
        assertEquals(component, launch.component)
        assertEquals(10L, launch.userSerial)
        assertNotNull(launch.options)
    }

    @Test
    fun launchUsesNoAnimationOptions() {
        val starter = FakeStarter()

        AppLauncher(starter).launch(context, entry())

        val actual = starter.launches.single().options!!
        val expected = noAnimationOptions(context).toBundle()!!
        assertTrue(expected.keySet().isNotEmpty())
        assertEquals(expected.keySet(), actual.keySet())
        for (key in expected.keySet()) {
            @Suppress("DEPRECATION")
            assertEquals(key, expected.get(key), actual.get(key))
        }
    }

    @Test
    fun launchReturnsFalseWhenActivityVanished() {
        val starter = FakeStarter(failure = ActivityNotFoundException("gone"))

        assertFalse(AppLauncher(starter).launch(context, entry()))
    }

    @Test
    fun launchReturnsFalseWhenNotPermitted() {
        val starter = FakeStarter(failure = SecurityException("locked"))

        assertFalse(AppLauncher(starter).launch(context, entry()))
    }

    @Test
    fun launchReturnsFalseWhenProfileIsDisabled() {
        val starter = FakeStarter(failure = IllegalStateException("Cannot start activity for disabled profile"))

        assertFalse(AppLauncher(starter).launch(context, entry()))
    }

    @Test
    fun launchReturnsFalseWhenArgumentsAreRejected() {
        val starter = FakeStarter(failure = IllegalArgumentException("bad user"))

        assertFalse(AppLauncher(starter).launch(context, entry()))
    }

    @Test
    fun launchReturnsFalseWhenProfileIsGone() {
        val starter = FakeStarter(result = false)

        assertFalse(AppLauncher(starter).launch(context, entry()))
        assertEquals(1, starter.launches.size)
    }

    @Test
    fun launchReturnsFalseWithoutStartingWhenKeyIsMalformed() {
        val starter = FakeStarter()

        assertFalse(AppLauncher(starter).launch(context, entry(AppKey("not-a-component", 0))))
        assertTrue(starter.launches.isEmpty())
    }
}
