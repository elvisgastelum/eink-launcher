package com.elvisgastelum.einklauncher.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.ui.components.IconAction
import com.elvisgastelum.einklauncher.ui.launcheractions.LocalLauncherActionRunner

const val HOME_ACTION_BUTTON_TAG = "home_action_button"

/**
 * The bottom-right icon action of home: a plain grid-of-dots icon with a spoken description and no circle. It always
 * opens the app list through [LocalLauncherActionRunner]; no saved setting changes or hides it.
 */
@Composable
fun HomeActionButton(modifier: Modifier = Modifier) {
    val runner = LocalLauncherActionRunner.current
    IconAction(
        contentDescription = "Home button: App list",
        onClick = { runner.run(LauncherAction.AppList) },
        modifier = modifier.testTag(HOME_ACTION_BUTTON_TAG),
    ) {
        AppListIcon()
    }
}

/** The app list mark: a 3 by 3 grid of filled dots, about 22 dp, drawn in the content color. */
@Composable
private fun BoxScope.AppListIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.align(Alignment.Center).size(22.dp)) {
        val cell = size.width / 3f
        for (row in 0..2) for (column in 0..2) {
            drawCircle(color, radius = cell * 0.36f, center = Offset(cell * (column + 0.5f), cell * (row + 0.5f)))
        }
    }
}
