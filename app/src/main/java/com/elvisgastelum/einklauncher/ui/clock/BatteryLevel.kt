package com.elvisgastelum.einklauncher.ui.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Battery percent from a battery intent, or null when the level or scale is unusable. */
internal fun batteryPercent(intent: Intent?): Int? {
    if (intent == null) return null
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    return level * 100 / scale
}

/**
 * The battery percent, or null while unknown. The receiver is registered only between ON_START and
 * ON_STOP; the sticky intent gives the first value at once. The state only changes when the percent
 * does, so a broadcast about voltage or temperature redraws nothing. No timers, no permission.
 */
@Composable
internal fun rememberBatteryPercent(): State<Int?> {
    val appContext = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    // A null receiver only reads the sticky intent, so the first frame already has the value.
    val percent = remember {
        mutableStateOf(batteryPercent(appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))))
    }

    DisposableEffect(appContext, lifecycleOwner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                percent.value = batteryPercent(intent)
            }
        }
        var registered = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!registered) {
                        val sticky = appContext.registerReceiver(
                            receiver,
                            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                            Context.RECEIVER_NOT_EXPORTED,
                        )
                        registered = true
                        percent.value = batteryPercent(sticky)
                    }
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
    return percent
}
