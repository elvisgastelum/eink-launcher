package com.elvisgastelum.einklauncher.lan

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps the sharing service ([LanSharingService]) in step with sharing, so the server never runs without it. The screen
 * starts sharing on [controller] before it starts the service, so the controller is already busy when the service's
 * start command comes. From then on the keeper shows the notification (at once, then with the address once sharing
 * runs, and again whenever the address changes or the owner swipes it away) and keeps the phone awake. Once sharing
 * has ended, for whatever reason (Stop sharing anywhere, the idle stop, the Wi-Fi, a failed start), it lets the phone
 * sleep and ends the service, keeping the controller's stop reason. If the service goes away while sharing still runs,
 * sharing stops. Main thread only.
 */
class LanSharingKeeper(
    private val controller: LanSharingController,
    private val host: Host,
    private val scope: CoroutineScope,
) {
    /** What the keeper does with Android. */
    interface Host {
        /**
         * Shows the notification for [state] (with the address once it is Running) and keeps the service in the
         * foreground. Throws when Android refuses.
         */
        fun show(state: LanServerState)

        /** Keeps the phone's processor running while [on], so the server answers with the screen off. */
        fun keepAwake(on: Boolean)

        /** Removes the notification and ends the service. */
        fun end()
    }

    private var watch: Job? = null

    /** Android refused the notification once: sharing is stopping and nothing more is shown. */
    private var refused = false

    /** Whether sharing is still starting or running under this keeper: from [keep] until it ends. */
    val keeping: Boolean get() = watch?.isActive == true

    /** A start command: shows the notification at once and, unless already keeping, keeps sharing until it ends. */
    fun keep() {
        if (!keeping) refused = false
        // First, whatever happens next: Android expects the foreground notification soon after the service starts.
        show(controller.serverState.value)
        if (keeping) return
        host.keepAwake(true)
        watch = scope.launch {
            combine(controller.serverState, controller.busy) { state, busy -> state to busy }.first { (state, busy) ->
                if (state is LanServerState.Running) show(state)
                state !is LanServerState.Running && !busy
            }
            end()
        }
    }

    /** The notification's Stop sharing: stops sharing as the owner asked; the keeper then ends the service. */
    fun stop() {
        if (keeping) controller.stop()
    }

    /** Shows the notification again, as after the owner swiped it away, while sharing runs. */
    fun reshow() {
        if (keeping) show(controller.serverState.value)
    }

    /** The service is going away. While sharing still runs, it stops: it never runs without the service. */
    fun destroyed() {
        if (!keeping) return
        watch?.cancel()
        watch = null
        host.keepAwake(false)
        controller.stopBecause(LanStopReason.ServerError)
    }

    private fun show(state: LanServerState) {
        if (refused) return
        try {
            host.show(state)
        } catch (e: RuntimeException) {
            // Android refused the foreground service: sharing must not run without it.
            refused = true
            controller.stopBecause(LanStopReason.ServerError)
        }
    }

    private fun end() {
        watch = null
        host.keepAwake(false)
        host.end()
    }
}
