package com.elvisgastelum.einklauncher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.settleUntil

/**
 * Shows [content] with the stored settings, and nothing until they are read, as the launcher's nav host does. With a
 * default shown first, the stored value would replace it in the middle of a test's first taps.
 */
@Composable
internal fun StoredSettings(repository: SettingsRepository, content: @Composable (LauncherSettings) -> Unit) {
    val settings by repository.settings.collectAsState(initial = null)
    settings?.let { content(it) }
}

/** Waits until settings show: the main list, which [StoredSettings] holds back until the settings are read. */
internal fun ComposeTestRule.settleUntilSettingsShow(settle: () -> Unit) =
    settleUntil("the settings main list shows", settle) {
        onAllNodes(hasTestTag(SETTINGS_SCREEN_TAG)).fetchSemanticsNodes().isNotEmpty()
    }

/**
 * Waits until the Favorites order or Hidden apps screen shows its list, or its empty line. Each reads its list itself
 * when it opens and shows neither before that.
 */
internal fun ComposeTestRule.settleUntilStoredListShows(settle: () -> Unit) {
    val loaded = hasText("Tap a favorite, then move it.") or
        hasText("No favorites yet.", substring = true) or
        (hasText("Unhide") and hasClickAction()) or
        hasText("No hidden apps.")
    settleUntil("the stored list shows", settle) { onAllNodes(loaded).fetchSemanticsNodes().isNotEmpty() }
}
