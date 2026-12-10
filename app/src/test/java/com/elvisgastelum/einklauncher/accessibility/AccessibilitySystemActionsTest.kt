package com.elvisgastelum.einklauncher.accessibility

import android.accessibilityservice.AccessibilityService
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AccessibilitySystemActionsTest {
    private class RecordingPerformer(var result: Boolean = true) : GlobalActionPerformer {
        val calls = mutableListOf<Int>()

        override fun performGlobalAction(action: Int): Boolean {
            calls += action
            return result
        }
    }

    private val connection = AccessibilityConnection()
    private val actions = AccessibilitySystemActions(connection)

    @Test
    fun eachActionTriggersTheMatchingGlobalAction() {
        val performer = RecordingPerformer()
        connection.connect(performer)

        assertTrue(actions.perform(GlobalAction.RECENT_APPS))
        assertTrue(actions.perform(GlobalAction.LOCK_SCREEN))
        assertTrue(actions.perform(GlobalAction.NOTIFICATIONS_PANEL))

        assertEquals(
            listOf(
                AccessibilityService.GLOBAL_ACTION_RECENTS,
                AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
                AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
            ),
            performer.calls,
        )
    }

    @Test
    fun performReturnsThePerformersResult() {
        connection.connect(RecordingPerformer(result = false))
        GlobalAction.entries.forEach { assertFalse(actions.perform(it)) }
    }

    @Test
    fun disconnectedIsDisabledAndEveryActionFails() {
        assertFalse(actions.isEnabled.value)
        GlobalAction.entries.forEach { assertFalse(actions.perform(it)) }
    }

    @Test
    fun enabledOnlyWhileConnected() {
        val performer = RecordingPerformer()
        connection.connect(performer)
        assertTrue(actions.isEnabled.value)

        connection.disconnect(performer)
        assertFalse(actions.isEnabled.value)
        GlobalAction.entries.forEach { assertFalse(actions.perform(it)) }
        assertTrue(performer.calls.isEmpty())
    }

    @Test
    fun staleDisconnectKeepsTheNewerConnection() {
        val stale = RecordingPerformer()
        val current = RecordingPerformer()
        connection.connect(stale)
        connection.connect(current)

        connection.disconnect(stale)

        assertTrue(actions.isEnabled.value)
        assertTrue(actions.perform(GlobalAction.LOCK_SCREEN))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN), current.calls)
        assertTrue(stale.calls.isEmpty())
    }

    @Test
    fun throwingPerformerFailsWithoutCrashing() {
        connection.connect { throw IllegalStateException("service gone") }
        GlobalAction.entries.forEach { assertFalse(actions.perform(it)) }
    }
}
