package com.elvisgastelum.einklauncher.ui.home

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.domain.action.ActionBinding
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.launcheractions.LauncherActionRunner
import com.elvisgastelum.einklauncher.ui.launcheractions.LocalLauncherActionRunner
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp")
class HomeActionButtonTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ran = mutableListOf<LauncherAction>()

    private fun show(settings: LauncherSettings) {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = TextSize.M) {
                CompositionLocalProvider(LocalLauncherActionRunner provides LauncherActionRunner { ran += it }) {
                    HomeActionButton(settings)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bound(action: LauncherAction) =
        LauncherSettings(actionBindings = mapOf(ActionBinding.HOME_BUTTON to action))

    @Test
    fun `default settings show the button naming App list and a click runs it`() {
        show(LauncherSettings())
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: App list")
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).performClick()
        assertEquals(listOf<LauncherAction>(LauncherAction.AppList), ran)
    }

    @Test
    fun `another bound action is the one that runs and is named`() {
        show(bound(LauncherAction.Search))
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: Search")
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).performClick()
        assertEquals(listOf<LauncherAction>(LauncherAction.Search), ran)
    }

    @Test
    fun `an Open app target is described without a package name`() {
        show(bound(LauncherAction.OpenApp(com.elvisgastelum.einklauncher.domain.model.AppKey("com.example.app/.Main", 0))))
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: Open app")
    }

    @Test
    fun `an installed Open app target is named by its label`() {
        val info = PackageInfo().apply {
            packageName = "com.example.calendar"
            applicationInfo = ApplicationInfo().apply {
                packageName = "com.example.calendar"
                nonLocalizedLabel = "Calendar"
            }
        }
        shadowOf(compose.activity.packageManager).installPackage(info)
        show(bound(LauncherAction.OpenApp(AppKey("com.example.calendar/.Main", 0))))
        compose.onNodeWithTag(HOME_ACTION_BUTTON_TAG).assertContentDescriptionEquals("Home button: Open Calendar")
    }

    @Test
    fun `do nothing renders no button`() {
        show(bound(LauncherAction.DoNothing))
        assertTrue(compose.onAllNodesWithTag(HOME_ACTION_BUTTON_TAG).fetchSemanticsNodes().isEmpty())
    }
}
