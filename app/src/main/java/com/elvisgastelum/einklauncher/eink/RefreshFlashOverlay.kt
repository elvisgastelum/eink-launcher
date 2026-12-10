package com.elvisgastelum.einklauncher.eink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay

/** Timing and colours of the full-refresh flash. */
object RefreshFlash {
    const val FRAME_MILLIS = 120L

    /**
     * A full-screen black frame, then the theme [background], so the sequence always ends on the
     * theme background (in dark theme both frames are black, still a full redraw).
     */
    fun frames(background: Color): List<Color> = listOf(Color.Black, background)
}

/**
 * Plays the flash frames over the content each time [flashRequest] changes while the overlay is
 * composed (pass `RefreshController.flashRequests`). A request already present when the overlay
 * enters composition is not replayed, so re-entering a screen never flashes. Place it on top of
 * the screen content in a Box. The caller passes `EInkTheme.colors.background` as [background];
 * it is deliberately not defaulted from the theme here. [onFrame] reports each drawn frame colour,
 * and null once the flash is over.
 */
@Composable
fun RefreshFlashOverlay(
    flashRequest: Long,
    background: Color,
    modifier: Modifier = Modifier,
    frameMillis: Long = RefreshFlash.FRAME_MILLIS,
    onFrame: (Color?) -> Unit = {},
) {
    var frame by remember { mutableStateOf<Color?>(null) }
    // Keyed on the request only: a theme change must not replay an earlier flash.
    val currentBackground by rememberUpdatedState(background)
    val currentOnFrame by rememberUpdatedState(onFrame)
    val requestAtEntry = remember { flashRequest }
    LaunchedEffect(flashRequest) {
        if (flashRequest == requestAtEntry) return@LaunchedEffect
        for (color in RefreshFlash.frames(currentBackground)) {
            frame = color
            currentOnFrame(color)
            delay(frameMillis)
        }
        frame = null
        currentOnFrame(null)
    }
    frame?.let { Box(modifier.fillMaxSize().background(it)) }
}
