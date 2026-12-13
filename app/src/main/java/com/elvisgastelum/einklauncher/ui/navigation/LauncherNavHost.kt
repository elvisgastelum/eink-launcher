package com.elvisgastelum.einklauncher.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.elvisgastelum.einklauncher.data.settings.HapticFeedback
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TasksOnHome
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.domain.tasks.TaskCounts
import com.elvisgastelum.einklauncher.domain.tasks.TaskFilter
import com.elvisgastelum.einklauncher.eink.RefreshEvent
import com.elvisgastelum.einklauncher.ui.actions.ActionSheet
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.components.PopUpState
import com.elvisgastelum.einklauncher.ui.firstrun.FirstRunScreen
import com.elvisgastelum.einklauncher.ui.home.CollectRunningTask
import com.elvisgastelum.einklauncher.ui.home.FavoriteMove
import com.elvisgastelum.einklauncher.ui.home.HomeRunningTimer
import com.elvisgastelum.einklauncher.ui.home.HomeScreen
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.haptics.LocalHapticFeedbackSetting
import com.elvisgastelum.einklauncher.ui.home.moveShownFavorite
import com.elvisgastelum.einklauncher.ui.home.rememberHomeSharing
import com.elvisgastelum.einklauncher.ui.home.resolveFavorites
import com.elvisgastelum.einklauncher.ui.lan.LanSharingRoute
import com.elvisgastelum.einklauncher.ui.launcheractions.LocalLauncherActionRunner
import com.elvisgastelum.einklauncher.ui.launcheractions.NavigatingActionRunner
import com.elvisgastelum.einklauncher.ui.launcheractions.firstRunGestureActions
import com.elvisgastelum.einklauncher.ui.launcheractions.launcherGestureActions
import com.elvisgastelum.einklauncher.ui.list.AppListScreen
import com.elvisgastelum.einklauncher.ui.nomotion.safeAreaAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.tasks.TasksRoute
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Shows the current [Destination] and the action sheet on top of it. Screens swap in one frame
 * with plain `when` branches: no transitions. Back always stays inside the launcher.
 *
 * Each screen on the back stack keeps its remembered state while a screen opened from it is on top, so Back and
 * Close return to the screen, Settings section and page it was left on. A screen opened anew starts fresh.
 *
 * This is the app shell: it pads every screen once by the safe area (status bar, display cutout,
 * navigation bars and bottom gesture strip, with equal sides) and, on every screen but home after first run, the
 * keyboard's final inset.
 * Screens add no window-inset padding of their own; the action sheet still covers the whole screen, and pop-ups
 * (opened through [com.elvisgastelum.einklauncher.ui.components.LocalPopUps]) are drawn here over the whole screen too.
 *
 * [settings] and [apps] are null until they first load; nothing but the background is drawn
 * before [settings] is known, so first run never flickers past. Hidden apps never reach home
 * or the list.
 *
 * [tasksRepository] feeds the Tasks screen and the open task count on home; tapping that count opens Tasks
 * on the count's tab.
 *
 * One [NavigatingActionRunner] serves every screen, and the owner's fixed gestures (or the first-run ones) are
 * provided to all of them; saved gesture bindings stay in storage but no screen acts on them, so home's button always
 * opens the app list. [onFlash] requests one full refresh.
 */
