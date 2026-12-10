package com.elvisgastelum.einklauncher.ui.search

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_INDICATOR_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_TAP_ZONE_BOTTOM_TAG
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_TAP_ZONE_TOP_TAG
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

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class SearchScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var flips = 0
    private var settingsOpened = 0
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
        AppListScreen(
            apps = apps,
            settings = settings,
            onLaunch = { launched += it },
            onLongPress = { longPressed += it },
            onOpenSettings = { settingsOpened++ },
            onPageFlip = { flips++ },
        )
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

    private fun indicator(): String =
        compose.onNodeWithTag(APP_LIST_PAGE_INDICATOR_TAG).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString("")

    private fun pageCount(): Int = indicator().substringAfter("/").trim().toInt()

    private fun queryText(): String =
        compose.onNodeWithTag(SEARCH_FIELD_TAG).fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text

    private fun exists(text: String): Boolean =
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun tapBottom() {
        compose.onNodeWithTag(APP_LIST_TAP_ZONE_BOTTOM_TAG).performClick()
        settle()
    }

    private fun tapTop() {
        compose.onNodeWithTag(APP_LIST_TAP_ZONE_TOP_TAG).performClick()
        settle()
    }

    private fun calendarApps() = listOf(
        entry("Calendar"),
        entry("Camera"),
        entry("Clock"),
    ) + numbered(10)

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
        tapBottom()
        tapBottom()
        assertEquals(2, flips)
        type("App")
        assertTrue(indicator().startsWith("1 / "))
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
    fun noMatchShowsMessageAndSettingsRow() {
        show(calendarApps())
        type("zzzzqq")
        assertTrue(exists(NO_APPS_MATCH_TEXT))
        assertTrue(exists("Settings"))
        val message = compose.onNode(hasText(NO_APPS_MATCH_TEXT)).fetchSemanticsNode().boundsInRoot.top
        val settingsRow = compose.onNode(hasText("Settings")).fetchSemanticsNode().boundsInRoot.top
        assertTrue(message < settingsRow)
    }

    @Test
    fun launchingClearsQuery() {
        val calendar = entry("Calendar")
        show(listOf(calendar, entry("Camera"), entry("Clock")) + numbered(10))
        type("Calandar")
        pressEnter()
        assertEquals(listOf(calendar), launched)
        assertEquals("", queryText())
        assertTrue(indicator().startsWith("1 / "))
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
    fun enterOnExactSettingsOpensSettings() {
        show(calendarApps())
        type("settings")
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
    fun pagingStillWorksWithQuery() {
        show(numbered())
        type("App")
        val total = pageCount()
        assertTrue(total >= 2)
        tapBottom()
        assertEquals("2 / $total", indicator())
        assertEquals(1, flips)
    }

    @Test
    fun swipeStillWorksWithQuery() {
        show(numbered())
        type("App")
        val total = pageCount()
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput { swipeUp() }
        settle()
        assertEquals("2 / $total", indicator())
        assertEquals(1, flips)
    }

    @Test
    fun invertedTapZonesStillWorkWithQuery() {
        show(numbered(), LauncherSettings(invertTapZones = true))
        type("App")
        val total = pageCount()
        tapTop()
        assertEquals("2 / $total", indicator())
        assertEquals(1, flips)
    }

    @Test
    fun blankQueryRestoresList() {
        show(numbered())
        val total = pageCount()
        type("x")
        clearQuery()
        assertTrue(exists("App 00"))
        assertEquals("1 / $total", indicator())
    }

    @Test
    fun replacingQueryRefilters() {
        show(calendarApps())
        type("Calandar")
        replaceQuery("Clock")
        assertTrue(exists("Clock"))
        assertFalse(exists("Calendar"))
    }
}
