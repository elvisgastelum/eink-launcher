package com.elvisgastelum.einklauncher.ui.nomotion

import android.content.ComponentName
import android.content.Context
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InsetPaddingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var composeView: View? = null

    @Before
    fun edgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false)
    }

    private fun setScreen(padding: @Composable Modifier.() -> Modifier) {
        compose.setContent {
            composeView = LocalView.current
            Box(Modifier.fillMaxSize().padding()) {
                Box(Modifier.fillMaxSize().testTag("content"))
            }
        }
        compose.waitForIdle()
    }

    private fun dispatch(
        statusTop: Int = 0,
        navBottom: Int = 0,
        imeBottom: Int = 0,
    ) {
        val builder = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusTop, 0, 0))
            .setVisible(WindowInsetsCompat.Type.statusBars(), statusTop > 0)
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navBottom))
            .setVisible(WindowInsetsCompat.Type.navigationBars(), navBottom > 0)
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeBottom))
            .setVisible(WindowInsetsCompat.Type.ime(), imeBottom > 0)
        val insets = builder.build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(composeView!!, insets) }
        compose.waitForIdle()
    }

    /** Pixel distances of the content from the root's (top, bottom) edges. */
    private fun offsets(): Pair<Int, Int> {
        val density = compose.density
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val content = compose.onNodeWithTag("content").getUnclippedBoundsInRoot()
        val top = with(density) { (content.top - root.top).roundToPx() }
        val bottom = with(density) { (root.bottom - content.bottom).roundToPx() }
        return top to bottom
    }

    @Test
    fun imeFinalInsetPaddingPadsBottomByImeInset() {
        setScreen { imeFinalInsetPadding() }
        dispatch(imeBottom = 300)
        assertEquals(0 to 300, offsets())
    }

    @Test
    fun systemBarsAndImeFinalPaddingClearsBarsAndKeyboard() {
        setScreen { systemBarsAndImeFinalPadding() }
        dispatch(statusTop = 50, navBottom = 80)
        assertEquals(50 to 80, offsets())
        dispatch(statusTop = 50, navBottom = 80, imeBottom = 300)
        assertEquals(50 to 300, offsets())
    }

    @Test
    fun mainActivityUsesAdjustResize() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        assertEquals(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
            info.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST,
        )
    }
}
