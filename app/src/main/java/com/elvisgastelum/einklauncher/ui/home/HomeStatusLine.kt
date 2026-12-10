package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings

/**
 * The status line under the home clock. Placeholder that renders nothing and takes no space; MVP-56 fills it
 * with the date, battery and notification bell. Any spacing it needs goes inside itself.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun HomeStatusLine(settings: LauncherSettings, modifier: Modifier = Modifier) {
}
