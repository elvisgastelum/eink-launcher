package com.elvisgastelum.einklauncher.ui.navigation

import android.content.Intent
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.MainActivity
import com.elvisgastelum.einklauncher.domain.model.AppKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MainActivityHomeIntentTest {
    private val homeIntent get() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    private fun navigatorOf(activity: MainActivity): LauncherNavigator =
        // Same store and default key as MainActivity's own `by viewModels`, so this is its instance.
        ViewModelProvider(
            activity,
            viewModelFactory { initializer { LauncherNavigator(createSavedStateHandle()) } },
        )[LauncherNavigator::class.java]

    @Test
    fun homeIntentReturnsToHomeAndClosesTheActionSheet() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val navigator = navigatorOf(controller.get())
        navigator.openList()
        navigator.openActions(AppKey("com.example.a/.Main", 0))

        controller.newIntent(homeIntent)

        assertEquals(Destination.HOME, navigator.destination.value)
        assertNull(navigator.actionTarget.value)
        controller.pause().stop().destroy()
    }

    @Test
    fun nonHomeIntentLeavesNavigationAlone() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val navigator = navigatorOf(controller.get())
        navigator.openList()

        controller.newIntent(Intent(Intent.ACTION_VIEW))

        assertEquals(Destination.LIST, navigator.destination.value)
        controller.pause().stop().destroy()
    }
}
