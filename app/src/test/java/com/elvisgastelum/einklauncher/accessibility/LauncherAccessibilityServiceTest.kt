package com.elvisgastelum.einklauncher.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LauncherAccessibilityServiceTest {
    private lateinit var service: LauncherAccessibilityService
    private val actions = AccessibilitySystemActions()

    @Before
    fun setUp() {
        service = Robolectric.setupService(LauncherAccessibilityService::class.java)
    }

    @After
    fun tearDown() {
        // Clears the process-wide connection so state never leaks between tests.
        service.onDestroy()
    }

    @Test
    fun disabledUntilConnected() {
        assertFalse(actions.isEnabled.value)
        GlobalAction.entries.forEach { assertFalse(actions.perform(it)) }
    }

    @Test
    fun connectedServicePerformsTheMatchingGlobalActions() {
        service.onServiceConnected()
        assertTrue(actions.isEnabled.value)

        GlobalAction.entries.forEach { assertTrue(actions.perform(it)) }

        assertEquals(
            listOf(
                AccessibilityService.GLOBAL_ACTION_RECENTS,
                AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
                AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
            ),
            shadowOf(service).globalActionsPerformed,
        )
    }

    @Test
    fun eventsAreIgnored() {
        service.onServiceConnected()

        service.onAccessibilityEvent(AccessibilityEvent())

        assertTrue(shadowOf(service).globalActionsPerformed.isEmpty())
        assertTrue(actions.isEnabled.value)
    }

    @Test
    fun unbindDisconnects() {
        service.onServiceConnected()

        service.onUnbind(null)

        assertFalse(actions.isEnabled.value)
        GlobalAction.entries.forEach { assertFalse(actions.perform(it)) }
    }

    @Test
    fun destroyDisconnects() {
        service.onServiceConnected()

        service.onDestroy()

        assertFalse(actions.isEnabled.value)
        GlobalAction.entries.forEach { assertFalse(actions.perform(it)) }
    }
}
