package com.elvisgastelum.einklauncher.ui.firstrun

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.isSpecified
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.elvisgastelum.einklauncher.data.settings.AddFavoriteResult
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository.Companion.MAX_FAVORITES
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.ceil

/** Test tag of the first-run root. */
const val FIRST_RUN_SCREEN_TAG = "first_run_screen"

private const val STEP_HOME_ROLE = 0
private const val STEP_FAVORITES = 1

/** Outcome of the last home-role interaction; [NONE] shows the plain prompt. */
private const val HOME_NONE = 0
private const val HOME_DENIED = 1
private const val HOME_UNAVAILABLE = 2

/**
 * First run, shown instead of every other screen while `firstRunDone` is false. Two skippable steps:
 * ask for the default home role (falling back to the system home settings), then optionally pick up to
 * [MAX_FAVORITES] favorites. Favorites are written through [repository]; [apps] are the visible apps;
 * [onDone] marks first run done. Paged, no scrolling and no animations; every step has a way out.
 */
@Composable
fun FirstRunScreen(
    repository: SettingsRepository,
    apps: List<AppEntry>,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    homeRole: HomeRoleAccess = rememberHomeRoleAccess(),
) {
    var step by rememberSaveable { mutableIntStateOf(STEP_HOME_ROLE) }
    Column(
        modifier
            .fillMaxSize()
            .testTag(FIRST_RUN_SCREEN_TAG)
            .systemBarsAndImeFinalPadding()
            .padding(EInkTheme.spacing.M),
    ) {
        if (step == STEP_HOME_ROLE) {
            HomeRoleStep(homeRole = homeRole, onNext = { step = STEP_FAVORITES })
        } else {
            BackHandler { step = STEP_HOME_ROLE }
            FavoritesStep(repository = repository, apps = apps, onDone = onDone)
        }
    }
}

@Composable
private fun HomeRoleStep(homeRole: HomeRoleAccess, onNext: () -> Unit) {
    var outcome by rememberSaveable { mutableIntStateOf(HOME_NONE) }
    var held by remember { mutableStateOf(homeRole.isHeld()) }
    // The role can change while we are paused (system settings), so re-read it on every resume.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, homeRole) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) held = homeRole.isHeld()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        held = homeRole.isHeld()
        if (held) onNext() else outcome = HOME_DENIED
    }

    /** Launches [intent]; false when no activity handles it or the system refuses. */
    fun tryLaunch(intent: Intent): Boolean = try {
        launcher.launch(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    fun openHomeSettings() {
        if (!tryLaunch(Intent(Settings.ACTION_HOME_SETTINGS))) outcome = HOME_UNAVAILABLE
    }

    fun requestRole() {
        val intent = homeRole.requestIntent()
        if (intent == null || !tryLaunch(intent)) openHomeSettings()
    }

    Title("Set as default home")
    when {
        held -> AppRow(label = "Next", onClick = onNext)
        outcome == HOME_DENIED -> {
            AppRow(label = "Open home settings", onClick = { openHomeSettings() })
            AppRow(label = "Skip", onClick = onNext)
        }
        outcome == HOME_UNAVAILABLE -> AppRow(label = "Skip", onClick = onNext)
        else -> {
            AppRow(label = "Set as default home", onClick = { requestRole() })
            AppRow(label = "Skip", onClick = onNext)
        }
    }
    Status(
        when {
            held -> "This launcher is your default home."
            outcome == HOME_DENIED -> "Not set as default home."
            outcome == HOME_UNAVAILABLE -> "Could not open home settings. You can change it later in system settings."
            else -> "Make this launcher the screen you see on Home."
        },
    )
}

@Composable
private fun ColumnScope.FavoritesStep(repository: SettingsRepository, apps: List<AppEntry>, onDone: () -> Unit) {
    val selected by repository.favorites.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val toggleLock = remember { Mutex() }
    var limitHit by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var areaHeightPx by remember { mutableIntStateOf(0) }

    val titleStyle = EInkTheme.typography.title
    val density = LocalDensity.current
    val lineHeightPx = with(density) {
        if (titleStyle.lineHeight.isSpecified) titleStyle.lineHeight.toPx() else titleStyle.fontSize.toPx() * 1.25f
    }
    // Same height AppRow lays out: at least the touch target, else one text line plus vertical padding.
    val rowHeightPx = with(density) {
        maxOf(
            EInkTheme.sizes.MinTouchTarget.roundToPx(),
            ceil(lineHeightPx).toInt() + 2 * EInkTheme.spacing.S.roundToPx(),
        )
    }
    val rows = Paging.rowsPerPage(areaHeightPx, rowHeightPx)
    val pages = apps.chunked(rows)
    // An area shorter than one row (also the first, unmeasured frame) shows no rows and no paging,
    // rather than overflowing onto the controls or offering pages of nothing.
    val fitsRow = areaHeightPx >= rowHeightPx
    val pageCount = if (fitsRow) maxOf(1, pages.size) else 1
    val current = Paging.clampPage(page, pageCount)
    val visible = if (fitsRow) pages.getOrElse(current) { emptyList() } else emptyList()

    Title("Pick up to $MAX_FAVORITES favorites")
    // Exits first, so a squeezed Column never takes their height.
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (pageCount > 1) {
            if (current > 0) {
                AppRow(label = "Previous", onClick = { page = current - 1 }, modifier = Modifier.weight(1f))
            } else {
                DisabledRow("Previous", Modifier.weight(1f))
            }
            if (current < pageCount - 1) {
                AppRow(label = "Next", onClick = { page = current + 1 }, modifier = Modifier.weight(1f))
            } else {
                DisabledRow("Next", Modifier.weight(1f))
            }
        }
        AppRow(label = "Done", onClick = onDone, modifier = Modifier.weight(1f))
    }
    val countText = if (limitHit) "You can pick up to $MAX_FAVORITES favorites." else "${selected.size} of $MAX_FAVORITES selected"
    Status(if (pageCount > 1) "${Paging.indicatorText(current, pageCount)} \u00B7 $countText" else countText)

    Box(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { areaHeightPx = it.height },
    ) {
        if (apps.isEmpty()) {
            Status("No apps to pick.")
        } else {
            Column {
                visible.forEach { app ->
                    val isSelected = app.key in selected
                    AppRow(
                        label = if (isSelected) "\u2713 ${app.label}" else app.label,
                        onClick = {
                            scope.launch {
                                // The row may still show the state before an earlier tap's write, so
                                // serialize taps and toggle against the latest saved favorites.
                                toggleLock.withLock {
                                    if (app.key in repository.favorites.first()) {
                                        repository.removeFavorite(app.key)
                                        limitHit = false
                                    } else {
                                        limitHit = repository.addFavorite(app.key) == AddFavoriteResult.LIMIT_REACHED
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text = text, style = EInkTheme.typography.title, color = EInkTheme.colors.content)
}

@Composable
private fun Status(text: String) {
    Text(
        text = text,
        style = EInkTheme.typography.body,
        color = EInkTheme.colors.content,
        modifier = Modifier.padding(vertical = EInkTheme.spacing.S),
    )
}

/** An inert, non-clickable stand-in for a paging row that has nowhere to go. */
@Composable
private fun DisabledRow(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .padding(vertical = EInkTheme.spacing.S),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            style = EInkTheme.typography.title,
            color = EInkTheme.colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
