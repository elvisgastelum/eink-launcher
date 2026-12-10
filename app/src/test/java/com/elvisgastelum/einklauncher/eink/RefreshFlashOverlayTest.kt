package com.elvisgastelum.einklauncher.eink

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.platform.testTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RefreshFlashOverlayTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun framesAreBlackThenBackground() {
        assertEquals(listOf(Color.Black, Color.White), RefreshFlash.frames(Color.White))
    }

    @Test
    fun framesEndOnBackgroundEvenWhenDark() {
        val frames = RefreshFlash.frames(Color.Black)
        assertEquals(Color.Black, frames.first())
        assertEquals(Color.Black, frames.last())
    }

    @Test
    fun overlayPlaysBlackThenBackgroundAndClears() {
        val seen = mutableListOf<Color?>()
        val request = mutableLongStateOf(0L)
        compose.setContent {
            RefreshFlashOverlay(
                flashRequest = request.longValue,
                background = Color.White,
                modifier = Modifier.testTag("flash"),
                onFrame = { seen += it },
            )
        }
        compose.waitForIdle()
        compose.runOnIdle { request.longValue = 1L }
        repeat(10) {
            compose.mainClock.advanceTimeBy(100)
            compose.waitForIdle()
        }
        assertEquals(listOf(Color.Black, Color.White), seen.filterNotNull())
        assertEquals(Color.White, seen.filterNotNull().last())
        assertEquals(null, seen.last())
    }

    @Test
    fun noFlashWhenRequestIsZero() {
        val seen = mutableListOf<Color?>()
        compose.setContent {
            RefreshFlashOverlay(flashRequest = 0, background = Color.White, onFrame = { seen += it })
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(emptyList<Color>(), seen.filterNotNull())
    }

    @Test
    fun requestPresentAtEntryIsNotReplayed() {
        val seen = mutableListOf<Color?>()
        compose.setContent {
            RefreshFlashOverlay(flashRequest = 3, background = Color.White, onFrame = { seen += it })
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(emptyList<Color?>(), seen)
    }
}
