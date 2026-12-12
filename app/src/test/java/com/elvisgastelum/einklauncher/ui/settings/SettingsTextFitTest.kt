package com.elvisgastelum.einklauncher.ui.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.LauncherTypeface
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.paging.PAGE_DOTS_TAG
import com.elvisgastelum.einklauncher.ui.paging.assertTextClearsPageDots
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.theme.EInkSpacing
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import com.elvisgastelum.einklauncher.ui.theme.einkTypography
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

/**
 * Settings text is never cut off (no ellipsis, no visual overflow) and every tap target is at least 48 dp tall, except
 * rows with only a name, which are at least their row pitch.
 */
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

    private fun show(
        textSize: TextSize,
        favorites: List<AppEntry> = emptyList(),
        shownApps: List<AppEntry> = apps,
    ) {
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
                PopUpHost {
                    SettingsNavigation(repository = repository, settings = settings, apps = shownApps, onClose = { })
                }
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

    private fun toFirstPage() = compose.toFirstPage(::settle)

    /**
     * Fails (collecting every problem) when any text on screen is cut, a tap target other than a page dot is under
     * 48 dp, or a row with only a name is shorter than its row pitch.
     */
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
        val nameFontSize = einkTypography(LauncherTypeface.DEFAULT, size).settingName.fontSize
        val nameRowPitchDp = EInkSpacing.forTextSize(size)
            .rowPitch(einkTypography(LauncherTypeface.DEFAULT, size).settingName, Density(density)).value
        // The page dots' bands are exempt: each reaches halfway to the next dot (MVP-141), so it is one dot pitch
        // tall, inside a strip that stays 48 dp wide and at least 48 dp tall.
        compose.onAllNodes(
            hasClickAction() and !hasAnyAncestor(hasTestTag(PAGE_DOTS_TAG)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().forEach { node ->
            val heightDp = node.boundsInRoot.height / density
            // A row with only a name (no value) is as tall as its row pitch, which is under 48 dp.
            val child = node.children.singleOrNull()
            val childLayout = child?.config?.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { action ->
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()
            }
            val nameOnly = childLayout != null && childLayout.layoutInput.style.fontSize == nameFontSize
            val least = if (nameOnly) nameRowPitchDp else 48f
            val tolerance = if (nameOnly) 0.5f else 0f
            if (heightDp < least - tolerance) {
                if (nameOnly) {
                    val text = child?.config?.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: "<no text>"
                    failures += "SHORT \"$text\" @$size ($context): ${heightDp}dp (row pitch ${least}dp)"
                } else {
                    val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: "<no text>"
                    failures += "SHORT \"$text\" @$size ($context): ${heightDp}dp"
                }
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
            val (index, count) = compose.pagePosition()
            if (index >= count - 1 || page++ > 30) break
            compose.swipeToNextPage(::settle)
        }
    }

    /** Clipped nodes still exist in semantics, so check by unclipped position that no row leaves the row area. */
    private fun assertRowsInsideArea(context: String, size: TextSize, failures: MutableList<String>) {
        val area = compose.onNodeWithTag(SETTINGS_ROWS_TAG).fetchSemanticsNode().layoutInfo.coordinates
        val areaTop = area.positionInRoot().y
        val areaBottom = areaTop + area.size.height
        compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and hasAnyAncestor(hasTestTag(SETTINGS_ROWS_TAG)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().forEach { node ->
            val coordinates = node.layoutInfo.coordinates
            val top = coordinates.positionInRoot().y
            val bottom = top + coordinates.size.height
            if (top < areaTop - 0.5f || bottom > areaBottom + 0.5f) {
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: "<no text>"
                failures += "CLIPPED \"$text\" @$size ($context): $top..$bottom outside the rows area $areaTop..$areaBottom"
            }
        }
    }

    private val sectionNames = listOf("Display", "Home", "Gestures", "Notifications", "LAN sharing", "More")

    /** Opens the "More" sub-screen, where Favorites order and Hidden apps live. */
    private fun openMore() {
        compose.revealOnPagedScreen(::settle) { existsClickable("More") }
        click("More")
    }

    private fun mainPagesFitAtSize(size: TextSize) {
        show(size)
        val failures = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        forEachPage { page ->
            assertNothingCut("settings page $page", size, failures)
            assertRowsInsideArea("settings page $page", size, failures)
            seen += shownTexts()
        }
        sectionNames.forEach { section ->
            compose.revealOnPagedScreen(::settle) { existsClickable(section) }
            click(section)
            forEachPage { page ->
                assertNothingCut("$section page $page", size, failures)
                assertRowsInsideArea("$section page $page", size, failures)
                seen += shownTexts()
            }
            click("Back")
        }
        val expected = sectionNames + listOf(
            "Text size", size.name,
            "Theme", "Light",
            "Typeface", "Atkinson Hyperlegible",
            "Clock", "Automatic",
            "Date", "On",
            "Refresh flash", "Off",
            "Flash every", "10 page turns (default)",
            "Home \u00b7 Swipe up / down \u00b7 Next / previous favorites page",
            "Long-press on a Settings page opens the Settings section list.",
            "Favorites order",
            "Hidden apps",
            "About & licences",
        )
        expected.filterNot { it in seen }.forEach { failures += "MISSING label \"$it\" @$size" }
        assertTrue(failures.joinToString("\n", prefix = "Settings text problems:\n"), failures.isEmpty())
    }

    private fun favoritesPagesFitAtSize(size: TextSize) {
        show(size, favorites = apps)
        openMore()
        compose.revealOnPagedScreen(::settle) { shownTexts().contains("Favorites order") }
        click("Favorites order")
        val failures = mutableListOf<String>()
        // Select the second favorite so Up, Down and Remove are all enabled.
        click("Beta")
        val seenEnabled = mutableSetOf<String>()
        forEachPage { page ->
            assertNothingCut("favorites page $page", size, failures)
            listOf("Up", "Down", "Remove").filter { name ->
                compose.onAllNodes(clickable(name) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }.forEach { seenEnabled += it }
        }
        listOf("Up", "Down", "Remove").filterNot { it in seenEnabled }
            .forEach { failures += "NEVER CLICKABLE \"$it\" @$size" }
        assertTrue(failures.joinToString("\n", prefix = "Favorites text problems:\n"), failures.isEmpty())
    }

    /** The repository cap of 24 favorites: every name shows up on some page and nothing is cut on any of them. */
    private fun fullFavoritesListFitsAtSize(size: TextSize) {
        val many = (1..23).map { app("Favorite %02d".format(it)) } + app(LONG_NAME)
        show(size, favorites = many, shownApps = many)
        openMore()
        compose.revealOnPagedScreen(::settle) { shownTexts().contains("Favorites order") }
        click("Favorites order")
        val failures = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        var pages = 0
        forEachPage { page ->
            pages = page + 1
            assertNothingCut("favorites page $page", size, failures)
            seen += shownTexts()
        }
        assertTrue("24 favorites should need several pages @$size, saw $pages", pages > 1)
        many.map { it.label }.filterNot { it in seen }.forEach { failures += "MISSING favorite \"$it\" @$size" }
        // The long name is laid out in full (wrapped, never ellipsized): its whole text exists on some page.
        if (LONG_NAME !in seen) failures += "LONG favorite not shown in full @$size"
        assertTrue(failures.joinToString("\n", prefix = "Favorites (24) problems:\n"), failures.isEmpty())
    }

    /** Several hidden apps, one with a long name: every label shows in full and every Unhide is reachable. */
    private fun hiddenAppsFitAtSize(size: TextSize) {
        val hiddenApps = listOf("Alpha", "Beta", "Gamma", "Delta", "Epsilon", "Zeta").map(::app) + app(LONG_NAME)
        runBlocking { hiddenApps.forEach { repository.setHidden(it.key, true) } }
        show(size, shownApps = hiddenApps)
        openMore()
        compose.revealOnPagedScreen(::settle) { shownTexts().contains("Hidden apps") }
        click("Hidden apps")
        val failures = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        var unhide = false
        forEachPage { page ->
            assertNothingCut("hidden page $page", size, failures)
            seen += shownTexts()
            if (existsClickable("Unhide")) unhide = true
        }
        if (!unhide) failures += "NEVER CLICKABLE \"Unhide\" @$size"
        hiddenApps.map { it.label }.filterNot { it in seen }.forEach { failures += "MISSING hidden app \"$it\" @$size" }
        assertTrue(failures.joinToString("\n", prefix = "Hidden apps problems:\n"), failures.isEmpty())
    }

    /** The main list and every section, on a short screen so they page: on each page, no text overlaps the page dots. */
    private fun textClearsTheDotsAtSize(size: TextSize) {
        show(size)
        var pagedScreens = 0
        val walk = {
            toFirstPage()
            if (compose.hasPageDots()) pagedScreens++
            forEachPage { compose.assertTextClearsPageDots() }
        }
        walk()
        sectionNames.forEach { section ->
            compose.revealOnPagedScreen(::settle) { existsClickable(section) }
            click(section)
            walk()
            click("Back")
        }
        assertTrue("$size: at least one settings screen pages and shows dots", pagedScreens >= 1)
    }

    @Test @Config(qualifiers = "w360dp-h480dp") fun textClearsThePageDotsAtS() = textClearsTheDotsAtSize(TextSize.S)
    @Test @Config(qualifiers = "w360dp-h480dp") fun textClearsThePageDotsAtM() = textClearsTheDotsAtSize(TextSize.M)
    @Test @Config(qualifiers = "w360dp-h480dp") fun textClearsThePageDotsAtL() = textClearsTheDotsAtSize(TextSize.L)
    @Test @Config(qualifiers = "w360dp-h480dp") fun textClearsThePageDotsAtXL() = textClearsTheDotsAtSize(TextSize.XL)

    @Test fun hiddenAppsFitAtS() = hiddenAppsFitAtSize(TextSize.S)
    @Test fun hiddenAppsFitAtM() = hiddenAppsFitAtSize(TextSize.M)
    @Test fun hiddenAppsFitAtL() = hiddenAppsFitAtSize(TextSize.L)
    @Test fun hiddenAppsFitAtXL() = hiddenAppsFitAtSize(TextSize.XL)

    @Test fun mainPagesFitAtS() = mainPagesFitAtSize(TextSize.S)
    @Test fun mainPagesFitAtM() = mainPagesFitAtSize(TextSize.M)
    @Test fun mainPagesFitAtL() = mainPagesFitAtSize(TextSize.L)
    @Test fun mainPagesFitAtXL() = mainPagesFitAtSize(TextSize.XL)

    @Test fun favoritesPagesFitAtS() = favoritesPagesFitAtSize(TextSize.S)
    @Test fun favoritesPagesFitAtM() = favoritesPagesFitAtSize(TextSize.M)
    @Test fun favoritesPagesFitAtL() = favoritesPagesFitAtSize(TextSize.L)
    @Test fun favoritesPagesFitAtXL() = favoritesPagesFitAtSize(TextSize.XL)

    @Test fun allFavoritesFitAtS() = fullFavoritesListFitsAtSize(TextSize.S)
    @Test fun allFavoritesFitAtM() = fullFavoritesListFitsAtSize(TextSize.M)
    @Test fun allFavoritesFitAtL() = fullFavoritesListFitsAtSize(TextSize.L)
    @Test fun allFavoritesFitAtXL() = fullFavoritesListFitsAtSize(TextSize.XL)

    private companion object {
        const val LONG_NAME = "A very long application name that needs at least two lines to show"
    }
}
