package com.elvisgastelum.einklauncher.domain.action

import com.elvisgastelum.einklauncher.domain.model.AppKey
import org.junit.Assert.assertEquals
import org.junit.Test

class LauncherActionTest {

    private val key = AppKey("com.example/.Main", 0L)
    private val fallback: LauncherAction = LauncherAction.DoNothing

    @Test
    fun everySimpleActionRoundTrips() {
        LauncherAction.SIMPLE.forEach { action ->
            assertEquals(action, LauncherAction.decode(action.storageId, fallback))
        }
    }

    @Test
    fun openAppRoundTripsWithHashInComponent() {
        val action = LauncherAction.OpenApp(AppKey("com.example/.Main#alias", 10L))
        assertEquals(action, LauncherAction.decode(action.storageId, fallback))
        assertEquals(
            LauncherAction.OpenApp(key),
            LauncherAction.decode("open_app:com.example/.Main#0", fallback),
        )
    }

    @Test
    fun storageIdsAreDistinctAndPinned() {
        val all = LauncherAction.SIMPLE + LauncherAction.OpenApp(key)
        assertEquals(all.size, all.map { it.storageId }.toSet().size)
        assertEquals(
            listOf(
                "refresh_screen",
                "app_list",
                "search",
                "settings",
                "tasks",
                "recent_apps",
                "notifications_panel",
                "lock_screen",
                "nothing",
            ),
            LauncherAction.SIMPLE.map { it.storageId },
        )
        assertEquals("open_app:com.example/.Main#0", LauncherAction.OpenApp(key).storageId)
        assertEquals("open_app:", LauncherAction.OPEN_APP_PREFIX)
    }

    @Test
    fun simpleHasNineEntriesAndWithOpenAppCoversTenKinds() {
        assertEquals(9, LauncherAction.SIMPLE.size)
        val kinds = (LauncherAction.SIMPLE + LauncherAction.OpenApp(key)).map { it::class }.toSet()
        assertEquals(10, kinds.size)
    }

    @Test
    fun invalidValuesDecodeToDefault() {
        listOf(null, "", "bogus", "open_app:", "open_app:no-serial").forEach { raw ->
            assertEquals(fallback, LauncherAction.decode(raw, fallback))
            assertEquals(LauncherAction.AppList, LauncherAction.decode(raw, LauncherAction.AppList))
        }
    }

    @Test
    fun bindingsFallBackToTheirDefaults() {
        ActionBinding.entries.forEach { binding ->
            assertEquals(binding.default, binding.decode("bogus"))
            assertEquals(binding.default, binding.decode(null))
        }
    }

    @Test
    fun bindingDecodeReadsStoredAction() {
        assertEquals(
            LauncherAction.LockScreen,
            ActionBinding.DOUBLE_TAP.decode(LauncherAction.LockScreen.storageId),
        )
    }

    @Test
    fun tasksSitsRightAfterSettingsAndDecodes() {
        val settings = LauncherAction.SIMPLE.indexOf(LauncherAction.Settings)
        assertEquals(LauncherAction.Tasks, LauncherAction.SIMPLE[settings + 1])
        assertEquals("tasks", LauncherAction.Tasks.storageId)
        assertEquals(LauncherAction.Tasks, LauncherAction.decode("tasks", fallback))
    }

    @Test
    fun bindingDefaultsArePinned() {
        assertEquals(LauncherAction.RefreshScreen, ActionBinding.DOUBLE_TAP.default)
        assertEquals(LauncherAction.AppList, ActionBinding.SWIPE_RIGHT_TO_LEFT.default)
        assertEquals(LauncherAction.Tasks, ActionBinding.SWIPE_LEFT_TO_RIGHT.default)
        assertEquals(LauncherAction.AppList, ActionBinding.HOME_BUTTON.default)
    }

    @Test
    fun bindingStorageIdsAreDistinct() {
        val ids = ActionBinding.entries.map { it.storageId }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(
            listOf("double_tap", "swipe_right_to_left", "swipe_left_to_right", "home_button"),
            ids,
        )
    }
}
