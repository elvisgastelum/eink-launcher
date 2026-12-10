package com.elvisgastelum.einklauncher.eink

import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Screen changes that count towards the next full refresh. */
enum class RefreshEvent {
    PAGE_FLIP,

    /** Home <-> list. */
    SCREEN_SWAP,
    CLOCK_MINUTE,
}

/**
 * Counts screen changes and signals a full refresh every [flashEveryN] of them: it calls the
 * [epdHook] and bumps [flashRequests], which the overlay keys on. Does nothing while disabled.
 * [requestFlash] asks for one on demand, enabled or not.
 */
class RefreshController(private val epdHook: EpdHook = NoOpEpdHook) {
    var enabled: Boolean = false
        private set
    var flashEveryN: Int = LauncherSettings.DEFAULT_FLASH_EVERY_N_FLIPS_LIGHT
        private set
    var changeCount: Int = 0
        private set

    private val _flashRequests = MutableStateFlow(0L)

    /** Incremented once per flash, automatic or requested via [requestFlash]; 0 means no flash yet. */
    val flashRequests: StateFlow<Long> = _flashRequests

    /** Disabling resets the pending change count. */
    @Synchronized
    fun configure(enabled: Boolean, flashEveryN: Int) {
        require(flashEveryN >= 1) { "flashEveryN must be >= 1" }
        this.enabled = enabled
        this.flashEveryN = flashEveryN
        if (!enabled) changeCount = 0
    }

    fun applySettings(settings: LauncherSettings) =
        configure(settings.refreshFlash, settings.flashEveryNFlips)

    /** Returns true when this change made a full refresh due. The hook runs outside the lock. */
    fun onScreenChange(event: RefreshEvent): Boolean {
        if (!countChange()) return false
        epdHook.requestFullRefresh()
        return true
    }

    /**
     * Requests one full refresh now, whether or not the automatic flash is enabled. Leaves
     * [changeCount] untouched. The hook runs outside the lock.
     */
    fun requestFlash() {
        bumpFlashRequests()
        epdHook.requestFullRefresh()
    }

    @Synchronized
    private fun bumpFlashRequests() {
        _flashRequests.value++
    }

    @Synchronized
    private fun countChange(): Boolean {
        if (!enabled) return false
        changeCount++
        if (changeCount < flashEveryN) return false
        changeCount = 0
        _flashRequests.value++
        return true
    }
}
