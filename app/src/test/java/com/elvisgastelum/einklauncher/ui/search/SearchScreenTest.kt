package com.elvisgastelum.einklauncher.ui.search

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_LETTER_INDEX_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_DOTS_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.components.HeavyLine
import com.elvisgastelum.einklauncher.ui.components.underlineRowsBelow
import com.elvisgastelum.einklauncher.ui.list.AppListScreen
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class SearchScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var flips = 0
    private val launcherSettings = "E-Ink Launcher Settings"
    private var settingsOpened = 0
    private var closes = 0
    private var keyboardShows = 0
    private val keyboard = object : SoftwareKeyboardController {
        override fun show() {
            keyboardShows++
        }

        override fun hide() {}
    }
    private val launched = mutableListOf<AppEntry>()
    private val longPressed = mutableListOf<AppEntry>()

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    private fun entry(label: String, id: String = label, hidden: Boolean = false) =
        AppEntry(AppKey("com.example.$id/.Main", 0), label = label, isSystemApp = false, isHidden = hidden)

    private fun numbered(count: Int = 40) = List(count) { entry("App %02d".format(it), "app$it") }

    private fun show(
        apps: List<AppEntry>,
        settings: LauncherSettings = LauncherSettings(),
    ) {
        compose.setContent { EInkTheme { list(apps, settings) } }
        settle()
    }

    @androidx.compose.runtime.Composable
    private fun list(apps: List<AppEntry>, settings: LauncherSettings) {
        CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
            AppListScreen(
                apps = apps,
                settings = settings,
                onLaunch = { launched += it },
                onLongPress = { longPressed += it },
                onOpenSettings = { settingsOpened++ },
                onPageFlip = { flips++ },
                onClose = { closes++ },
            )
        }
    }

    private fun settle() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    private fun type(query: String) {
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput(query)
        settle()
    }

    private fun replaceQuery(query: String) {
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextReplacement(query)
        settle()
    }

    private fun clearQuery() {
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextClearance()
        settle()
    }

    private fun pressEnter() {
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performImeAction()
        settle()
    }

    private fun tagExists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun queryText(): String =
        compose.onNodeWithTag(SEARCH_FIELD_TAG).fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text

    private fun exists(text: String): Boolean =
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun swipeNext() {
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeUp() }
        settle()
    }

    private fun swipePrevious() {
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeDown() }
        settle()
    }

    private fun calendarApps() = listOf(
        entry("Calendar"),
        entry("Camera"),
        entry("Clock"),
    ) + numbered(10)

    // Pins the existing caller's behaviour, which the new optional NoMotionTextField parameter must not change.
    @Test
    fun typingInTheSearchFieldAppendsAtTheCursor() {
        show(numbered())
        type("ba")
        type("x")
        assertEquals("bax", queryText())
    }

    @Test
    fun typoQueryFiltersAtOnce() {
        show(calendarApps())
        type("Calandar")
        assertTrue(exists("Calendar"))
        assertFalse(exists("Clock"))
        assertFalse(exists("App 00"))
    }

    @Test
    fun queryResetsToFirstPage() {
        show(numbered())
        swipeNext()
        swipeNext()
        assertEquals(2, flips)
        type("App")
        assertTrue(exists("App 00"))
        assertEquals(2, flips)
    }

    @Test
    fun hiddenEntryNeverAppears() {
        show(listOf(entry("Secret Notes", hidden = true), entry("Calendar")))
        type("Secret")
        assertFalse(exists("Secret Notes"))
        assertTrue(exists(NO_APPS_MATCH_TEXT))
    }

    @Test
    fun noMatchShowsOnlyTheMessage() {
        show(calendarApps())
        type("zzq")
        assertTrue(exists(NO_APPS_MATCH_TEXT))
        assertFalse("Settings row must not show for a query that matches nothing", exists("Settings"))
        assertFalse("Launcher settings row must not show for a query that matches nothing", exists(launcherSettings))
    }

    @Test
    fun noAppButSettingsMatchShowsTheMessageThenSettings() {
        show(calendarApps())
        type("settings")
        for (query in listOf("settings", "launcher", "e-ink")) {
            if (query != "settings") replaceQuery(query)
            assertTrue("message for $query", exists(NO_APPS_MATCH_TEXT))
            assertTrue("launcher settings row for $query", exists(launcherSettings))
            val message = compose.onNode(hasText(NO_APPS_MATCH_TEXT)).fetchSemanticsNode().boundsInRoot.top
            val settingsRow = compose.onNode(hasText(launcherSettings)).fetchSemanticsNode().boundsInRoot.top
            assertTrue("message top $message should be above row top $settingsRow for $query", message < settingsRow)
        }
        compose.onNode(hasText(launcherSettings)).performClick()
        settle()
        assertEquals(1, settingsOpened)
    }

    @Test
    fun queryThatDoesNotMatchTheLauncherLabelHidesItsRow() {
        show(calendarApps())
        type("ca")
        assertTrue(exists("Calendar"))
        assertTrue(exists("Camera"))
        assertFalse(exists(launcherSettings))
        assertFalse("phone check MVP-98 listed the settings row for \"ca\"", exists("Settings"))
        assertFalse(exists(NO_APPS_MATCH_TEXT))
    }

    @Test
    fun androidSettingsAppAndLauncherSettingsRowShowTogether() {
        val androidSettings = entry("Settings", "android.settings")
        show(calendarApps() + androidSettings)
        type("settings")
        assertTrue(exists("Settings"))
        assertTrue(exists(launcherSettings))
        val android = compose.onNode(hasText("Settings")).fetchSemanticsNode().boundsInRoot.top
        val launcher = compose.onNode(hasText(launcherSettings)).fetchSemanticsNode().boundsInRoot.top
        assertTrue("launcher row top $launcher should be below Settings app top $android", launcher > android)
        assertFalse(exists(NO_APPS_MATCH_TEXT))
        pressEnter()
        assertEquals(listOf(androidSettings), launched)
        assertEquals(0, settingsOpened)
    }

    @Test
    fun pageCountFollowsTheRowsShown() {
        var current by mutableStateOf(numbered(40))
        compose.setContent { EInkTheme { list(current, LauncherSettings()) } }
        settle()
        type("App")
        val rows = compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
            .filter { Regex("App \\d\\d").matches(it) }
            .distinct()
            .size
        assertTrue("first page should hold fewer than 40 rows, held $rows", rows in 1..39)
        current = numbered(rows)
        settle()
        assertFalse(tagExists(APP_LIST_PAGE_DOTS_TAG))
        val before = flips
        swipeNext()
        assertEquals(before, flips)
        assertTrue(exists("App 00"))
    }

    /** Left and right x of the drawn first line of the text node showing [text] (unmerged tree), in root pixels. */
    private fun drawnLine(text: String): Pair<Float, Float> {
        val node = compose.onNode(
            hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.first()
        val left = node.boundsInRoot.left
        // A row's Text wraps its label, so its node is the drawn line, while its paragraph may be laid out wider, with
        // line offsets in the paragraph's own coordinates. A full-width Text (the message) places its line by them.
        if (layout.multiParagraph.width > layout.size.width + 0.5f) return left to node.boundsInRoot.right
        return (left + layout.getLineLeft(0)) to (left + layout.getLineRight(0))
    }

    @Test
    fun noMatchMessageStartsWithTheRowsUnderLeft() {
        show(calendarApps(), LauncherSettings(appRowLayout = AppRowLayout.LEFT))
        type("settings")
        val message = drawnLine(NO_APPS_MATCH_TEXT)
        val settings = drawnLine(launcherSettings)
        assertEquals("message drawn left ${message.first} vs Settings drawn left ${settings.first}", settings.first, message.first, 1f)
    }

    @Test
    fun noMatchMessageIsCentredWithTheRowsUnderCentered() {
        show(calendarApps(), LauncherSettings(appRowLayout = AppRowLayout.CENTERED))
        type("settings")
        val message = drawnLine(NO_APPS_MATCH_TEXT)
        val settings = drawnLine(launcherSettings)
        val messageCentre = (message.first + message.second) / 2f
        val settingsCentre = (settings.first + settings.second) / 2f
        assertEquals("message drawn centre $messageCentre vs Settings drawn centre $settingsCentre", settingsCentre, messageCentre, 2f)
        val areaLeft = compose.onNodeWithTag(APP_LIST_PAGE_TAG).fetchSemanticsNode().boundsInRoot.left
        val minLeft = areaLeft + 16 * compose.density.density
        assertTrue("message drawn left ${message.first} should be right of $minLeft", message.first > minLeft)
    }

    @Test
    fun launchingClearsQuery() {
        val calendar = entry("Calendar")
        show(listOf(calendar, entry("Camera"), entry("Clock")) + numbered(10))
        type("Calandar")
        pressEnter()
        assertEquals(listOf(calendar), launched)
        assertEquals("", queryText())
        assertTrue(exists("Calendar"))
        compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).assertIsDisplayed()
    }

    @Test
    fun tappingFilteredRowClearsQuery() {
        val calendar = entry("Calendar")
        show(listOf(calendar, entry("Camera"), entry("Clock")) + numbered(10))
        type("Cal")
        compose.onNodeWithText("Calendar").performClick()
        settle()
        assertEquals(listOf(calendar), launched)
        assertEquals("", queryText())
    }

    @Test
    fun enterLaunchesSingleMatch() {
        val calendar = entry("Calendar")
        show(listOf(calendar, entry("Camera"), entry("Clock")) + numbered(10))
        type("Calandar")
        pressEnter()
        assertEquals(listOf(calendar), launched)
    }

    @Test
    fun enterLaunchesPrefixTopResult() {
        val mail = entry("Mail")
        show(listOf(mail, entry("Maps"), entry("Clock")) + numbered(10))
        type("Mai")
        pressEnter()
        assertEquals(listOf(mail), launched)
    }

    @Test
    fun enterOnTheWholeLauncherSettingsLabelOpensSettings() {
        show(calendarApps())
        type("e-ink launcher settings")
        pressEnter()
        assertEquals(1, settingsOpened)
        assertTrue(launched.isEmpty())
    }

    @Test
    fun enterWithDuplicateLabelsDoesNothing() {
        show(listOf(entry("Notes", "notes.a"), entry("Notes", "notes.b"), entry("Clock")))
        type("Notes")
        pressEnter()
        assertTrue(launched.isEmpty())
        assertEquals(0, settingsOpened)
    }

    @Test
    fun enterOnWeakMatchesDoesNothing() {
        show(listOf(entry("Photo Editor"), entry("Video Editor"), entry("Clock")))
        type("edit")
        pressEnter()
        assertTrue(launched.isEmpty())
        assertEquals(0, settingsOpened)
    }

    @Test
    fun resultsUpdateWhileQuerying() {
        var current by mutableStateOf(calendarApps())
        compose.setContent { EInkTheme { list(current, LauncherSettings()) } }
        settle()
        type("Ca")
        assertTrue(exists("Calendar"))
        assertTrue(exists("Camera"))
        current = current.map { if (it.label == "Calendar") it.copy(label = "Agenda") else it }
        settle()
        assertFalse(exists("Calendar"))
        current = current.map { if (it.label == "Camera") it.copy(isHidden = true) else it }
        settle()
        assertFalse(exists("Camera"))
    }

    @Test
    fun typedQueryShowsDotsInsteadOfLetters() {
        show(numbered())
        type("App")
        assertFalse(tagExists(APP_LIST_LETTER_INDEX_TAG))
        compose.onNodeWithTag(APP_LIST_PAGE_DOTS_TAG).assertIsDisplayed()
    }

    @Test
    fun swipeUpPagesResultsWithQuery() {
        show(numbered())
        type("App")
        swipeNext()
        assertFalse(exists("App 00"))
        assertEquals(1, flips)
        swipePrevious()
        assertTrue(exists("App 00"))
        assertEquals(2, flips)
        assertEquals(0, closes)
    }

    @Test
    fun swipeDownOnFirstPageOfResultsFocusesSearchAndKeepsQuery() {
        show(numbered())
        type("App")
        // Typing leaves the field focused; Back would hide the keyboard and keep that focus, so the swipe must ask
        // for the keyboard itself, not only move the focus.
        keyboardShows = 0
        swipePrevious()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
        assertTrue("keyboard shown $keyboardShows times", keyboardShows >= 1)
        assertEquals(0, closes)
        assertEquals("App", queryText())
        assertTrue(exists("App 00"))
    }

    @Test
    fun leftToRightSwipeOnResultsClosesAndDiscardsQuery() {
        show(numbered())
        type("App")
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput {
            val start = Offset(width * 0.4f, height * 0.5f)
            swipe(start, start + Offset(60 * density, 0f), durationMillis = 200)
        }
        settle()
        assertEquals(1, closes)
        assertEquals("", queryText())
    }

    @Test
    fun blankQueryRestoresList() {
        show(numbered())
        type("x")
        clearQuery()
        assertTrue(exists("App 00"))
        compose.onNodeWithTag(APP_LIST_LETTER_INDEX_TAG).assertIsDisplayed()
        assertFalse(tagExists(APP_LIST_PAGE_DOTS_TAG))
    }

    @Test
    fun replacingQueryRefilters() {
        show(calendarApps())
        type("Calandar")
        replaceQuery("Clock")
        assertTrue(exists("Clock"))
        assertFalse(exists("Calendar"))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun searchFieldHasAHeavyUnderline() {
        // The screen paints its background; the test paints it too so the pixels under the field are the background.
        compose.setContent {
            EInkTheme { Box(Modifier.fillMaxSize().background(EInkTheme.colors.background)) { list(numbered(), LauncherSettings()) } }
        }
        settle()
        val heavyPx = with(compose.density) { HeavyLine.roundToPx() }
        val field = compose.onNodeWithTag(SEARCH_FIELD_TAG)
        assertEquals(heavyPx, field.underlineRowsBelow(compose.onRoot(), Color.White))
        val fieldBottom = field.fetchSemanticsNode().boundsInRoot.bottom
        val row = compose.onNodeWithText("App 00").fetchSemanticsNode().boundsInRoot
        assertTrue("row top ${row.top} under field bottom ${fieldBottom} and its line", row.top >= fieldBottom + heavyPx)
    }
}