@Composable
fun LauncherNavHost(
    navigator: LauncherNavigator,
    settings: LauncherSettings?,
    apps: List<AppEntry>?,
    favorites: List<AppKey>,
    repository: SettingsRepository,
    tasksRepository: TasksRepository,
    onLaunch: (AppEntry) -> Unit,
    onRefreshEvent: (RefreshEvent) -> Unit,
    modifier: Modifier = Modifier,
    onFlash: () -> Unit = {},
) {
    // The screen and the key its state is kept under come from the same stack, so they never disagree for a frame.
    val backStack by navigator.backStack.collectAsState()
    val entry = backStack.last()
    val destination = entry.destination
    val screenStates = rememberBackStackScreenStates(backStack)
    val actionTarget by navigator.actionTarget.collectAsState()
    val scope = rememberCoroutineScope()
    val visibleApps = remember(apps) { apps.orEmpty().filterNot { it.isHidden } }
    // The last open task counts outlive Home, so Home has them on its first frame each time it shows.
    val homeTaskCounts = remember { mutableStateOf<TaskCounts?>(null) }
    // MVP-129: the running task, kept as the counts are, and the task whose page home's running line asks Tasks to
    // open.
    val homeRunningTask = remember { mutableStateOf<Task?>(null) }
    var openTaskPage by rememberSaveable { mutableStateOf<Long?>(null) }

    val latestApps by rememberUpdatedState(apps.orEmpty())
    val latestOnFlash by rememberUpdatedState(onFlash)
    val runner = remember(navigator) {
        NavigatingActionRunner(
            navigator = navigator,
            flash = { latestOnFlash() },
        )
    }
    val firstRunDone = settings?.firstRunDone == true
    val gestureActions = remember(firstRunDone, runner) {
        if (firstRunDone) launcherGestureActions(runner) else firstRunGestureActions(runner)
    }

    // A launcher never finishes on Back; at home the press is swallowed.
    BackHandler { navigator.back() }

    // The favorite being moved on home (screen 5a), as its saved key: Move in a favorite's menu on home starts it, and
    // leaving home ends it.
    var movingFavorite by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(destination) { if (destination != Destination.HOME) movingFavorite = null }
    // Each Up or Down is saved at once, one tap after the other (a tap reads the order the one before saved); a write
    // that fails leaves the favorite where it was.
    val moveLock = remember { Mutex() }
    fun moveFavorite(key: AppKey, direction: Int) {
        scope.launch {
            try {
                moveLock.withLock { moveShownFavorite(repository, latestApps, key, direction) }
            } catch (_: IOException) {
                // The order on home stays as saved.
            }
        }
    }

    // A pop-up never outlives its screen: a new destination gets a fresh state, so no frame draws a stale one.
    val popUps = remember(destination) { PopUpState() }

    Box(modifier.fillMaxSize().background(EInkTheme.colors.background)) {
        PopUpHost(state = popUps) {
            // The one place that pads screens by window insets: every screen sits inside the safe area. The action sheet
            // below stays outside it, so overlays still cover the whole screen. Home has no text field of its own, so a
            // keyboard over home belongs to a sheet over it (Rename): home is not padded by it and keeps its rows per
            // page and its pages. Every other screen moves its content above the keyboard.
            val keyboardPadsScreen = settings?.firstRunDone != true || destination != Destination.HOME
            Box(Modifier.fillMaxSize().safeAreaAndImeFinalPadding(keyboard = keyboardPadsScreen)) {
                // Every paged screen ticks at the stored "Haptic feedback" strength.
                CompositionLocalProvider(
                    LocalLauncherActionRunner provides runner,
                    LocalHapticFeedbackSetting provides (settings?.hapticFeedback ?: HapticFeedback.DEFAULT),
                ) {
                    ProvideLauncherGestures(gestureActions) {
                        when {
                            settings == null -> Unit
                            !settings.firstRunDone -> Box(Modifier.fillMaxSize().launcherGestures()) {
                                FirstRunScreen(
                                    repository = repository,
                                    apps = visibleApps,
                                    onDone = { scope.launch { repository.setFirstRunDone(true) } },
                                )
                            }
                            else -> screenStates.SaveableStateProvider(entry.key) {
                                when (destination) {
                                    Destination.HOME -> {
                                        CollectHomeTaskCounts(
                                            tasksRepository,
                                            shown = settings.tasksOnHome != TasksOnHome.OFF,
                                            into = homeTaskCounts,
                                        )
                                        CollectRunningTask(
                                            tasksRepository,
                                            shown = settings.tasksOnHome != TasksOnHome.OFF,
                                            into = homeRunningTask,
                                        )
                                        HomeScreen(
                                            favorites = remember(favorites, apps) { resolveFavorites(favorites, apps.orEmpty()) },
                                            settings = settings,
                                            onLaunch = onLaunch,
                                            onLongPress = { navigator.openActions(it.key) },
                                            onOpenSettings = navigator::openSettings,
                                            onClockMinute = { onRefreshEvent(RefreshEvent.CLOCK_MINUTE) },
                                            onPageFlip = { onRefreshEvent(RefreshEvent.PAGE_FLIP) },
                                            taskCounts = homeTaskCounts.value,
                                            onOpenTasks = { tab -> scope.launch { openTasksOn(tab, tasksRepository, navigator) } },
                                            onOpenLanSharing = navigator::openLanSharing,
                                            move = movingFavorite?.let(AppKey::parse)?.let { key ->
                                                FavoriteMove(
                                                    key = key,
                                                    onUp = { moveFavorite(key, -1) },
                                                    onDown = { moveFavorite(key, +1) },
                                                    onDone = { movingFavorite = null },
                                                )
                                            },
                                            sharing = rememberHomeSharing(),
                                            running = homeRunningTask.value?.let { task ->
                                                HomeRunningTimer(task = task, now = tasksRepository::now) {
                                                    openTaskPage = task.id
                                                    navigator.openTasks()
                                                }
                                            },
                                        )
                                    }
                                    Destination.LIST -> AppListScreen(
                                        apps = visibleApps,
                                        settings = settings,
                                        onLaunch = onLaunch,
                                        onLongPress = { navigator.openActions(it.key) },
                                        onOpenSettings = navigator::openSettings,
                                        onPageFlip = { onRefreshEvent(RefreshEvent.PAGE_FLIP) },
                                        // The list's only close is its left-to-right swipe, which returns home from anywhere.
                                        onClose = navigator::goHome,
                                    )
                                    Destination.SETTINGS -> SettingsNavigation(
                                        repository = repository,
                                        settings = settings,
                                        apps = apps.orEmpty(),
                                        onClose = { navigator.back() },
                                    )
                                    Destination.TASKS -> {
                                        // Tasks is where the counts change: keep them current for Home's first frame back.
                                        CollectHomeTaskCounts(
                                            tasksRepository,
                                            shown = settings.tasksOnHome != TasksOnHome.OFF,
                                            into = homeTaskCounts,
                                        )
                                        CollectRunningTask(
                                            tasksRepository,
                                            shown = settings.tasksOnHome != TasksOnHome.OFF,
                                            into = homeRunningTask,
                                        )
                                        TasksRoute(
                                            repository = tasksRepository,
                                            onClose = { navigator.back() },
                                            onGoHome = navigator::goHome,
                                            openTaskPage = openTaskPage,
                                            onTaskPageOpened = { openTaskPage = null },
                                        )
                                    }
                                    Destination.LAN_SHARING -> LanSharingRoute(onBack = { navigator.back() })
                                }
                            }
                        }
                    }
                }
            }

            val target = actionTarget?.let { key -> apps?.firstOrNull { it.key == key } }
            // The target vanished (uninstalled or hidden elsewhere): close instead of showing a stale sheet.
            LaunchedEffect(actionTarget, apps) {
                if (actionTarget != null && apps != null && target == null) navigator.closeActions()
            }
            if (settings?.firstRunDone == true) {
                ActionSheet(
                    target = target,
                    isFavorite = target != null && target.key in favorites,
                    repository = repository,
                    onDismiss = navigator::closeActions,
                    // Move is offered only for a favorite long-pressed on home (screen 5b), not from the app list.
                    onMove = target?.takeIf { destination == Destination.HOME }?.let { app ->
                        { movingFavorite = app.key.serialized }
                    },
                )
            }
        }
    }
}

