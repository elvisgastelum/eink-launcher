package com.elvisgastelum.einklauncher.ui.settings.sections

/** Every section of the settings screen, in order: their headers make the main list, and each lists its rows on its header's sub-screen. */
val defaultSettingsSections: List<SettingsSection> = listOf(
    displaySection,
    layoutSection,
    homeSection,
    gestureSection,
    notificationSection,
    lanSection,
    moreSection,
)
