package com.elvisgastelum.einklauncher.ui.launcheractions

import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions

/**
 * The owner's fixed gestures, run through [runner]: home's left-to-right swipe opens Tasks and its right-to-left swipe
 * the app list, a double tap refreshes the screen and a long-press on empty space opens Settings. Saved gesture
 * bindings are not read; they stay in storage untouched.
 */
fun launcherGestureActions(runner: LauncherActionRunner): LauncherGestureActions =
    LauncherGestureActions(
        onOpenTasks = { runner.run(LauncherAction.Tasks) },
        onOpenAppList = { runner.run(LauncherAction.AppList) },
        onDoubleTap = { runner.run(LauncherAction.RefreshScreen) },
        onOpenSettings = { runner.run(LauncherAction.Settings) },
    )

/**
 * Gestures during first-time setup: double tap refreshes the screen; sideways swipes and long-press do nothing (Back
 * swipes too: setup's own Back steps stay on its Back button and the system Back).
 */
fun firstRunGestureActions(runner: LauncherActionRunner): LauncherGestureActions =
    LauncherGestureActions(
        onDoubleTap = { runner.run(LauncherAction.RefreshScreen) },
        onBack = {},
    )

/**
 * These settings with every saved gesture binding ignored, so each binding reads its fixed default (the home button
 * opens the app list). Only what screens are shown changes: the saved bindings stay in storage untouched.
 */
fun LauncherSettings.withFixedGestures(): LauncherSettings =
    copy(actionBindings = LauncherSettings.DEFAULT_ACTION_BINDINGS)
