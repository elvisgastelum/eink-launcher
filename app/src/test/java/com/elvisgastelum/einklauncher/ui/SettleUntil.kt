package com.elvisgastelum.einklauncher.ui

import androidx.compose.ui.test.junit4.ComposeTestRule

/** How long a test waits for a saved value to reach the screen before it fails. */
private const val SETTLE_TIMEOUT_MILLIS = 5_000L

/**
 * Runs [settle] until [reached] holds, then once more so the layout converges; fails, naming [state], after 5 s.
 *
 * For tests that turn the clock by hand over a real repository. A saved value comes back on a DataStore thread, and the
 * composition takes it up on that thread, not on the test's: neither `waitForIdle` nor a fixed number of frames waits
 * for it. So a test waits here for the state it is about to assert, or that its next tap or swipe needs.
 */
internal fun ComposeTestRule.settleUntil(state: String, settle: () -> Unit, reached: () -> Boolean) {
    waitUntil(conditionDescription = state, timeoutMillis = SETTLE_TIMEOUT_MILLIS) {
        reached() || run {
            settle()
            reached()
        }
    }
    settle()
}
