package com.elvisgastelum.einklauncher

import android.content.Intent
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.lan.ACTION_OPEN_LAN_SHARING
import com.elvisgastelum.einklauncher.ui.navigation.Destination
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** The LAN sharing notification's tap (MVP-108) opens the LAN sharing screen. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class OpenLanSharingIntentTest {
    private fun navigatorOf(activity: MainActivity): LauncherNavigator =
        // Same store and default key as MainActivity's own `by viewModels`, so this is its instance.
        ViewModelProvider(
            activity,
            viewModelFactory { initializer { LauncherNavigator(createSavedStateHandle()) } },
        )[LauncherNavigator::class.java]

    @Test
    fun theOpenLanSharingActionOpensLanSharing() {
        assertTrue(Intent(ACTION_OPEN_LAN_SHARING).opensLanSharing())
    }

    @Test
    fun aHomeIntentDoesNotOpenLanSharing() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        assertFalse(home.opensLanSharing())
    }

    @Test
    fun anIntentWithNoActionDoesNotOpenLanSharing() {
        assertFalse(Intent().opensLanSharing())
    }

    @Test
    fun launchingWithTheOpenLanSharingActionShowsLanSharing() {
        val controller = Robolectric.buildActivity(MainActivity::class.java, Intent(ACTION_OPEN_LAN_SHARING)).setup()
        val navigator = navigatorOf(controller.get())

        assertEquals(Destination.LAN_SHARING, navigator.destination.value)
        controller.pause().stop().destroy()
    }

    @Test
    fun aNewOpenLanSharingIntentOpensLanSharingFromHome() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val navigator = navigatorOf(controller.get())
        assertEquals(Destination.HOME, navigator.destination.value)

        controller.newIntent(Intent(ACTION_OPEN_LAN_SHARING))

        assertEquals(Destination.LAN_SHARING, navigator.destination.value)
        controller.pause().stop().destroy()
    }
}
