package com.elvisgastelum.einklauncher.ui.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.ZonedDateTime

/** What the clock shows: the current time and the system 12/24 hour setting at that moment. */
internal data class ClockReading(val time: ZonedDateTime, val systemIs24Hour: Boolean)

private fun clockFilter() = IntentFilter().apply {
    addAction(Intent.ACTION_TIME_TICK)
    addAction(Intent.ACTION_TIME_CHANGED) // also sent when the user toggles 24-hour time
    addAction(Intent.ACTION_TIMEZONE_CHANGED)
    addAction(Intent.ACTION_DATE_CHANGED)
    addAction(Intent.ACTION_LOCALE_CHANGED)
}

/**
 * Keeps a [ClockReading] fresh. The receiver is registered only between ON_START and ON_STOP, and
 * the reading is refreshed on every start so home is right when the user returns. No timers.
 */
@Composable
internal fun rememberClockReading(now: () -> ZonedDateTime): ClockReading {
    val appContext = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestNow by rememberUpdatedState(now)
    var reading by remember { mutableStateOf(read(appContext, now)) }

    DisposableEffect(appContext, lifecycleOwner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                reading = read(appContext, latestNow)
            }
        }
        var registered = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!registered) {
                        appContext.registerReceiver(receiver, clockFilter(), Context.RECEIVER_NOT_EXPORTED)
                        registered = true
                    }
                    reading = read(appContext, latestNow)
                }
                Lifecycle.Event.ON_STOP -> {
                    if (registered) {
                        appContext.unregisterReceiver(receiver)
                        registered = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (registered) appContext.unregisterReceiver(receiver)
        }
    }
    return reading
}

private fun read(context: Context, now: () -> ZonedDateTime) =
    ClockReading(now(), DateFormat.is24HourFormat(context))
