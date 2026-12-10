package com.elvisgastelum.einklauncher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.eink.RefreshEvent
import com.elvisgastelum.einklauncher.eink.RefreshFlashOverlay
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavHost
import com.elvisgastelum.einklauncher.ui.navigation.LauncherNavigator
import com.elvisgastelum.einklauncher.ui.navigation.isHomeIntent
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The screen is always white, so bar icons stay dark regardless of system dark mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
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
            // Defaults for now; applying the saved theme, typeface and text size is MVP-31.
            EInkTheme {
                Box(Modifier.fillMaxSize()) {
                    LauncherNavHost(
                        navigator = navigator,
                        settings = settings,
                        apps = apps,
                        favorites = favorites,
                        repository = repository,
                        // A failed launch leaves the launcher as it is; launch never throws.
                        onLaunch = { launcher.launch(this@MainActivity, it) },
                        onRefreshEvent = { refresh.onScreenChange(it) },
                    )
                    RefreshFlashOverlay(flashRequest = flashRequest, background = EInkTheme.colors.background)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home pressed while the launcher is already on top (singleTask): back to home.
        if (intent.isHomeIntent()) navigator.goHome()
    }
}
