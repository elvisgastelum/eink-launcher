package com.elvisgastelum.einklauncher.ui.home

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.tasks.Task
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

/** Home's running timer line (MVP-129) at 360x640 dp: what it shows, when its minutes change, its tap and its place. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class HomeTimerLineTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val started = Instant.parse("2026-12-12T10:00:00Z")
    private var now = started
    private var opened = 0

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    private fun running(minutesAgo: Int) = Task(
        id = 1,
        text = "Write the hub copy",
        order = 1,
        startedAt = started.minusSeconds(minutesAgo * 60L),
    )

    private fun show(running: HomeRunningTimer?) {
        val settings = LauncherSettings(firstRunDone = true)
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = TextSize.M) {
                ProvideLauncherGestures(LauncherGestureActions()) {
                    HomeScreen(
                        favorites = emptyList(),
                        settings = settings,
                        onLaunch = {},
                        onLongPress = {},
                        onOpenSettings = {},
                        onClockMinute = {},
                        onPageFlip = {},
                        running = running,
                    )
                }
            }
        }
        settle()
    }

    private fun showRunning(minutesAgo: Int) {
        now = started
        show(HomeRunningTimer(running(minutesAgo), now = { now }, onOpen = { opened++ }))
    }

    private fun settle() {
        repeat(2) {
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
    }

    private fun tagExists(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun waitUntilShown(tag: String) {
        var guard = 0
        while (!tagExists(tag) && guard++ < 250) {
            Thread.sleep(20)
            settle()
        }
        assertTrue("missing: $tag", tagExists(tag))
    }

    /** The texts the line's merged node reads out: "▶", the task's text and its minutes. */
    private fun lineTexts(): List<String> =
        compose.onAllNodesWithTag(HOME_TIMER_LINE_TAG).fetchSemanticsNodes().firstOrNull()
            ?.config?.let { c -> if (SemanticsProperties.Text in c) c[SemanticsProperties.Text].map { it.text } else null }
            ?: emptyList()

    private fun lineHasText(text: String) = text in lineTexts()

    private fun waitUntilLineHas(text: String) {
        var guard = 0
        while (!lineHasText(text) && guard++ < 250) {
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idle()
            settle()
        }
        assertTrue("the line never showed: $text", lineHasText(text))
    }

    @Test
    fun `with no running task home has no timer line and keeps its status line`() {
        show(null)
        assertTrue(!tagExists(HOME_TIMER_LINE_TAG))
        compose.onNodeWithTag(HOME_STATUS_DATE_TAG).assertExists()
    }

    @Test
    fun `a running task shows the play sign, its text and its minutes in the line`() {
        showRunning(38)
        waitUntilShown(HOME_TIMER_LINE_TAG)
        waitUntilLineHas("38 min")
        assertTrue(lineHasText("▶"))
        assertTrue(lineHasText("Write the hub copy"))
    }

    @Test
    fun `the minutes change on the clock's minute tick and not before`() {
        showRunning(38)
        waitUntilLineHas("38 min")
        now = now.plusSeconds(60)
        settle()
        assertTrue(lineHasText("38 min"))
        assertTrue(!lineHasText("39 min"))
        ApplicationProvider.getApplicationContext<Context>().sendBroadcast(Intent(Intent.ACTION_TIME_TICK))
        waitUntilLineHas("39 min")
    }

    @Test
    fun `a tap on the line calls onOpen once`() {
        showRunning(38)
        waitUntilShown(HOME_TIMER_LINE_TAG)
        compose.onNodeWithTag(HOME_TIMER_LINE_TAG).performClick()
        settle()
        assertEquals(1, opened)
    }

    @Test
    fun `the line is at least 48 dp tall and sits below the status line`() {
        showRunning(38)
        waitUntilShown(HOME_TIMER_LINE_TAG)
        val line = compose.onNodeWithTag(HOME_TIMER_LINE_TAG).getBoundsInRoot()
        val status = compose.onNodeWithTag(HOME_STATUS_DATE_TAG).getBoundsInRoot()
        assertTrue("line is ${line.bottom - line.top} tall", line.bottom - line.top >= 48.dp)
        assertTrue("line top ${line.top} vs status bottom ${status.bottom}", line.top >= status.bottom)
    }

    @Test
    fun `72 minutes read 1 h 12 min`() {
        showRunning(72)
        waitUntilLineHas("1 h 12 min")
        compose.onNodeWithTag(HOME_TIMER_LINE_TAG).assertExists()
    }
}
