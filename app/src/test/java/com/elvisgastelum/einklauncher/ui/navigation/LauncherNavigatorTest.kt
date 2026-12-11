package com.elvisgastelum.einklauncher.ui.navigation

import androidx.lifecycle.SavedStateHandle
import com.elvisgastelum.einklauncher.ui.permissions.OptInService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherNavigatorTest {
    private var swaps = 0
    private val handle = SavedStateHandle()
    private val navigator = LauncherNavigator(handle, onScreenSwap = { swaps++ })

    @Test
    fun backFromSettingsReturnsToHomeWhenOpenedFromHome() {
        navigator.openSettings()
        assertTrue(navigator.back())
        assertEquals(Destination.HOME, navigator.destination.value)
    }

    @Test
    fun openTasksPutsTasksOnTopAndBackReturnsHome() {
        navigator.openTasks()
        assertEquals(Destination.TASKS, navigator.destination.value)
        assertTrue(navigator.back())
        assertEquals(Destination.HOME, navigator.destination.value)
    }

    @Test
    fun savedTasksStackRestoresWithTasksOnTop() {
        val restored = LauncherNavigator(SavedStateHandle(mapOf("back_stack" to "HOME,TASKS")))
        assertEquals(Destination.TASKS, restored.destination.value)
        assertTrue(restored.back())
        assertEquals(Destination.HOME, restored.destination.value)
    }

    @Test
    fun openLanSharingPutsItOnTop() {
        navigator.openLanSharing()
        assertEquals(Destination.LAN_SHARING, navigator.destination.value)
    }

    @Test
    fun backFromLanSharingReturnsToTheScreenThatOpenedIt() {
        navigator.openSettings()
        navigator.openLanSharing()
        assertTrue(navigator.back())
        assertEquals(Destination.SETTINGS, navigator.destination.value)
    }

    @Test
    fun goHomeLeavesLanSharing() {
        navigator.openLanSharing()
        navigator.goHome()
        assertEquals(Destination.HOME, navigator.destination.value)
        assertFalse(navigator.back())
    }

    @Test
    fun savedLanSharingStackRestoresWithItOnTop() {
        val restored = LauncherNavigator(SavedStateHandle(mapOf("back_stack" to "HOME,LAN_SHARING")))
        assertEquals(Destination.LAN_SHARING, restored.destination.value)
        assertTrue(restored.back())
        assertEquals(Destination.HOME, restored.destination.value)
    }

    @Test
    fun backFromSettingsReturnsToListWhenOpenedFromList() {
        navigator.openList()
        navigator.openSettings()
        assertTrue(navigator.back())
        assertEquals(Destination.LIST, navigator.destination.value)
    }

    @Test
    fun navigatingToAStackedDestinationTruncatesTheStack() {
        navigator.openList()
        navigator.openSettings()
        navigator.openList()
        assertEquals(Destination.LIST, navigator.destination.value)
        assertTrue(navigator.back())
        assertEquals(Destination.HOME, navigator.destination.value)
        assertFalse(navigator.back())
    }

    @Test
    fun backAtHomeReturnsFalse() {
        assertFalse(navigator.back())
        assertEquals(Destination.HOME, navigator.destination.value)
    }

    @Test
    fun backClosesTheSheetBeforeNavigating() {
        navigator.openList()
        navigator.openActions(com.elvisgastelum.einklauncher.domain.model.AppKey("a/.A", 0))
        assertTrue(navigator.back())
        assertNull(navigator.actionTarget.value)
        assertEquals(Destination.LIST, navigator.destination.value)
    }

    @Test
    fun goHomeResetsTheStack() {
        navigator.openList()
        navigator.openSettings()
        navigator.goHome()
        assertEquals(Destination.HOME, navigator.destination.value)
        assertFalse(navigator.back())
    }

    @Test
    fun permissionOpensWithServiceAndBackReturnsToOpener() {
        navigator.openList()
        navigator.openPermission(OptInService.ACCESSIBILITY)
        assertEquals(Destination.PERMISSION, navigator.destination.value)
        assertEquals(OptInService.ACCESSIBILITY, navigator.permissionService.value)
        assertTrue(navigator.back())
        assertEquals(Destination.LIST, navigator.destination.value)
    }

    @Test
    fun openSearchFocusesAndLeavingListClearsIt() {
        navigator.openSearch()
        assertEquals(Destination.LIST, navigator.destination.value)
        assertTrue(navigator.focusSearch.value)
        navigator.openList()
        assertTrue(navigator.focusSearch.value)
        navigator.back()
        assertFalse(navigator.focusSearch.value)

        navigator.openSearch()
        navigator.openSettings()
        assertFalse(navigator.focusSearch.value)

        navigator.openSearch()
        navigator.goHome()
        assertFalse(navigator.focusSearch.value)
    }

    @Test
    fun consumedFocusRequestFiresAgainOnNextSearch() {
        navigator.openSearch()
        navigator.consumeFocusSearch()
        assertFalse(navigator.focusSearch.value)
        navigator.openSearch()
        assertEquals(Destination.LIST, navigator.destination.value)
        assertTrue(navigator.focusSearch.value)
    }

    @Test
    fun stackAndPermissionServiceRestore() {
        navigator.openList()
        navigator.openPermission(OptInService.NOTIFICATION_LISTENER)
        val restored = LauncherNavigator(handle)
        assertEquals(Destination.PERMISSION, restored.destination.value)
        assertEquals(OptInService.NOTIFICATION_LISTENER, restored.permissionService.value)
        assertTrue(restored.back())
        assertEquals(Destination.LIST, restored.destination.value)
        assertTrue(restored.back())
        assertEquals(Destination.HOME, restored.destination.value)
    }

    @Test
    fun garbageStackRestoresHome() {
        val bogus = LauncherNavigator(SavedStateHandle(mapOf("back_stack" to "BOGUS,,x")))
        assertEquals(Destination.HOME, bogus.destination.value)
        assertFalse(bogus.back())
    }

    @Test
    fun restoreDropsDuplicatesPermissionWithoutServiceAndAddsHomeRoot() {
        val restored = LauncherNavigator(
            SavedStateHandle(mapOf("back_stack" to "LIST,LIST,PERMISSION,SETTINGS")),
        )
        assertEquals(Destination.SETTINGS, restored.destination.value)
        assertTrue(restored.back())
        assertEquals(Destination.LIST, restored.destination.value)
        assertTrue(restored.back())
        assertEquals(Destination.HOME, restored.destination.value)
        assertFalse(restored.back())
    }

    @Test
    fun onlyHomeListChangesFireScreenSwap() {
        navigator.openList()
        assertEquals(1, swaps)
        navigator.openSettings()
        assertEquals(1, swaps)
        navigator.back()
        assertEquals(1, swaps)
        navigator.back()
        assertEquals(2, swaps)
        navigator.openSettings()
        navigator.goHome()
        assertEquals(2, swaps)
        navigator.openList()
        navigator.goHome()
        assertEquals(4, swaps)
    }
}
