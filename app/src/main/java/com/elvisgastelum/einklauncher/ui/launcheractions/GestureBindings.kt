package com.elvisgastelum.einklauncher.ui.launcheractions

import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions

/** The global gestures wired to the actions saved in [settings], run through [runner]. */
fun launcherGestureActions(settings: LauncherSettings, runner: LauncherActionRunner): LauncherGestureActions =
    LauncherGestureActions(
        onSwipeLeftToRight = { runner.run(settings.action(ActionBinding.SWIPE_LEFT_TO_RIGHT)) },
        onSwipeRightToLeft = { runner.run(settings.action(ActionBinding.SWIPE_RIGHT_TO_LEFT)) },
        onDoubleTap = { runner.run(settings.action(ActionBinding.DOUBLE_TAP)) },
    )

/** Gestures during first-time setup: double tap refreshes the screen, swipes do nothing. */
fun firstRunGestureActions(runner: LauncherActionRunner): LauncherGestureActions =
    LauncherGestureActions(
        onDoubleTap = { runner.run(LauncherAction.RefreshScreen) },
    )
