package com.elvisgastelum.einklauncher.ui.settings.actions

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.action.LauncherAction
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.settings.pagePosition
import com.elvisgastelum.einklauncher.ui.settings.swipeToNextPage
import com.elvisgastelum.einklauncher.ui.settings.toFirstPage
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pickers page at 360x640 dp for every text size: nothing cut, every row reachable, tap targets at least 48 dp. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ActionPickersFitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun app(name: String) =
        AppEntry(AppKey("com.example.${name.replace(' ', '.')}/.Main", 0), name, isSystemApp = false, isHidden = false)

    private val apps = (1..12).map { app("Application %02d".format(it)) } +
        app("A very long application name that has to wrap over several lines at the largest text size")

    private fun show(size: TextSize, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent { EInkTheme(textSize = size) { content() } }
        settle()
        repeat(5) { Thread.sleep(20); settle() }
    }

    private fun shownTexts(): List<String> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }

    private fun assertNothingCut(context: String, failures: MutableList<String>) {
        val density = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach { node ->
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: "<no text>"
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                val result = results.firstOrNull() ?: return@forEach
                val cut = (0 until result.lineCount).any { result.isLineEllipsized(it) } ||
                    result.multiParagraph.didExceedMaxLines ||
                    (0 until result.lineCount).any { result.getLineRight(it) > result.size.width + 0.5f } ||
                    result.size.height < result.multiParagraph.height
                if (cut) failures += "CUT \"$text\" ($context)"
            }
        // The A–Z index is one 48 dp wide strip where the letter is picked by position; its letters keep the design's
        // tight line spacing (one 24 sp label line at M), so they are not held to the 48 dp button height.
        val button = hasClickAction() and !hasAnyAncestor(hasTestTag(APP_PICKER_LETTER_INDEX_TAG))
        compose.onAllNodes(button, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val heightDp = node.boundsInRoot.height / density
            if (heightDp < 48f) failures += "SHORT ${node.config.getOrNull(SemanticsProperties.Text)} ($context): ${heightDp}dp"
        }
    }

    /** Pages forward from the first page, checking each one; returns every text seen and the page count. */
    private fun walk(failures: MutableList<String>): Pair<Set<String>, Int> {
        compose.toFirstPage(::settle)
        val seen = mutableSetOf<String>()
        var pages = 0
        while (true) {
            assertNothingCut("page $pages", failures)
            seen += shownTexts()
            val (index, count) = compose.pagePosition()
            pages++
            if (index >= count - 1 || pages > 30) break
            compose.swipeToNextPage(::settle)
        }
        return seen to pages
    }

    /** Like [walk] for a screen without page dots: swipes up until a swipe changes nothing on screen. */
    private fun walkByRows(failures: MutableList<String>): Pair<Set<String>, Int> {
        val seen = mutableSetOf<String>()
        var pages = 0
        var before: List<String>? = null
        while (pages <= 30) {
            assertNothingCut("page $pages", failures)
            val shown = shownTexts()
            if (shown == before) break
            seen += shown
            before = shown
            pages++
            compose.onNodeWithTag(APP_PICKER_SCREEN_TAG).performTouchInput { swipeUp() }
            settle()
        }
        return seen to pages
    }

    private fun actionPickerFitsAt(size: TextSize) {
        show(size) {
            PopUpHost { ActionPickerScreen("Double tap", LauncherAction.RefreshScreen, apps, onPick = {}, onBack = {}) }
        }
        val failures = mutableListOf<String>()
        val (seen, pages) = walk(failures)
        listOf(
            "Refresh screen", "Open app", "App list", "Search", "Settings", "Tasks", "Recent apps",
            "Notifications panel", "Lock screen", "Nothing",
        ).filterNot { it in seen }.forEach { failures += "MISSING \"$it\" @$size" }
        if (size == TextSize.XL) assertTrue("XL should page the ten actions, saw $pages page(s)", pages > 1)
        assertTrue(failures.joinToString("\n", prefix = "Action picker problems @$size:\n"), failures.isEmpty())
    }

    private fun appPickerFitsAt(size: TextSize) {
        show(size) { PopUpHost { AppPickerScreen("Open app", apps, onPick = {}, onBack = {}) } }
        val failures = mutableListOf<String>()
        val (seen, pages) = walkByRows(failures)
        apps.map { it.label }.filterNot { it in seen }.forEach { failures += "MISSING \"$it\" @$size" }
        assertTrue("13 apps should need several pages @$size, saw $pages", pages > 1)
        assertTrue(failures.joinToString("\n", prefix = "App picker problems @$size:\n"), failures.isEmpty())
    }

    @Test fun actionPickerFitsAtS() = actionPickerFitsAt(TextSize.S)
    @Test fun actionPickerFitsAtM() = actionPickerFitsAt(TextSize.M)
    @Test fun actionPickerFitsAtL() = actionPickerFitsAt(TextSize.L)
    @Test fun actionPickerFitsAtXL() = actionPickerFitsAt(TextSize.XL)

    @Test fun appPickerFitsAtS() = appPickerFitsAt(TextSize.S)
    @Test fun appPickerFitsAtM() = appPickerFitsAt(TextSize.M)
    @Test fun appPickerFitsAtL() = appPickerFitsAt(TextSize.L)
    @Test fun appPickerFitsAtXL() = appPickerFitsAt(TextSize.XL)
}
