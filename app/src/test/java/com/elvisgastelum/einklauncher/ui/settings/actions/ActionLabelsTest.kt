package com.elvisgastelum.einklauncher.ui.settings.actions

import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.permissions.OptInService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ActionLabelsTest {
    private val key = AppKey("com.example.a/.Main", 0)
    private val apps = listOf(AppEntry(key, label = "App a", isSystemApp = false, isHidden = false))

    @Test
    fun actionsHaveTheirPickerNames() {
        assertEquals(
            listOf(
                "Refresh screen", "App list", "Search", "Settings", "Tasks", "Recent apps",
                "Open notifications panel", "Lock screen", "Nothing",
            ),
            LauncherAction.SIMPLE.map { it.displayName(apps) },
        )
    }

    @Test
    fun openAppShowsTheAppNameOrNotInstalled() {
        assertEquals("App a", LauncherAction.OpenApp(key).displayName(apps))
        assertEquals("com.example.a (not installed)", LauncherAction.OpenApp(key).displayName(emptyList()))
    }

    @Test
    fun bindingsHaveTheirNames() {
        assertEquals("Double tap", ActionBinding.DOUBLE_TAP.displayName())
        assertEquals("Swipe left to right", ActionBinding.SWIPE_LEFT_TO_RIGHT.displayName())
        assertEquals("Swipe right to left", ActionBinding.SWIPE_RIGHT_TO_LEFT.displayName())
        assertEquals("Home button", ActionBinding.HOME_BUTTON.displayName())
    }

    @Test
    fun onlySystemActionsRequireTheAccessibilityService() {
        listOf(LauncherAction.RecentApps, LauncherAction.LockScreen, LauncherAction.NotificationsPanel)
            .forEach { assertEquals(OptInService.ACCESSIBILITY, it.requiredService) }
        (LauncherAction.SIMPLE - setOf(LauncherAction.RecentApps, LauncherAction.LockScreen, LauncherAction.NotificationsPanel))
            .forEach { assertNull(it.requiredService) }
        assertNull(LauncherAction.OpenApp(key).requiredService)
    }

    @Test
    fun tasksIsNamedAndNeedsNoService() {
        assertEquals("Tasks", LauncherAction.Tasks.displayName(apps))
        assertNull(LauncherAction.Tasks.requiredService)
    }

    @Test
    fun pickerOrderHasOpenAppSecond() {
        assertEquals(10, PICKER_ACTIONS.size)
        assertNull(PICKER_ACTIONS[1])
        assertEquals(LauncherAction.Tasks, PICKER_ACTIONS[PICKER_ACTIONS.indexOf(LauncherAction.Settings) + 1])
        assertEquals(LauncherAction.SIMPLE, PICKER_ACTIONS.filterNotNull())
    }
}
