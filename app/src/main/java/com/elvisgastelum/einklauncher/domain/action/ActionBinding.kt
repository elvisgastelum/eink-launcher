package com.elvisgastelum.einklauncher.domain.action

/**
 * Each configurable trigger and the [default] action it runs. [storageId] is persisted, so it
 * must never change.
 */
enum class ActionBinding(val storageId: String, val default: LauncherAction) {
    DOUBLE_TAP("double_tap", LauncherAction.RefreshScreen),
    SWIPE_RIGHT_TO_LEFT("swipe_right_to_left", LauncherAction.AppList),
    SWIPE_LEFT_TO_RIGHT("swipe_left_to_right", LauncherAction.Search),
    HOME_BUTTON("home_button", LauncherAction.AppList);

    /** Decodes a persisted action id, falling back to [default]. */
    fun decode(storageId: String?): LauncherAction = LauncherAction.decode(storageId, default)
}
