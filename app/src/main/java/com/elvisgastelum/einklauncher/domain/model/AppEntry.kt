package com.elvisgastelum.einklauncher.domain.model

/** One launchable activity in one profile, as the app list shows it. */
data class AppEntry(
    val key: AppKey,
    /** The user's custom label when one is set, otherwise the app's own label. */
    val label: String,
    /** True for apps that ship with the system image (including updated system apps). */
    val isSystemApp: Boolean,
    /** The user hid this app; it stays in the catalog so settings can list and unhide it. */
    val isHidden: Boolean,
)
