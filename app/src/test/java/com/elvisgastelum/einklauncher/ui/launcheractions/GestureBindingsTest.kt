package com.elvisgastelum.einklauncher.ui.launcheractions

import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureBindingsTest {
    private val ran = mutableListOf<LauncherAction>()
    private val runner = LauncherActionRunner { ran += it }

    @Test
    fun defaultsRunTheDefaultActions() {
        val gestures = launcherGestureActions(LauncherSettings(), runner)
        gestures.onDoubleTap()
        gestures.onSwipeLeftToRight()
        gestures.onSwipeRightToLeft()
        assertEquals(
            listOf(LauncherAction.RefreshScreen, LauncherAction.Search, LauncherAction.AppList),
            ran,
        )
    }

    @Test
    fun savedCustomBindingIsUsed() {
        val settings = LauncherSettings(
            actionBindings = mapOf(ActionBinding.SWIPE_LEFT_TO_RIGHT to LauncherAction.Settings),
        )
        launcherGestureActions(settings, runner).onSwipeLeftToRight()
        assertEquals(listOf<LauncherAction>(LauncherAction.Settings), ran)
    }

    @Test
    fun firstRunDoubleTapRefreshesAndSwipesDoNothing() {
        val settings = LauncherSettings(
            actionBindings = mapOf(ActionBinding.DOUBLE_TAP to LauncherAction.DoNothing),
        )
        assertEquals(LauncherAction.DoNothing, settings.action(ActionBinding.DOUBLE_TAP))
        val gestures = firstRunGestureActions(runner)
        gestures.onSwipeLeftToRight()
        gestures.onSwipeRightToLeft()
        assertTrue(ran.isEmpty())
        gestures.onDoubleTap()
        assertEquals(listOf<LauncherAction>(LauncherAction.RefreshScreen), ran)
    }
}
