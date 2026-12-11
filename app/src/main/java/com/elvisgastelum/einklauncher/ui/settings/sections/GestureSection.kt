package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.compose.runtime.Composable
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.ui.settings.actions.ActionBindingPicker
import com.elvisgastelum.einklauncher.ui.settings.actions.displayName

/** The gestures with a row here, in row order. */
private val gestureBindings = listOf(
    ActionBinding.DOUBLE_TAP,
    ActionBinding.SWIPE_LEFT_TO_RIGHT,
    ActionBinding.SWIPE_RIGHT_TO_LEFT,
)

/**
 * One row per gesture showing its current action; a tap opens the action picker for it. Long-press to
 * settings on home is fixed, so it is a grey note row that cannot be tapped, and HOME_BUTTON belongs to the home section.
 */
val gestureSection = SettingsSection(
    id = "gestures",
    header = "Gestures",
    rows = {
        gestureBindings.map<ActionBinding, SettingRow> { binding ->
            SettingRow.Item(binding.displayName(), settings.action(binding).displayName(apps)) {
                openSubPage(binding.storageId)
            }
        } + SettingRow.Note("Long-press \u00b7 Settings \u00b7 always")
    },
    subPages = gestureBindings.associate<ActionBinding, String, @Composable SettingsSubPageScope.() -> Unit> { binding ->
        binding.storageId to {
            ActionBindingPicker(binding, repository, settings, apps, onBack, modifier)
        }
    },
)
