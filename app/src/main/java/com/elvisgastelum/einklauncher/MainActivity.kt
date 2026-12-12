package com.elvisgastelum.einklauncher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.eink.RefreshEvent
import com.elvisgastelum.einklauncher.eink.RefreshFlashOverlay
import com.elvisgastelum.einklauncher.lan.ACTION_OPEN_LAN_SHARING
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavHost
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import com.elvisgastelum.einklauncher.ui.navigation.isHomeIntent
import com.elvisgastelum.einklauncher.ui.permissions.LocalOptInServices
import com.elvisgastelum.einklauncher.ui.permissions.OptInServices
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Longest the first frame is held waiting for the saved settings before it is released anyway. */
private const val FIRST_FRAME_HOLD_MAX_MS = 1_000L

/**
 * [EInkTheme] driven by the saved [settings]. Until they load (`null`) it uses the defaults, so
 * the first frame is themed and a later change recomposes without restarting the activity.
 */
@Composable
internal fun SavedEInkTheme(settings: LauncherSettings?, content: @Composable () -> Unit) {
    EInkTheme(
        theme = settings?.theme ?: ThemeMode.DEFAULT,
        typeface = settings?.typeface ?: LauncherTypeface.DEFAULT,
        textSize = settings?.textSize ?: TextSize.DEFAULT,
        content = content,
    )
}

/** Transparent bars whose icons contrast with the [theme]: dark icons on light, light on dark. */
internal fun systemBarStyleFor(theme: ThemeMode): SystemBarStyle = when (theme) {
    ThemeMode.LIGHT -> SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    ThemeMode.DARK -> SystemBarStyle.dark(Color.TRANSPARENT)
}

/**
 * The launcher's single home activity: the theme (which also turns motion off), the navigation
 * host and the full-refresh flash layer on top of it.
 */
class MainActivity : ComponentActivity() {
    private val container: AppContainer get() = (application as EinkLauncherApplication).container

    private val navigator: LauncherNavigator by viewModels {
        viewModelFactory {
            initializer {
                val refresh = (this[APPLICATION_KEY] as EinkLauncherApplication).container.refreshController
                LauncherNavigator(
                    savedState = createSavedStateHandle(),
                    onScreenSwap = { refresh.onScreenChange(RefreshEvent.SCREEN_SWAP) },
                )
            }
        }
    }

    // Main thread only: set once the saved settings have been composed.
    private var settingsLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Start with the default theme's bar icons; the composition updates them to the saved theme.
        enableEdgeToEdge(
            statusBarStyle = systemBarStyleFor(ThemeMode.DEFAULT),
            navigationBarStyle = systemBarStyleFor(ThemeMode.DEFAULT),
        )
        val repository = container.settingsRepository
        val catalog = container.appCatalog
        val launcher = container.appLauncher
        val refresh = container.refreshController
        setContent {
            val settings by repository.settings.collectAsState<LauncherSettings, LauncherSettings?>(initial = null)
            val favorites by repository.favorites.collectAsState(initial = emptyList())
            val apps by catalog.apps.collectAsState()
            val flashRequest by refresh.flashRequests.collectAsState()
            LaunchedEffect(settings) { settings?.let(refresh::applySettings) }
            val theme = settings?.theme ?: ThemeMode.DEFAULT
            // Runs in the apply phase, before the frame that shows the new theme is drawn.
            DisposableEffect(theme) {
                val style = systemBarStyleFor(theme)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            if (settings != null) SideEffect { settingsLoaded = true }
            val optInServices = remember { OptInServices(container.notificationStatusSource, container.systemActions) }
            SavedEInkTheme(settings) {
                CompositionLocalProvider(LocalOptInServices provides optInServices) {
                    Box(Modifier.fillMaxSize()) {
                        LauncherNavHost(
                            navigator = navigator,
                            settings = settings,
                            apps = apps,
                            favorites = favorites,
                            repository = repository,
                            tasksRepository = container.tasksRepository,
                            // A failed launch leaves the launcher as it is; launch never throws.
                            onLaunch = { launcher.launch(this@MainActivity, it) },
                            onRefreshEvent = { refresh.onScreenChange(it) },
                            onFlash = refresh::requestFlash,
                        )
                        RefreshFlashOverlay(flashRequest = flashRequest, background = EInkTheme.colors.background)
                    }
                }
            }
        }
        // Holding the first frame keeps the starting window up until the saved theme is known, so a
        // dark-theme user never sees a light frame on e-ink. The hold is capped so a stalled read
        // can never keep the launcher off screen: after the cap the frame is released with the
        // default theme.
        val content = findViewById<View>(android.R.id.content)
        content.postDelayed({ settingsLoaded = true }, FIRST_FRAME_HOLD_MAX_MS)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!settingsLoaded) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        // Opened from the LAN sharing notification; not again when Android recreates the activity with the same intent.
        if (savedInstanceState == null && intent.opensLanSharing()) navigator.openLanSharing()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed while the launcher is already on top (singleTask): back to home.
        if (intent.isHomeIntent()) {
            navigator.goHome()
        } else if (intent.opensLanSharing()) {
            // The LAN sharing notification was tapped.
            navigator.openLanSharing()
        }
    }
}

/** Whether this intent is the LAN sharing notification's tap, which opens the LAN sharing screen. */
internal fun Intent.opensLanSharing(): Boolean = action == ACTION_OPEN_LAN_SHARING
