package com.elvisgastelum.einklauncher.ui.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Settings text is never cut off (no ellipsis, no visual overflow) and every tap target is at least 48 dp tall. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsTextFitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository

    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)
    private fun app(name: String) = AppEntry(key(name), label = name, isSystemApp = false, isHidden = false)
    private val apps = listOf("Alpha", "Beta", "Gamma").map(::app)

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun show(textSize: TextSize, favorites: List<AppEntry> = emptyList()) {
        runBlocking {
            repository.setTextSize(textSize)
            repository.setTypeface(LauncherTypeface.ATKINSON_HYPERLEGIBLE)
            favorites.forEach { repository.addFavorite(it.key) }
        }
        compose.setContent {
            BackHandler { }
            val settings by repository.settings.collectAsState(
                LauncherSettings(textSize = textSize, typeface = LauncherTypeface.ATKINSON_HYPERLEGIBLE),
            )
            EInkTheme(theme = settings.theme, typeface = settings.typeface, textSize = textSize) {
                SettingsNavigation(repository = repository, settings = settings, apps = apps, onClose = { })
            }
        }
        settle()
        // Let the stored values reach the UI.
        repeat(10) {
            Thread.sleep(20)
            settle()
        }
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun clickable(text: String) = hasText(text) and hasClickAction()

    private fun existsClickable(text: String) =
        compose.onAllNodes(clickable(text)).fetchSemanticsNodes().isNotEmpty()

    private fun click(text: String) {
        compose.onNode(clickable(text)).performClick()
        settle()
    }

    private fun toFirstPage() {
        var guard = 0
        while (existsClickable("Previous") && guard++ < 20) click("Previous")
    }

    /** Fails (collecting every problem) when any text on screen is cut or any tap target is under 48 dp. */
    private fun assertNothingCut(context: String, size: TextSize, failures: MutableList<String>) {
        val density = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach { node ->
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: "<no text>"
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                val result = results.firstOrNull() ?: return@forEach
                val ellipsized = (0 until result.lineCount).any { result.isLineEllipsized(it) }
                // hasVisualOverflow alone is true for every node here (it compares the wrapped size with the
                // constraint width), so cut-off is judged from the real signals: ellipsis, lines beyond maxLines,
                // lines wider than the node and a node shorter than its text.
                val tooWide = (0 until result.lineCount).any { result.getLineRight(it) > result.size.width + 0.5f }
                val tooShort = result.size.height < result.multiParagraph.height
                if (ellipsized || result.multiParagraph.didExceedMaxLines || tooWide || tooShort) {
                    failures += "CUT \"$text\" @$size ($context): ellipsized=$ellipsized tooWide=$tooWide tooShort=$tooShort lines=${result.lineCount} size=${result.size} constraints=${result.layoutInput.constraints} pH=${result.multiParagraph.height} exceedMax=${result.multiParagraph.didExceedMaxLines} ovf=${result.layoutInput.overflow} maxLines=${result.layoutInput.maxLines} firstLineH=${result.getLineBottom(0) - result.getLineTop(0)} w=${result.getLineRight(0)}"
                }
            }
        compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val heightDp = node.boundsInRoot.height / density
            if (heightDp < 48f) {
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: "<no text>"
                failures += "SHORT \"$text\" @$size ($context): ${heightDp}dp"
            }
        }
    }

    private fun shownTexts(): List<String> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }

    /** Pages forward from the first page; [onPage] runs on every page. */
    private fun forEachPage(onPage: (Int) -> Unit) {
        toFirstPage()
        var page = 0
        while (true) {
            onPage(page)
            if (!existsClickable("Next") || page++ > 20) break
            click("Next")
        }
    }

    private fun mainPagesFitAtSize(size: TextSize) {
        show(size)
        val failures = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        forEachPage { page ->
            assertNothingCut("settings page $page", size, failures)
            seen += shownTexts()
        }
        val expected = listOf(
            "Text size: $size",
            "Theme: Light",
            "Typeface: Atkinson Hyperlegible",
            "Clock: Automatic",
            "Date: On",
            "Invert tap zones: Off",
            "Refresh flash: Off",
            "Flash every N: 10 (default)",
            "Favorites order",
            "Hidden apps",
            "About & licences",
        )
        expected.filterNot { it in seen }.forEach { failures += "MISSING label \"$it\" @$size" }
        assertTrue(failures.joinToString("\n", prefix = "Settings text problems:\n"), failures.isEmpty())
    }

    private fun favoritesPagesFitAtSize(size: TextSize) {
        show(size, favorites = apps)
        toFirstPage()
        var guard = 0
        while (!shownTexts().contains("Favorites order") && existsClickable("Next") && guard++ < 10) click("Next")
        click("Favorites order")
        val failures = mutableListOf<String>()
        val seenClickable = mutableSetOf<String>()
        forEachPage { page ->
            assertNothingCut("favorites page $page", size, failures)
            listOf("Move up", "Move down", "Remove").filter { existsClickable(it) }.forEach { seenClickable += it }
        }
        listOf("Move up", "Move down", "Remove").filterNot { it in seenClickable }
            .forEach { failures += "NEVER CLICKABLE \"$it\" @$size" }
        assertTrue(failures.joinToString("\n", prefix = "Favorites text problems:\n"), failures.isEmpty())
    }

    @Test fun mainPagesFitAtS() = mainPagesFitAtSize(TextSize.S)
    @Test fun mainPagesFitAtM() = mainPagesFitAtSize(TextSize.M)
    @Test fun mainPagesFitAtL() = mainPagesFitAtSize(TextSize.L)
    @Test fun mainPagesFitAtXL() = mainPagesFitAtSize(TextSize.XL)

    @Test fun favoritesPagesFitAtS() = favoritesPagesFitAtSize(TextSize.S)
    @Test fun favoritesPagesFitAtM() = favoritesPagesFitAtSize(TextSize.M)
    @Test fun favoritesPagesFitAtL() = favoritesPagesFitAtSize(TextSize.L)
    @Test fun favoritesPagesFitAtXL() = favoritesPagesFitAtSize(TextSize.XL)
}
