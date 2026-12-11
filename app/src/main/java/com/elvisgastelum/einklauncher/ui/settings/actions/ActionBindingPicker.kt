package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.ui.launcheractions.LocalLauncherActionRunner
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import kotlinx.coroutines.launch

/**
 * The reusable unit that picks the action of one [binding] (the home button reuses it): the action
 * picker titled with the binding's name, the choice saved in [repository], then back through [onBack].
 * An action that needs the accessibility service is saved too; while the service is off the shared
 * [LocalLauncherActionRunner] runs it, and that opens the explanation page with its button to the
 * Android setting, which needs no navigator wiring in the settings sub-page. Whether the service is on is
 * read once the save has finished, so the answer is current; with it on, or for any other action, nothing
 * is asked and the picker returns. Picks are ignored while a save is in flight.
 */
@Composable
fun ActionBindingPicker(
    binding: ActionBinding,
    repository: SettingsRepository,
    settings: LauncherSettings,
    apps: List<AppEntry>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val runner = LocalLauncherActionRunner.current
    val systemActions = LocalOptInServices.current.systemActions
    var saving by remember { mutableStateOf(false) }
    ActionPickerScreen(
        title = binding.displayName(),
        current = settings.action(binding),
        apps = apps,
        onPick = { action ->
            if (!saving) {
                saving = true
                scope.launch {
                    try {
                        repository.setAction(binding, action)
                        if (action.requiredService != null && !systemActions.isEnabled.value) runner.run(action) else onBack()
                    } finally {
                        saving = false
                    }
                }
            }
        },
        onBack = onBack,
        modifier = modifier,
    )
}
