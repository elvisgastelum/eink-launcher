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
        navLeft: Int = 0,
        navRight: Int = 0,
        navBottom: Int = 0,
        cutoutLeft: Int = 0,
        cutoutRight: Int = 0,
        gestureBottom: Int = 0,
        gestureSides: Int = 0,
        imeBottom: Int = 0,
    ) {
        val builder = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusTop, 0, 0))
            .setVisible(WindowInsetsCompat.Type.statusBars(), statusTop > 0)
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(navLeft, 0, navRight, navBottom))
            .setVisible(WindowInsetsCompat.Type.navigationBars(), navLeft + navRight + navBottom > 0)
            .setInsets(WindowInsetsCompat.Type.mandatorySystemGestures(), Insets.of(0, 0, 0, gestureBottom))
            .setInsets(
                WindowInsetsCompat.Type.systemGestures(),
                Insets.of(gestureSides, statusTop, gestureSides, gestureBottom),
            )
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeBottom))
            .setVisible(WindowInsetsCompat.Type.ime(), imeBottom > 0)
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(cutoutLeft, 0, cutoutRight, 0))
        val insets = builder.build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(composeView!!, insets) }
        compose.waitForIdle()
    }

    /** Pixel distances of the content from the root's (left, top, right, bottom) edges. */
    private fun offsets(): List<Int> {
        val density = compose.density
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val content = compose.onNodeWithTag("content").getUnclippedBoundsInRoot()
        return with(density) {
            listOf(
                (content.left - root.left).roundToPx(),
                (content.top - root.top).roundToPx(),
                (root.right - content.right).roundToPx(),
                (root.bottom - content.bottom).roundToPx(),
            )
        }
    }

    @Test
    fun imeFinalInsetPaddingPadsBottomByImeInset() {
        setScreen { imeFinalInsetPadding() }
        dispatch(imeBottom = 300)
        assertEquals(listOf(0, 0, 0, 300), offsets())
    }

    @Test
    fun safeAreaPaddingClearsStatusBarAndGestureStripButNotSideGestureZones() {
        setScreen { safeAreaAndImeFinalPadding() }
        dispatch(statusTop = 60, gestureBottom = 55, gestureSides = 51)
        assertEquals(listOf(0, 60, 0, 55), offsets())
    }

    @Test
    fun safeAreaPaddingMakesLeftAndRightEqual() {
        setScreen { safeAreaAndImeFinalPadding() }
        dispatch(statusTop = 60, cutoutLeft = 80, navRight = 40, gestureBottom = 55)
        val (left, _, right, _) = offsets()
        assertEquals(80, left)
        assertEquals(80, right)
    }

    @Test
    fun safeAreaPaddingPadsBottomByTheFinalKeyboardInset() {
        setScreen { safeAreaAndImeFinalPadding() }
        dispatch(statusTop = 60, gestureBottom = 55, gestureSides = 51, imeBottom = 300)
        assertEquals(listOf(0, 60, 0, 300), offsets())
    }

    @Test
    fun imeFinalAndNavigationBarsPaddingSkipsTheTop() {
        setScreen { imeFinalAndNavigationBarsPadding() }
        dispatch(statusTop = 60, gestureBottom = 55, gestureSides = 51)
        assertEquals(listOf(0, 0, 0, 55), offsets())
    }

    @Test
    fun imeFinalAndNavigationBarsPaddingPadsBottomByTheFinalKeyboardInset() {
        setScreen { imeFinalAndNavigationBarsPadding() }
        dispatch(statusTop = 60, gestureBottom = 55, gestureSides = 51, imeBottom = 300)
        assertEquals(listOf(0, 0, 0, 300), offsets())
    }

    @Test
    fun imeFinalAndNavigationBarsPaddingKeepsEqualSideMargins() {
        setScreen { imeFinalAndNavigationBarsPadding() }
        dispatch(statusTop = 60, cutoutLeft = 80, gestureBottom = 55)
        val (left, _, right, _) = offsets()
        assertEquals(80, left)
        assertEquals(80, right)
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
