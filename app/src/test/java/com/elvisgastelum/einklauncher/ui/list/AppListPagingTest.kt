package com.elvisgastelum.einklauncher.ui.list

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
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
class AppListPagingTest {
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

    private fun app(index: Int): AppEntry {
        val name = "App %02d".format(index)
        return AppEntry(AppKey("com.example.app$index/.Main", 0), label = name, isSystemApp = false, isHidden = false)
    }

    private fun apps(count: Int = 40) = List(count, ::app)

    private fun show(
        apps: List<AppEntry> = apps(),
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

    private fun indicator(): String =
        compose.onNodeWithTag(APP_LIST_PAGE_INDICATOR_TAG).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString("")

    private fun pageCount(): Int = indicator().substringAfter("/").trim().toInt()

    private fun exists(text: String): Boolean =
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun rowsOnFirstPage(): Int =
        compose.onAllNodes(hasText("App ", substring = true)).fetchSemanticsNodes().size

    private fun tapBottom() {
        compose.onNodeWithTag(APP_LIST_TAP_ZONE_BOTTOM_TAG).performClick()
        settle()
    }

    private fun tapTop() {
        compose.onNodeWithTag(APP_LIST_TAP_ZONE_TOP_TAG).performClick()
        settle()
    }

    private fun swipePage(gesture: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput(gesture)
        settle()
    }

    private fun goToLastPage() {
        val last = pageCount()
        repeat(last - 1) { tapBottom() }
        assertEquals("$last / $last", indicator())
    }

    @Test
    fun firstPageShowsOnlyItsOwnRows() {
        show()
        val total = pageCount()
        assertTrue(total >= 2)
        assertEquals("1 / $total", indicator())
        assertTrue(exists("App 00"))
        val rows = rowsOnFirstPage()
        assertTrue(rows >= 1)
        assertFalse(exists("App %02d".format(rows)))
        assertFalse(exists("App 39"))
        assertFalse(exists("Settings"))
    }

    @Test
    fun swipesFlipOnePageEach() {
        show()
        val total = pageCount()
        swipePage { swipeUp() }
        assertEquals("2 / $total", indicator())
        assertEquals(1, flips)
        swipePage { swipeDown() }
        assertEquals("1 / $total", indicator())
        assertEquals(2, flips)
        swipePage { swipeLeft() }
        assertEquals("2 / $total", indicator())
        assertEquals(3, flips)
        swipePage { swipeRight() }
        assertEquals("1 / $total", indicator())
        assertEquals(4, flips)
    }

    @Test
    fun previousOnFirstPageDoesNothing() {
        show()
        val total = pageCount()
        swipePage { swipeDown() }
        swipePage { swipeRight() }
        tapTop()
        assertEquals("1 / $total", indicator())
        assertEquals(0, flips)
    }

    @Test
    fun nextOnLastPageDoesNothing() {
        show()
        val total = pageCount()
        goToLastPage()
        assertEquals(total - 1, flips)
        tapBottom()
        swipePage { swipeUp() }
        swipePage { swipeLeft() }
        assertEquals("$total / $total", indicator())
        assertEquals(total - 1, flips)
    }

    @Test
    fun defaultTapZonesBottomNextTopPrevious() {
        show()
        val total = pageCount()
        tapBottom()
        assertEquals("2 / $total", indicator())
        assertEquals(1, flips)
        tapTop()
        assertEquals("1 / $total", indicator())
        assertEquals(2, flips)
    }

    @Test
    fun invertedTapZonesSwapHalves() {
        show(settings = LauncherSettings(invertTapZones = true))
        val total = pageCount()
        tapTop()
        assertEquals("2 / $total", indicator())
        assertEquals(1, flips)
        tapBottom()
        assertEquals("1 / $total", indicator())
        assertEquals(2, flips)
    }

    @Test
    fun lastPageEndsWithSettingsRow() {
        var current by mutableStateOf(apps())
        compose.setContent { EInkTheme { list(current, LauncherSettings()) } }
        settle()
        // Size the list so the last page holds apps and Settings, whatever rows fit above the search field.
        val rows = rowsOnFirstPage()
        current = apps(2 * rows - 1)
        settle()
        goToLastPage()
        compose.onNodeWithText("Settings").performClick()
        settle()
        assertEquals(1, settingsOpened)
        assertTrue(exists(app(2 * rows - 2).label))
    }

    @Test
    fun launchingWithoutQueryKeepsPage() {
        show()
        tapBottom()
        val label = "App %02d".format(rowsOnFirstPage())
        compose.onNodeWithText(label).performClick()
        settle()
        assertEquals(1, launched.size)
        assertTrue(indicator().startsWith("2 / "))
        assertEquals(1, flips)
    }

    @Test
    fun appRowTapAndLongPress() {
        show()
        compose.onNodeWithText("App 00").performClick()
        settle()
        assertEquals(listOf(app(0)), launched)
        compose.onNodeWithText("App 01").performTouchInput { longClick() }
        settle()
        assertEquals(listOf(app(1)), longPressed)
        assertEquals(0, flips)
    }

    @Test
    fun pageClampsWhenAppsShrink() {
        var current by mutableStateOf(apps())
        compose.setContent { EInkTheme { list(current, LauncherSettings()) } }
        settle()
        val rows = rowsOnFirstPage()
        val total = pageCount()
        goToLastPage()
        current = apps(20)
        settle()
        val expected = (20 + 1 + rows - 1) / rows
        assertTrue(expected < total)
        assertEquals("$expected / $expected", indicator())
        assertTrue(exists("Settings"))
        assertEquals(total - 1, flips)
    }

    @Test
    fun pageClampsWhenRowCountChanges() {
        var height by mutableStateOf(300.dp)
        compose.setContent {
            EInkTheme { Box(Modifier.height(height)) { list(apps(), LauncherSettings()) } }
        }
        settle()
        val total = pageCount()
        goToLastPage()
        val flipsBefore = flips
        height = 600.dp
        settle()
        val newTotal = pageCount()
        assertTrue(newTotal < total)
        assertEquals("$newTotal / $newTotal", indicator())
        assertEquals(flipsBefore, flips)
    }

    @Test
    fun firstFrameAlreadyShowsFinalIndicator() {
        compose.setContent { EInkTheme { list(apps(), LauncherSettings()) } }
        compose.mainClock.advanceTimeByFrame()
        val firstFrame = indicator()
        settle()
        assertEquals(indicator(), firstFrame)
        assertTrue(firstFrame.startsWith("1 / "))
        assertTrue(pageCount() >= 2)
    }

    @Test
    fun probesAreNotInSemanticsTree() {
        show()
        assertEquals(0, compose.onAllNodesWithText("Ag").fetchSemanticsNodes().size)
    }

    @Test
    fun restoredPageSurvivesEmptyAppsWhileLoading() {
        var current by mutableStateOf(apps())
        val tester = StateRestorationTester(compose)
        tester.setContent { EInkTheme { list(current, LauncherSettings()) } }
        settle()
        val total = pageCount()
        tapBottom()
        assertEquals("2 / $total", indicator())
        current = emptyList()
        settle()
        tester.emulateSavedInstanceStateRestore()
        settle()
        current = apps()
        settle()
        assertEquals("2 / $total", indicator())
    }

    @Test
    fun twoFlipsBeforeRecompositionAreTwoChanges() {
        show()
        val total = pageCount()
        compose.onNodeWithTag(APP_LIST_TAP_ZONE_BOTTOM_TAG).performClick()
        compose.onNodeWithTag(APP_LIST_TAP_ZONE_BOTTOM_TAG).performClick()
        settle()
        assertEquals("3 / $total", indicator())
        assertEquals(2, flips)
    }

    @Test
    fun pageSurvivesRecreation() {
        val tester = StateRestorationTester(compose)
        tester.setContent { EInkTheme { list(apps(), LauncherSettings()) } }
        settle()
        val total = pageCount()
        tapBottom()
        assertEquals("2 / $total", indicator())
        tester.emulateSavedInstanceStateRestore()
        settle()
        assertEquals("2 / $total", indicator())
        assertTrue(compose.onAllNodes(hasTestTag(APP_LIST_PAGE_TAG)).fetchSemanticsNodes().isNotEmpty())
    }
}
