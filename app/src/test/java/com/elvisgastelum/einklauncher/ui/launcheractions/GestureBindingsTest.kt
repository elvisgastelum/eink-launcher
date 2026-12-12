package com.elvisgastelum.einklauncher.ui.launcheractions

import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureBindingsTest {
    private val ran = mutableListOf<LauncherAction>()
    private val runner = LauncherActionRunner { ran += it }

    @Test
    fun fixedActionsRunTasksAppListRefreshAndSettings() {
        val gestures = launcherGestureActions(runner)
        gestures.onOpenTasks()
        gestures.onOpenAppList()
        gestures.onDoubleTap()
        assertNotNull(gestures.onOpenSettings)
        gestures.onOpenSettings?.invoke()
        // Back swipes stay Android's Back.
        assertNull(gestures.onBack)
        assertEquals(
            listOf(
                LauncherAction.Tasks,
                LauncherAction.AppList,
                LauncherAction.RefreshScreen,
                LauncherAction.Settings,
            ),
            ran,
        )
    }

    @Test
    fun firstRunDoubleTapRefreshesAndTheRestDoNothing() {
        val gestures = firstRunGestureActions(runner)
        gestures.onOpenTasks()
        gestures.onOpenAppList()
        assertNull(gestures.onOpenSettings)
        // Back swipes are replaced by nothing during setup.
        assertNotNull(gestures.onBack)
        gestures.onBack?.invoke()
        assertTrue(ran.isEmpty())
        gestures.onDoubleTap()
        assertEquals(listOf<LauncherAction>(LauncherAction.RefreshScreen), ran)
    }
}
