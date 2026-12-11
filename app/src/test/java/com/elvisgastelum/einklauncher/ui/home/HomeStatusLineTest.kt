package com.elvisgastelum.einklauncher.ui.home

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.accessibility.AccessibilitySystemActions
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.notifications.NotificationApp
import com.elvisgastelum.einklauncher.notifications.NotificationStatus
import com.elvisgastelum.einklauncher.notifications.NotificationStatusSource
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import com.elvisgastelum.einklauncher.ui.permissions.OptInServices
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val LINE_TAG = "status_line"

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp")
class HomeStatusLineTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class FakeSource(initial: NotificationStatus) : NotificationStatusSource {
        override val status = MutableStateFlow(initial)
        val flow: MutableStateFlow<NotificationStatus> get() = status
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val now = ZonedDateTime.of(2026, 4, 12, 9, 30, 0, 0, ZoneId.of("UTC"))
    private val source = FakeSource(NotificationStatus.Unavailable)

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
        context.sendStickyBroadcast(battery(100))
    }

    private fun battery(level: Int) = Intent(Intent.ACTION_BATTERY_CHANGED)
        .putExtra(BatteryManager.EXTRA_LEVEL, level)
        .putExtra(BatteryManager.EXTRA_SCALE, 100)

    private fun available(vararg counts: Pair<String, Int>) =
        NotificationStatus.Available(counts.sumOf { it.second }, counts.map { NotificationApp(it.first, 0L) }.toSet())

    private fun show(settings: LauncherSettings = LauncherSettings()) {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, textSize = settings.textSize) {
                CompositionLocalProvider(
                    LocalOptInServices provides OptInServices(source, AccessibilitySystemActions()),
                ) {
                    HomeStatusLine(settings, modifier = Modifier.testTag(LINE_TAG), now = { now })
                }
            }
        }
        compose.waitForIdle()
    }

    private fun send(intent: Intent) {
        context.sendBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun text(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode()
        .config[SemanticsProperties.Text].joinToString("")

    @Test
    fun dateIsShownWhenOn() {
        show(LauncherSettings(showDate = true))
        assertTrue(text(HOME_STATUS_DATE_TAG), text(HOME_STATUS_DATE_TAG).contains("Sun, Apr 12"))
    }

    @Test
    fun dateIsHiddenWhenOff() {
        show(LauncherSettings(showDate = false))
        compose.onNodeWithTag(HOME_STATUS_DATE_TAG).assertDoesNotExist()
        compose.onNodeWithTag(HOME_STATUS_BATTERY_TAG).assertTextEquals("100%")
    }

    @Test
    fun batteryShowsAndUpdates() {
        show(LauncherSettings(showDate = true))
        assertTrue(text(HOME_STATUS_BATTERY_TAG).contains("100%"))
        send(battery(64))
        assertTrue(text(HOME_STATUS_BATTERY_TAG).contains("64%"))
    }

    @Test
    fun bellSpeaksTheTotal() {
        source.flow.value = available("a" to 2, "b" to 1)
        show()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertContentDescriptionEquals("3 notifications")
        source.flow.value = available("a" to 1)
        compose.waitForIdle()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertContentDescriptionEquals("1 notification")
    }

    @Test
    fun noBellAtZero() {
        source.flow.value = NotificationStatus.Available(0, emptySet())
        show()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
    }

    @Test
    fun noBellWhenUnavailable() {
        show()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
    }

    @Test
    fun noBellWhenTheCountIsOff() {
        source.flow.value = available("a" to 3)
        show(LauncherSettings(showNotificationCount = false))
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
    }

    @Test
    fun bellDisappearsWhenTheListenerUnbinds() {
        source.flow.value = available("a" to 3)
        show()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertExists()
        source.flow.value = NotificationStatus.Unavailable
        compose.waitForIdle()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertDoesNotExist()
    }

    @Test
    fun changingOnlyTheAppSetKeepsTheLine() {
        source.flow.value = available("a" to 2, "b" to 1)
        var reads = 0
        var seen = -1
        compose.setContent {
            CompositionLocalProvider(
                LocalOptInServices provides OptInServices(source, AccessibilitySystemActions()),
            ) {
                val total = rememberNotificationTotal().value
                SideEffect {
                    reads++
                    seen = total
                }
            }
        }
        compose.waitForIdle()
        assertEquals(3, seen)
        val before = reads

        source.flow.value = available("c" to 3)
        compose.waitForIdle()
        assertEquals(before, reads)

        source.flow.value = available("c" to 4)
        compose.waitForIdle()
        assertEquals(4, seen)
        assertTrue(reads > before)
    }

    @Test
    fun theBellDoesNotChangeTheLineHeight() {
        val settings = LauncherSettings(showDate = true, textSize = TextSize.XL)
        show(settings)
        val without = compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().size.height
        assertTrue(without > 0)
        source.flow.value = available("a" to 12)
        compose.waitForIdle()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertExists()
        assertEquals(without, compose.onNodeWithTag(LINE_TAG).fetchSemanticsNode().size.height)
    }

    @Test
    fun separatorsStayOutOfTheSpokenText() {
        source.flow.value = available("a" to 2)
        show(LauncherSettings(showDate = true))
        compose.onNodeWithTag(HOME_STATUS_BATTERY_TAG).assertTextEquals("100%")
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertContentDescriptionEquals("2 notifications")
    }

    @Test
    fun homeRedrawsDoNotCountTowardsRefresh() {
        var minutes = 0
        var flips = 0
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalOptInServices provides OptInServices(source, AccessibilitySystemActions()),
                ) {
                    ProvideLauncherGestures(LauncherGestureActions()) {
                        HomeScreen(
                            favorites = emptyList(),
                            settings = LauncherSettings(firstRunDone = true),
                            onLaunch = {},
                            onLongPress = {},
                            onOpenSettings = {},
                            onClockMinute = { minutes++ },
                            onPageFlip = { flips++ },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        send(battery(80))
        send(battery(79))
        source.flow.value = available("a" to 2)
        compose.waitForIdle()
        source.flow.value = available("b" to 5)
        compose.waitForIdle()
        compose.onNodeWithTag(HOME_STATUS_NOTIFICATIONS_TAG).assertContentDescriptionEquals("5 notifications")
        assertEquals(0, minutes)
        assertEquals(0, flips)
    }
}
