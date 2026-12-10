package com.elvisgastelum.einklauncher.ui.navigation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.elvisgastelum.einklauncher.domain.model.AppKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The launcher's screens. First run is not a destination: it covers everything until it is done. */
enum class Destination { HOME, LIST, SETTINGS }

/**
 * Navigation state of the single activity: the current [Destination] and the app whose action
 * sheet is open. Both live in [savedState], so they survive rotation and process death.
 *
 * Every change is instant: callers swap the whole screen in one frame, never animate it.
 * [onScreenSwap] runs once per home <-> list swap (feed it to the refresh controller).
 */
class LauncherNavigator(
    private val savedState: SavedStateHandle,
    private val onScreenSwap: () -> Unit = {},
) : ViewModel() {
    private val _destination = MutableStateFlow(
        savedState.get<String>(KEY_DESTINATION)
            ?.let { name -> Destination.entries.firstOrNull { it.name == name } }
            ?: Destination.HOME,
    )
    val destination: StateFlow<Destination> = _destination.asStateFlow()

    private val _actionTarget = MutableStateFlow(savedState.get<String>(KEY_ACTION_TARGET)?.let(AppKey::parse))

    /** The app whose action sheet is open, or null when it is closed. */
    val actionTarget: StateFlow<AppKey?> = _actionTarget.asStateFlow()

    fun openList() = navigate(Destination.LIST)

    fun openSettings() = navigate(Destination.SETTINGS)

    /**
     * Back closes the action sheet first, then returns settings -> list -> home.
     * Returns false at home with no sheet open: there is nothing to go back to.
     */
    fun back(): Boolean {
        if (_actionTarget.value != null) {
            closeActions()
            return true
        }
        when (_destination.value) {
            Destination.HOME -> return false
            Destination.LIST -> navigate(Destination.HOME)
            Destination.SETTINGS -> navigate(Destination.LIST)
        }
        return true
    }

    /** The Home button: closes the action sheet and returns to home from anywhere. */
    fun goHome() {
        closeActions()
        navigate(Destination.HOME)
    }

    fun openActions(key: AppKey) = setActionTarget(key)

    fun closeActions() = setActionTarget(null)

    private fun setActionTarget(key: AppKey?) {
        _actionTarget.value = key
        savedState[KEY_ACTION_TARGET] = key?.serialized
    }

    private fun navigate(to: Destination) {
        val from = _destination.value
        if (from == to) return
        _destination.value = to
        savedState[KEY_DESTINATION] = to.name
        if (setOf(from, to) == SWAP) onScreenSwap()
    }

    private companion object {
        const val KEY_DESTINATION = "destination"
        const val KEY_ACTION_TARGET = "action_target"
        val SWAP = setOf(Destination.HOME, Destination.LIST)
    }
}
