package com.elvisgastelum.einklauncher.ui.clock

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BatteryLevelTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var recompositions = 0

    private fun battery(level: Int, scale: Int = 100, extra: Int = 0) = Intent(Intent.ACTION_BATTERY_CHANGED)
        .putExtra(BatteryManager.EXTRA_LEVEL, level)
        .putExtra(BatteryManager.EXTRA_SCALE, scale)
        .putExtra(BatteryManager.EXTRA_VOLTAGE, extra)

    private fun send(intent: Intent) {
        context.sendBroadcast(intent)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun show() {
        compose.setContent {
            val percent by rememberBatteryPercent()
            SideEffect { recompositions++ }
            Text(percent?.let { "$it%" } ?: "none", Modifier.testTag("battery"))
        }
        compose.waitForIdle()
    }

    private fun receivers() = shadowOf(RuntimeEnvironment.getApplication()).registeredReceivers
        .count { it.intentFilter.hasAction(Intent.ACTION_BATTERY_CHANGED) }

    @Test
    fun firstValueComesFromTheStickyIntent() {
        context.sendStickyBroadcast(battery(73))
        show()
        compose.onNodeWithTag("battery").assertTextEquals("73%")
    }

    @Test
    fun valueIsPresentOnTheFirstComposition() {
        context.sendStickyBroadcast(battery(61))
        var first: Int? = null
        var recorded = false
        compose.setContent {
            val percent by rememberBatteryPercent()
            if (!recorded) {
                first = percent
                recorded = true
            }
        }
        compose.waitForIdle()
        assertEquals(61, first)
    }

    @Test
    fun scalesLevelToPercent() {
        context.sendStickyBroadcast(battery(25, scale = 50))
        show()
        compose.onNodeWithTag("battery").assertTextEquals("50%")
    }

    @Test
    fun updatesOnANewPercent() {
        context.sendStickyBroadcast(battery(73))
        show()
        send(battery(72))
        compose.onNodeWithTag("battery").assertTextEquals("72%")
    }

    @Test
    fun samePercentDoesNotRecompose() {
        context.sendStickyBroadcast(battery(73))
        show()
        val before = recompositions
        send(battery(73, extra = 4100))
        send(battery(73, extra = 4000))
        assertEquals(before, recompositions)
        compose.onNodeWithTag("battery").assertTextEquals("73%")
    }

    @Test
    fun unusableValuesGiveNull() {
        assertNull(batteryPercent(null))
        assertNull(batteryPercent(battery(-1)))
        assertNull(batteryPercent(battery(50, scale = 0)))
        assertEquals(50, batteryPercent(battery(50)))
    }

    @Test
    fun receiverIsRegisteredOnlyWhileStarted() {
        show()
        assertEquals(1, receivers())
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.waitForIdle()
        assertEquals(0, receivers())
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(1, receivers())
    }
}
