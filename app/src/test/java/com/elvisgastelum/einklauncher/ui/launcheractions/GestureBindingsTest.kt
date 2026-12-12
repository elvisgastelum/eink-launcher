package com.elvisgastelum.einklauncher.ui.launcheractions

import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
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

    @Test
    fun withFixedGesturesReturnsTheDefaultBindingsAndKeepsTheRest() {
        val saved = LauncherSettings(
            textSize = TextSize.XL,
            theme = ThemeMode.DARK,
            showDate = false,
            footerNote = "note",
            firstRunDone = true,
            actionBindings = mapOf(
                ActionBinding.SWIPE_LEFT_TO_RIGHT to LauncherAction.Settings,
                ActionBinding.DOUBLE_TAP to LauncherAction.DoNothing,
            ),
        )
        val fixed = saved.withFixedGestures()
        assertEquals(LauncherSettings.DEFAULT_ACTION_BINDINGS, fixed.actionBindings)
        assertEquals(TextSize.XL, fixed.textSize)
        assertEquals(ThemeMode.DARK, fixed.theme)
        assertEquals("note", fixed.footerNote)
        assertEquals(saved.copy(actionBindings = LauncherSettings.DEFAULT_ACTION_BINDINGS), fixed)
    }
}