/**
 * Holds the saved state of each screen on [backStack] (its rememberSaveable values: a page, Settings' open section and
 * sub-page) under its entry's key while another screen is on top, and drops it once the entry leaves the stack. A
 * screen opened again is a new entry with a new key, so it starts fresh. The holder is saved itself, so the states
 * outlive process death along with the navigator's saved stack.
 */
@Composable
private fun rememberBackStackScreenStates(backStack: List<BackStackEntry>): SaveableStateHolder {
    val states = rememberSaveableStateHolder()
    val stackedKeys = remember { mutableSetOf<String>() }
    // Runs after the frame is applied: a screen that just left has saved its state into the holder by then.
    SideEffect {
        val keys = backStack.mapTo(HashSet()) { it.key }
        stackedKeys.filterNot(keys::contains).forEach(states::removeState)
        stackedKeys.retainAll(keys)
        stackedKeys.addAll(keys)
    }
    return states
}

/**
 * Keeps [into] at the open task counts while the calling screen (Home or Tasks) is composed, they are [shown] and
 * the launcher is started; the last counts stay in [into] in between. With Tasks on home Off the tasks are not read
 * and [into] is cleared.
 */
@Composable
private fun CollectHomeTaskCounts(tasksRepository: TasksRepository, shown: Boolean, into: MutableState<TaskCounts?>) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val started = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(tasksRepository, shown, started) {
        if (!shown) into.value = null
        if (shown && started) tasksRepository.counts.collect { into.value = it }
    }
}

/** Stores [tab] as the tab Tasks opens on, then opens Tasks; a store that cannot be written still opens Tasks. */
private suspend fun openTasksOn(tab: TaskFilter, tasksRepository: TasksRepository, navigator: LauncherNavigator) {
    try {
        tasksRepository.setLastTab(tab)
    } catch (_: IOException) {
        // Tasks opens on the tab it had.
    }
    navigator.openTasks()
}
