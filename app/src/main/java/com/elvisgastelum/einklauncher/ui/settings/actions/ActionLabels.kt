package com.elvisgastelum.einklauncher.ui.settings.actions

import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.permissions.OptInService
import com.elvisgastelum.einklauncher.ui.settings.favorites.settingsEntryLabel

/** The action as the settings screens show it; [apps] resolves the name of an Open app target. */
fun LauncherAction.displayName(apps: List<AppEntry>): String = when (this) {
    LauncherAction.RefreshScreen -> "Refresh screen"
    is LauncherAction.OpenApp -> settingsEntryLabel(app, apps)
    LauncherAction.AppList -> "App list"
    LauncherAction.Search -> "Search"
    LauncherAction.Settings -> "Settings"
    LauncherAction.Tasks -> "Tasks"
    LauncherAction.RecentApps -> "Recent apps"
    LauncherAction.NotificationsPanel -> "Open notifications panel"
    LauncherAction.LockScreen -> "Lock screen"
    LauncherAction.DoNothing -> "Nothing"
}

/** The binding as the settings screens show it. */
fun ActionBinding.displayName(): String = when (this) {
    ActionBinding.DOUBLE_TAP -> "Double tap"
    ActionBinding.SWIPE_LEFT_TO_RIGHT -> "Swipe left to right"
    ActionBinding.SWIPE_RIGHT_TO_LEFT -> "Swipe right to left"
    ActionBinding.HOME_BUTTON -> "Home button"
}

/** The opt-in service this action needs to run, or null when it needs none. */
val LauncherAction.requiredService: OptInService?
    get() = when (this) {
        LauncherAction.RecentApps, LauncherAction.LockScreen, LauncherAction.NotificationsPanel -> OptInService.ACCESSIBILITY
        else -> null
    }

/**
 * The action picker entries in order. A null entry is "Open app": it is not an action yet, it opens
 * the app picker, and the picked app makes the [LauncherAction.OpenApp].
 */
val PICKER_ACTIONS: List<LauncherAction?> = listOf(
    LauncherAction.RefreshScreen,
    null,
    LauncherAction.AppList,
    LauncherAction.Search,
    LauncherAction.Settings,
    LauncherAction.Tasks,
    LauncherAction.RecentApps,
    LauncherAction.NotificationsPanel,
    LauncherAction.LockScreen,
    LauncherAction.DoNothing,
)
