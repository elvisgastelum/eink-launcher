package com.elvisgastelum.einklauncher.ui.launcheractions

import androidx.lifecycle.SavedStateHandle
import com.elvisgastelum.einklauncher.accessibility.GlobalAction
import com.elvisgastelum.einklauncher.accessibility.SystemActions
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.eink.EpdHook
import com.elvisgastelum.einklauncher.eink.RefreshController
import com.elvisgastelum.einklauncher.ui.navigation.Destination
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import com.elvisgastelum.einklauncher.ui.permissions.OptInService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherActionRunnerTest {
    private class FakeSystemActions(enabled: Boolean, private val result: Boolean = true) : SystemActions {
        override val isEnabled: StateFlow<Boolean> = MutableStateFlow(enabled)
        val performed = mutableListOf<GlobalAction>()

        override fun perform(action: GlobalAction): Boolean {
            performed += action
            return result
        }
    }

    private class RecordingHook : EpdHook {
        var calls = 0
        override fun requestFullRefresh() {
            calls++
        }
    }

    private val installed = AppEntry(AppKey("com.example.a/.Main", 0), "App a", isSystemApp = false, isHidden = false)
    private val launched = mutableListOf<AppEntry>()
    private val hook = RecordingHook()
    private val controller = RefreshController(hook).apply { configure(enabled = false, flashEveryN = 10) }
    private val navigator = LauncherNavigator(SavedStateHandle())

    private fun runner(systemActions: SystemActions = FakeSystemActions(enabled = true)) = NavigatingActionRunner(
        navigator = navigator,
        apps = { listOf(installed) },
        launch = { launched += it },
        flash = controller::requestFlash,
        systemActions = systemActions,
    )

    @Test
    fun refreshScreenFlashesOnce() {
        runner().run(LauncherAction.RefreshScreen)
        assertEquals(1, hook.calls)
        assertEquals(Destination.HOME, navigator.destination.value)
    }

    @Test
    fun openInstalledAppLaunchesIt() {
        runner().run(LauncherAction.OpenApp(installed.key))
        assertEquals(listOf(installed), launched)
    }

    @Test
    fun openMissingAppDoesNothing() {
        runner().run(LauncherAction.OpenApp(AppKey("com.example.gone/.Main", 0)))
        assertTrue(launched.isEmpty())
        assertEquals(Destination.HOME, navigator.destination.value)
    }

    @Test
    fun appListOpensList() {
        runner().run(LauncherAction.AppList)
        assertEquals(Destination.LIST, navigator.destination.value)
        assertFalse(navigator.focusSearch.value)
    }

    @Test
    fun searchOpensListWithFocus() {
        runner().run(LauncherAction.Search)
        assertEquals(Destination.LIST, navigator.destination.value)
        assertTrue(navigator.focusSearch.value)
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

    @Test
    fun doNothingChangesNothing() {
        runner().run(LauncherAction.DoNothing)
        assertEquals(Destination.HOME, navigator.destination.value)
        assertTrue(launched.isEmpty())
        assertEquals(0, hook.calls)
        assertFalse(navigator.focusSearch.value)
    }

    private val systemCases = listOf(
        LauncherAction.RecentApps to GlobalAction.RECENT_APPS,
        LauncherAction.LockScreen to GlobalAction.LOCK_SCREEN,
        LauncherAction.NotificationsPanel to GlobalAction.NOTIFICATIONS_PANEL,
    )

    @Test
    fun systemActionsPerformWhenServiceIsEnabled() {
        for ((action, global) in systemCases) {
            val system = FakeSystemActions(enabled = true)
            runner(system).run(action)
            assertEquals(listOf(global), system.performed)
            assertEquals(Destination.HOME, navigator.destination.value)
            assertNull(navigator.permissionService.value)
        }
    }

    @Test
    fun systemActionsOpenPermissionWhenServiceIsOff() {
        for ((action, _) in systemCases) {
            val nav = LauncherNavigator(SavedStateHandle())
            val system = FakeSystemActions(enabled = false)
            NavigatingActionRunner(nav, { emptyList() }, {}, {}, system).run(action)
            assertTrue(system.performed.isEmpty())
            assertEquals(Destination.PERMISSION, nav.destination.value)
            assertEquals(OptInService.ACCESSIBILITY, nav.permissionService.value)
        }
    }

    @Test
    fun systemActionsOpenPermissionWhenPerformFails() {
        for ((action, global) in systemCases) {
            val nav = LauncherNavigator(SavedStateHandle())
            val system = FakeSystemActions(enabled = true, result = false)
            NavigatingActionRunner(nav, { emptyList() }, {}, {}, system).run(action)
            assertEquals(listOf(global), system.performed)
            assertEquals(Destination.PERMISSION, nav.destination.value)
            assertEquals(OptInService.ACCESSIBILITY, nav.permissionService.value)
        }
    }
}
