package com.elvisgastelum.einklauncher.ui.settings.actions

import com.elvisgastelum.einklauncher.accessibility.GlobalAction
import com.elvisgastelum.einklauncher.accessibility.SystemActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A system-actions fake whose service is on or off and that records what it performed. */
internal class FakeSystemActions(enabled: Boolean) : SystemActions {
    override val isEnabled: StateFlow<Boolean> = MutableStateFlow(enabled)
    val performed = mutableListOf<GlobalAction>()

    override fun perform(action: GlobalAction): Boolean {
        performed += action
        return true
    }
}
