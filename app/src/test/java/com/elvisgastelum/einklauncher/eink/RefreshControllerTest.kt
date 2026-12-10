package com.elvisgastelum.einklauncher.eink

import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshControllerTest {
    private class RecordingHook : EpdHook {
        var calls = 0
        override fun requestFullRefresh() {
            calls++
        }
    }

    private val hook = RecordingHook()
    private val controller = RefreshController(hook)

    @Test
    fun disabledNeverFlashes() {
        val events = RefreshEvent.entries
        repeat(50) { assertFalse(controller.onScreenChange(events[it % events.size])) }
        assertEquals(0, hook.calls)
        assertEquals(0L, controller.flashRequests.value)
        assertEquals(0, controller.changeCount)
    }

    @Test
    fun flashesOnNthChangeAndRepeats() {
        controller.configure(enabled = true, flashEveryN = 3)
        assertFalse(controller.onScreenChange(RefreshEvent.PAGE_FLIP))
        assertFalse(controller.onScreenChange(RefreshEvent.SCREEN_SWAP))
        assertTrue(controller.onScreenChange(RefreshEvent.CLOCK_MINUTE))
        assertEquals(1, hook.calls)
        assertEquals(1L, controller.flashRequests.value)
        assertEquals(0, controller.changeCount)
        repeat(2) { assertFalse(controller.onScreenChange(RefreshEvent.PAGE_FLIP)) }
        assertTrue(controller.onScreenChange(RefreshEvent.PAGE_FLIP))
        assertEquals(2L, controller.flashRequests.value)
        assertEquals(2, hook.calls)
    }

    @Test
    fun darkThemeDefaultFlashesSooner() {
        controller.applySettings(LauncherSettings(refreshFlash = true))
        val light = controller.flashEveryN
        controller.applySettings(LauncherSettings(refreshFlash = true, theme = ThemeMode.DARK))
        val dark = controller.flashEveryN
        assertTrue(dark < light)
        repeat(dark - 1) { assertFalse(controller.onScreenChange(RefreshEvent.PAGE_FLIP)) }
        assertTrue(controller.onScreenChange(RefreshEvent.PAGE_FLIP))
        assertEquals(1L, controller.flashRequests.value)
    }

    @Test
    fun disablingResetsTheCount() {
        controller.configure(enabled = true, flashEveryN = 3)
        repeat(2) { controller.onScreenChange(RefreshEvent.PAGE_FLIP) }
        controller.configure(enabled = false, flashEveryN = 3)
        assertEquals(0, controller.changeCount)
        controller.configure(enabled = true, flashEveryN = 3)
        assertFalse(controller.onScreenChange(RefreshEvent.PAGE_FLIP))
        assertFalse(controller.onScreenChange(RefreshEvent.PAGE_FLIP))
        assertTrue(controller.onScreenChange(RefreshEvent.PAGE_FLIP))
    }

    @Test
    fun requestFlashWithAutomaticFlashOffCallsHookOnce() {
        controller.requestFlash()
        assertEquals(1, hook.calls)
        assertEquals(1L, controller.flashRequests.value)
        assertEquals(0, controller.changeCount)
    }

    @Test
    fun requestFlashWithAutomaticFlashOnCallsHookOnceAndKeepsCount() {
        controller.configure(enabled = true, flashEveryN = 3)
        assertFalse(controller.onScreenChange(RefreshEvent.PAGE_FLIP))
        controller.requestFlash()
        assertEquals(1, hook.calls)
        assertEquals(1L, controller.flashRequests.value)
        assertEquals(1, controller.changeCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun configureRejectsZero() {
        controller.configure(enabled = true, flashEveryN = 0)
    }
}
