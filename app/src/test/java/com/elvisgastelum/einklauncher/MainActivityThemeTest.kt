package com.elvisgastelum.einklauncher

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.ui.theme.EInkColors
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import com.elvisgastelum.einklauncher.ui.theme.EInkTypography
import com.elvisgastelum.einklauncher.ui.theme.einkColors
import com.elvisgastelum.einklauncher.ui.theme.einkTypography
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MainActivityThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private var colors: EInkColors? = null
    private var typography: EInkTypography? = null

    private fun captureTheme(settings: () -> LauncherSettings?) {
        compose.setContent {
            SavedEInkTheme(settings()) {
                colors = EInkTheme.colors
                typography = EInkTheme.typography
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun savedSettingsReachEInkTheme() {
        val saved = LauncherSettings(
            theme = ThemeMode.DARK,
            typeface = LauncherTypeface.ATKINSON_HYPERLEGIBLE,
            textSize = TextSize.XL,
        )
        captureTheme { saved }
        assertEquals(einkColors(ThemeMode.DARK), colors)
        assertEquals(einkTypography(LauncherTypeface.ATKINSON_HYPERLEGIBLE, TextSize.XL), typography)
    }

    @Test
    fun defaultsBeforeSettingsLoad() {
        captureTheme { null }
        assertEquals(einkColors(ThemeMode.LIGHT), colors)
        assertEquals(einkTypography(LauncherTypeface.INTER, TextSize.M), typography)
    }

    @Test
    fun changesApplyWithoutRestart() {
        var settings by mutableStateOf<LauncherSettings?>(LauncherSettings())
        captureTheme { settings }
        assertEquals(einkColors(ThemeMode.LIGHT), colors)

        compose.runOnIdle {
            settings = LauncherSettings(
                theme = ThemeMode.DARK,
                typeface = LauncherTypeface.PUBLIC_SANS,
                textSize = TextSize.L,
            )
        }
        compose.waitForIdle()

        assertEquals(einkColors(ThemeMode.DARK), colors)
        assertEquals(einkTypography(LauncherTypeface.PUBLIC_SANS, TextSize.L), typography)
    }
}

/** Drives the real [MainActivity] against the process-wide settings store. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MainActivityThemeTestActivity {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun systemBarStyleFollowsTheTheme() {
        val repository = ApplicationProvider.getApplicationContext<EinkLauncherApplication>()
            .container.settingsRepository
        runBlocking { repository.setTheme(ThemeMode.DARK) }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var bars: WindowInsetsControllerCompat
                lateinit var decor: View
                scenario.onActivity {
                    decor = it.window.decorView
                    bars = WindowInsetsControllerCompat(it.window, decor)
                }
                compose.waitUntil(5_000) { !bars.isAppearanceLightStatusBars }
                assertEquals(false, bars.isAppearanceLightStatusBars)
                assertEquals(false, bars.isAppearanceLightNavigationBars)
                // Only proves the frame is released once settings have loaded (draw not cancelled);
                // it does not prove the hold itself.
                assertFalse(decor.viewTreeObserver.dispatchOnPreDraw())

                runBlocking { repository.setTheme(ThemeMode.LIGHT) }
                compose.waitUntil(5_000) { bars.isAppearanceLightStatusBars && bars.isAppearanceLightNavigationBars }
                assertEquals(true, bars.isAppearanceLightStatusBars)
                assertEquals(true, bars.isAppearanceLightNavigationBars)
            }
        } finally {
            runBlocking { repository.setTheme(ThemeMode.LIGHT) }
        }
    }
}
