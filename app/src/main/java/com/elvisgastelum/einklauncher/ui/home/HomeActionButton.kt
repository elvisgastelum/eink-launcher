package com.elvisgastelum.einklauncher.ui.home

import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.ui.components.IconAction
import com.elvisgastelum.einklauncher.ui.launcheractions.LocalLauncherActionRunner
import com.elvisgastelum.einklauncher.ui.settings.actions.displayName

const val HOME_ACTION_BUTTON_TAG = "home_action_button"

/**
 * The bottom-right icon action of home: a plain icon with a spoken description and no circle. It runs the action
 * bound to the home button through [LocalLauncherActionRunner]: App list (the default) shows a grid of dots, Search a
 * magnifying glass, any other action a tap mark. With Do nothing it renders nothing and takes no space.
 */
@Composable
fun HomeActionButton(settings: LauncherSettings, modifier: Modifier = Modifier) {
    val action = settings.action(ActionBinding.HOME_BUTTON)
    if (action == LauncherAction.DoNothing) return

    val runner = LocalLauncherActionRunner.current
    val packageManager = LocalContext.current.packageManager
    // Home has no app list, so an Open app target is named by its installed label, or spoken generically
    // when that cannot be resolved, rather than as a package name.
    val name = remember(action) {
        if (action is LauncherAction.OpenApp) {
            val label = try {
                val pkg = ComponentName.unflattenFromString(action.app.flattenedComponent)?.packageName
                pkg?.let { packageManager.getApplicationLabel(packageManager.getApplicationInfo(it, 0)).toString() }
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (_: RuntimeException) {
                null
            }
            "Open ${label?.takeIf { it.isNotBlank() } ?: "app"}"
        } else {
            action.displayName(emptyList())
        }
    }
    IconAction(
        contentDescription = "Home button: $name",
        onClick = { runner.run(action) },
        modifier = modifier.testTag(HOME_ACTION_BUTTON_TAG),
    ) {
        when (action) {
            LauncherAction.AppList -> AppListIcon()
            LauncherAction.Search -> SearchIcon()
            else -> TapIcon()
        }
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

/**
 * The search mark: a magnifying glass, a lens ring with a handle to the bottom right, 22 dp like the dot grid, drawn in
 * the content color with the 2.5 dp stroke of the LAN sharing icon (the grid's dots have no stroke).
 */
@Composable
private fun BoxScope.SearchIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.align(Alignment.Center).size(22.dp)) {
        val w = size.width
        val stroke = 2.5.dp.toPx()
        val centre = Offset(w * 0.41f, w * 0.41f)
        val radius = w * 0.28f
        drawCircle(color, radius = radius, center = centre, style = Stroke(width = stroke))
        // The handle leaves the ring at 45 degrees, down and to the right.
        val edge = radius * 0.7071f
        drawLine(color, Offset(centre.x + edge, centre.y + edge), Offset(w * 0.87f, w * 0.87f), stroke, StrokeCap.Round)
    }
}

/** A small tap mark: a filled dot with two concentric arcs above it, about 22 dp, drawn in the content color. */
@Composable
private fun BoxScope.TapIcon() {
    val color = LocalContentColor.current
    Canvas(Modifier.align(Alignment.Center).size(22.dp)) {
        val w = size.width
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        val center = Offset(w / 2f, w * 0.68f)
        drawCircle(color, radius = w * 0.1f, center = center)
        listOf(0.26f, 0.44f).forEach { r ->
            val radius = w * r
            drawArc(
                color = color,
                startAngle = 210f,
                sweepAngle = 120f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = stroke,
            )
        }
    }
}
