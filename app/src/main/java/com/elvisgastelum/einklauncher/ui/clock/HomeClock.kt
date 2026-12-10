package com.elvisgastelum.einklauncher.ui.clock

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.settings.ClockFormat

/**
 * Stub, filled by MVP-20: the home clock and optional date. It must call [onMinuteChange] once
 * per minute tick it redraws; home forwards that to the refresh controller as CLOCK_MINUTE.
 * Draws nothing until then.
 */
@Composable
fun HomeClock(
    clockFormat: ClockFormat,
    showDate: Boolean,
    onMinuteChange: () -> Unit,
    modifier: Modifier = Modifier,
) = Unit
