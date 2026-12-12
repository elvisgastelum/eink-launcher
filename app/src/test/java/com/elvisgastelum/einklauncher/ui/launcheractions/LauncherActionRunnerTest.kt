package com.elvisgastelum.einklauncher.ui.launcheractions

import androidx.lifecycle.SavedStateHandle
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.eink.EpdHook
import com.elvisgastelum.einklauncher.eink.RefreshController
import com.elvisgastelum.einklauncher.ui.navigation.Destination
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LauncherActionRunnerTest {
    private class RecordingHook : EpdHook {
        var calls = 0
        override fun requestFullRefresh() {
            calls++
        }
    }

    private val hook = RecordingHook()
    private val controller = RefreshController(hook).apply { configure(enabled = false, flashEveryN = 10) }
    private val navigator = LauncherNavigator(SavedStateHandle())

    private fun runner() = NavigatingActionRunner(
        navigator = navigator,
        flash = controller::requestFlash,
    )

    @Test
    fun refreshScreenFlashesOnce() {
        runner().run(LauncherAction.RefreshScreen)
        assertEquals(1, hook.calls)
        assertEquals(Destination.HOME, navigator.destination.value)
    }

    @Test
    fun appListOpensList() {
        runner().run(LauncherAction.AppList)
        assertEquals(Destination.LIST, navigator.destination.value)
        assertFalse(navigator.focusSearch.value)
    }

    @Test
    fun settingsOpensSettings() {
        runner().run(LauncherAction.Settings)
        assertEquals(Destination.SETTINGS, navigator.destination.value)
    }

    @Test
    fun tasksOpensTasks() {
        runner().run(LauncherAction.Tasks)
        assertEquals(Destination.TASKS, navigator.destination.value)
    }
}
