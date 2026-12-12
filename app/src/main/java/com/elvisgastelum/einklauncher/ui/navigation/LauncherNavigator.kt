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
 * One visit to a [destination] on the back stack. [id] is unique among every entry the navigator has opened and is
 * saved with the stack, so it survives process death. The host keeps the screen's remembered state (a page, Settings'
 * open section) under [key] while the entry stays on the stack; a screen opened again is a new entry and starts fresh.
 */
data class BackStackEntry(val destination: Destination, val id: Int) {
    /** Names this entry in the saved back stack and in the host's saved screen states. */
    val key: String get() = "${destination.name}:$id"
}

/**
 * Navigation state of the single activity: a back stack of [BackStackEntry]s (HOME is always the
 * root, and a destination is on the stack at most once) and the app whose action sheet is open. All of
 * it lives in [savedState], so it survives rotation and process death.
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

    /** The id the next new entry gets; [restoreStack] moves it past every restored one. */
    private var nextId = 0

    private var stack: List<BackStackEntry> = restoreStack()

    private val _backStack = MutableStateFlow(stack)

    /** The back stack, home first: the host keeps each entry's screen state under [BackStackEntry.key]. */
    val backStack: StateFlow<List<BackStackEntry>> = _backStack.asStateFlow()

    private val _destination = MutableStateFlow(stack.last().destination)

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

    /**
     * The Home button: closes the action sheet and returns to home from anywhere. Home stays the same entry, so it
     * keeps its page.
     */
    fun goHome() {
        closeActions()
        setStack(stack.take(1))
    }

    fun openActions(key: AppKey) = setActionTarget(key)

    fun closeActions() = setActionTarget(null)

    private fun setActionTarget(key: AppKey?) {
        _actionTarget.value = key
        savedState[KEY_ACTION_TARGET] = key?.serialized
    }

    /** Opens [to] as a new entry, or returns to its entry (dropping the ones above it) when it is already stacked. */
    private fun navigate(to: Destination) {
        if (stack.last().destination == to) return
        val index = stack.indexOfFirst { it.destination == to }
        setStack(if (index >= 0) stack.take(index + 1) else stack + BackStackEntry(to, nextId++))
    }

    private fun setStack(new: List<BackStackEntry>) {
        val from = stack.last().destination
        val to = new.last().destination
        stack = new
        _backStack.value = new
        savedState[KEY_BACK_STACK] = new.joinToString(",") { it.key }
        savedState[KEY_NEXT_ENTRY_ID] = nextId
        if (from == to) return
        _destination.value = to
        if (from == Destination.LIST) _focusSearch.value = false
        if (setOf(from, to) == SWAP) onScreenSwap()
    }

    /**
     * Reads the saved stack: "NAME:id" entries, or bare names as saved before entries had ids. Unknown names, a
     * permission page without its service and repeated destinations are dropped, and HOME is put first when missing.
     * An entry without a usable id (missing or repeated) gets a new one.
     */
    private fun restoreStack(): List<BackStackEntry> {
        val hasService = _permissionService.value != null
        val saved = savedState.get<String>(KEY_BACK_STACK)
            ?.split(",")
            ?.mapNotNull { token ->
                val parts = token.trim().split(":", limit = 2)
                Destination.entries.firstOrNull { it.name == parts[0] }
                    ?.let { it to parts.getOrNull(1)?.toIntOrNull()?.takeIf { id -> id >= 0 } }
            }
            ?.filter { (destination, _) -> destination != Destination.PERMISSION || hasService }
            ?.distinctBy { (destination, _) -> destination }
            .orEmpty()
        val rooted = if (saved.firstOrNull()?.first == Destination.HOME) {
            saved
        } else {
            listOf(Destination.HOME to null) + saved.filter { (destination, _) -> destination != Destination.HOME }
        }
        val restoredIds = rooted.mapNotNull { (_, id) -> id }
        nextId = maxOf(savedState.get<Int>(KEY_NEXT_ENTRY_ID) ?: 0, (restoredIds.maxOrNull() ?: -1) + 1)
        val used = HashSet<Int>()
        return rooted.map { (destination, id) ->
            BackStackEntry(destination, if (id != null && used.add(id)) id else nextId++)
        }
    }

    private companion object {
        const val KEY_BACK_STACK = "back_stack"
        const val KEY_NEXT_ENTRY_ID = "next_entry_id"
        const val KEY_PERMISSION_SERVICE = "permission_service"
        const val KEY_ACTION_TARGET = "action_target"
        val SWAP = setOf(Destination.HOME, Destination.LIST)
    }
}
