package com.elvisgastelum.einklauncher.ui.settings.sections

import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import kotlinx.coroutines.launch

/** App row layout for home and the app list: Left (default) or Centered, in [AppRowLayout.entries] order. */
val layoutSection = SettingsSection(
    id = "layout",
    header = "Home",
    rows = {
        listOf(
            choiceRow("Layout", settings.appRowLayout, { it.display() }) { scope.launch { repository.setAppRowLayout(it) } },
        )
    },
)

private fun AppRowLayout.display() = when (this) {
    AppRowLayout.LEFT -> "Left"
    AppRowLayout.CENTERED -> "Centered"
}
