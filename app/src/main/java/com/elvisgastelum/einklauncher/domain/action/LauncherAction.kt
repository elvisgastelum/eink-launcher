package com.elvisgastelum.einklauncher.domain.action

/** One of the actions the launcher's fixed gestures and home button run. Nothing stores these. */
sealed interface LauncherAction {
    data object RefreshScreen : LauncherAction

    data object AppList : LauncherAction

    data object Settings : LauncherAction

    data object Tasks : LauncherAction

    data object RecentApps : LauncherAction

    data object NotificationsPanel : LauncherAction

    data object LockScreen : LauncherAction
}
