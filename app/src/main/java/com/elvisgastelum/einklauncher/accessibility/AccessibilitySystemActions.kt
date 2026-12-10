package com.elvisgastelum.einklauncher.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Stub [SystemActions]: never enabled and every action fails. MVP-48 fills it. */
class AccessibilitySystemActions : SystemActions {
    override val isEnabled: StateFlow<Boolean> = MutableStateFlow(false)

    override fun perform(action: GlobalAction): Boolean = false
}
