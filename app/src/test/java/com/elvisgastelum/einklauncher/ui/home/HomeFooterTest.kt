package com.elvisgastelum.einklauncher.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.data.settings.ThemeMode
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h640dp")
class HomeFooterTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show(note: String) {
        compose.setContent {
            EInkTheme(theme = ThemeMode.LIGHT, typeface = LauncherTypeface.INTER, textSize = TextSize.M) {
                HomeFooter(LauncherSettings(footerNote = note), Modifier.fillMaxWidth())
            }
        }
        compose.waitForIdle()
    }

    private fun absent() = compose.onAllNodesWithTag(HOME_FOOTER_TAG).fetchSemanticsNodes().isEmpty()

    @Test
    fun `an empty note renders nothing`() {
        show("")
        assertTrue(absent())
    }

    @Test
    fun `a whitespace only note renders nothing`() {
        show("   \n ")
        assertTrue(absent())
    }

    @Test
    fun `a note is shown`() {
        show("Stay inspired")
        compose.onNodeWithTag(HOME_FOOTER_TAG).assertTextEquals("Stay inspired")
    }

    @Test
    fun `a very long note stays on one line`() {
        show("Stay inspired")
        val single = compose.onNodeWithTag(HOME_FOOTER_TAG).getUnclippedBoundsInRoot().height
        compose.activityRule.scenario.recreate()
        show("Stay inspired and keep going ".repeat(30))
        val long = compose.onNodeWithTag(HOME_FOOTER_TAG).getUnclippedBoundsInRoot().height
        assertEquals(single, long)
    }
}
