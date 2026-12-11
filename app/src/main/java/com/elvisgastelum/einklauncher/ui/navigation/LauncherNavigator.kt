package com.elvisgastelum.einklauncher.ui.navigation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.permissions.OptInService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The launcher's screens. First run is not a destination: it covers everything until it is done.
 * [PERMISSION] explains one opt-in service; which one is [LauncherNavigator.permissionService].
 * New destinations go at the end: saved back stacks store the names.
 */
enum class Destination { HOME, LIST, SETTINGS, PERMISSION, TASKS, LAN_SHARING }

/**
 * Navigation state of the single activity: a back stack of [Destination]s (HOME is always the
 * root) and the app whose action sheet is open. All of it lives in [savedState], so it survives
 * rotation and process death.
 *
 * Every change is instant: callers swap the whole screen in one frame, never animate it.
 * [onScreenSwap] runs once per home <-> list swap (feed it to the refresh controller).
 */
class LauncherNavigator(
    private val savedState: SavedStateHandle,
    private val onScreenSwap: () -> Unit = {},
) : ViewModel() {
    private val _permissionService = MutableStateFlow(
        savedState.get<String>(KEY_PERMISSION_SERVICE)
            ?.let { name -> OptInService.entries.firstOrNull { it.name == name } },
    )

    /** The opt-in service the permission page explains, or null when none was chosen. */
    val permissionService: StateFlow<OptInService?> = _permissionService.asStateFlow()

    private var stack: List<Destination> = restoreStack()

    private val _destination = MutableStateFlow(stack.last())

    /** The top of the back stack. */
    val destination: StateFlow<Destination> = _destination.asStateFlow()

    private val _focusSearch = MutableStateFlow(false)

    /** True when the list should focus its search field; cleared as soon as the list is left. */
    val focusSearch: StateFlow<Boolean> = _focusSearch.asStateFlow()

    private val _actionTarget = MutableStateFlow(savedState.get<String>(KEY_ACTION_TARGET)?.let(AppKey::parse))

    /** The app whose action sheet is open, or null when it is closed. */
    val actionTarget: StateFlow<AppKey?> = _actionTarget.asStateFlow()

    fun openList() = navigate(Destination.LIST)

    fun openSettings() = navigate(Destination.SETTINGS)

    fun openTasks() = navigate(Destination.TASKS)

    /** Opens the LAN sharing screen. */
    fun openLanSharing() = navigate(Destination.LAN_SHARING)

    /** Opens the list with its search field focused. */
    fun openSearch() {
        _focusSearch.value = true
        navigate(Destination.LIST)
    }

    /** Clears the focus request once the list has focused its search field, so it fires only once. */
    fun consumeFocusSearch() {
        _focusSearch.value = false
    }

    /** Opens the permission page that explains [service]. */
    fun openPermission(service: OptInService) {
        _permissionService.value = service
        savedState[KEY_PERMISSION_SERVICE] = service.name
        navigate(Destination.PERMISSION)
    }

    /**
     * Back closes the action sheet first, then returns to the screen that opened the current one.
     * Returns false at home with no sheet open: there is nothing to go back to.
     */
    fun back(): Boolean {
        if (_actionTarget.value != null) {
            closeActions()
            return true
        }
        if (stack.size <= 1) return false
        setStack(stack.dropLast(1))
        return true
    }

    /** The Home button: closes the action sheet and returns to home from anywhere. */
    fun goHome() {
        closeActions()
        setStack(listOf(Destination.HOME))
    }

    fun openActions(key: AppKey) = setActionTarget(key)

    fun closeActions() = setActionTarget(null)

    private fun setActionTarget(key: AppKey?) {
        _actionTarget.value = key
        savedState[KEY_ACTION_TARGET] = key?.serialized
    }

    private fun navigate(to: Destination) {
        if (stack.last() == to) return
        val index = stack.indexOf(to)
        setStack(if (index >= 0) stack.take(index + 1) else stack + to)
    }

    private fun setStack(new: List<Destination>) {
        val from = stack.last()
        val to = new.last()
        stack = new
        savedState[KEY_BACK_STACK] = new.joinToString(",") { it.name }
        if (from == to) return
        _destination.value = to
        if (from == Destination.LIST) _focusSearch.value = false
        if (setOf(from, to) == SWAP) onScreenSwap()
    }

    private fun restoreStack(): List<Destination> {
        val hasService = _permissionService.value != null
        val saved = savedState.get<String>(KEY_BACK_STACK)
            ?.split(",")
            ?.mapNotNull { name -> Destination.entries.firstOrNull { it.name == name.trim() } }
            ?.filter { it != Destination.PERMISSION || hasService }
            ?.distinct()
            .orEmpty()
        return if (saved.firstOrNull() == Destination.HOME) saved else listOf(Destination.HOME) + saved.filter { it != Destination.HOME }
    }

    private companion object {
        const val KEY_BACK_STACK = "back_stack"
        const val KEY_PERMISSION_SERVICE = "permission_service"
        const val KEY_ACTION_TARGET = "action_target"
        val SWAP = setOf(Destination.HOME, Destination.LIST)
    }
}
