package com.elvisgastelum.einklauncher.eink

/**
 * Device-specific e-paper display hook. Called when a full refresh is due, so vendor SDKs can run
 * a GC16-style full waveform. Called on the caller's thread (usually the UI thread) outside any
 * lock; implementations must return quickly and post slow vendor work elsewhere.
 */
fun interface EpdHook {
    fun requestFullRefresh()
}

/** Default hook for devices without a vendor API: does nothing; the flash overlay alone clears ghosting. */
object NoOpEpdHook : EpdHook {
    override fun requestFullRefresh() = Unit
}
