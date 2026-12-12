package com.elvisgastelum.einklauncher.ui.settings.sections

import com.elvisgastelum.einklauncher.data.settings.HapticFeedback
import kotlinx.coroutines.launch

/**
 * The owner's fixed gesture map, one line per gesture per screen family, in the map's order, then its two notes. Each
 * line names its screen family, so a line read on its own (after the list pages) still says where it applies.
 */
private val fixedGestureMap = listOf(
    "Home · Swipe up / down · Next / previous favorites page",
    "Home · Swipe right to left · App list",
    "Home · Swipe left to right · Tasks",
    "Home · Double tap · Refresh the screen",
    "Home · Long-press · Settings",
    "Home · Bottom-right button · App list",
    "App list · Swipe up / down · Pages (A-Z index on the side)",
    "App list · Swipe down on page 1 · Search, keyboard up",
    "App list · Swipe left to right · Home",
    "App list · Double tap · Refresh the screen",
    "App list · Long-press · Settings",
    "Tasks and Completed · Swipe up / down · Pages",
    "Tasks and Completed · Swipe right to left · Home",
    "Tasks and Completed · Double tap · Refresh the screen",
    "Tasks and Completed · Long-press · Settings",
    "Tasks and Completed · Swipe left to right · Back",
    "Tasks · Swipe down on page 1 · Add a task, keyboard up",
    "Settings, LAN, About and other pages · Swipe up / down · Pages",
    "Settings, LAN, About and other pages · Back · Android's Back",
    "Settings, LAN, About and other pages · Swipe left to right · Back",
    "Settings, LAN, About and other pages · Double tap · Refresh the screen",
    "Settings, LAN, About and other pages · Long-press · Settings",
    "Long-press means on empty space; favorites, apps and tasks keep their own menus.",
    "Long-press on a Settings page opens the Settings section list.",
)

/**
 * The one setting here, "Haptic feedback" (the tick each page change the user makes gives: Off, Light or Strong), then
 * the gestures, which are fixed, so this section only lists them: every map line is a grey note row that cannot be
 * tapped. The home section keeps its own "Home button · App list" line.
 */
val gestureSection = SettingsSection(
    id = "gestures",
    header = "Gestures",
    rows = {
        listOf(
            choiceRow("Haptic feedback", settings.hapticFeedback, { it.display() }) {
                scope.launch { repository.setHapticFeedback(it) }
            },
        ) + fixedGestureMap.map(SettingRow::Note)
    },
)

private fun HapticFeedback.display() = when (this) {
    HapticFeedback.OFF -> "Off"
    HapticFeedback.LIGHT -> "Light"
    HapticFeedback.STRONG -> "Strong"
}
