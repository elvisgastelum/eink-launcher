package com.elvisgastelum.einklauncher.eink

/** Groups the e-ink layer: [RefreshController], [EpdHook] and [RefreshFlashOverlay]. */
class EinkModule {
    /** The single refresh controller; no vendor EPD hook is wired yet. */
    val refreshController: RefreshController by lazy { RefreshController(epdHook = NoOpEpdHook) }
}
