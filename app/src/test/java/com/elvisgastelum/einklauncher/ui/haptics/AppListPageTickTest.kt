package com.elvisgastelum.einklauncher.ui.haptics

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.HapticFeedback
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_PAGE_TAG
import com.elvisgastelum.einklauncher.ui.list.AppListScreen
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One page tick for each page change the user makes on the app list, none for the pages the list moves to itself. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class AppListPageTickTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = RecordingHaptics()
    private val light = pageTickFeedback(HapticFeedback.LIGHT)!!

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    private fun app(index: Int): AppEntry {
        val name = "App %02d".format(index)
        return AppEntry(AppKey("com.example.app$index/.Main", 0), label = name, isSystemApp = false, isHidden = false)
    }

    private fun apps(count: Int = 40) = List(count, ::app)

    /** Eight apps per letter A..H, labelled "Ax 00", "Ax 01", ... so the index has several letters. */
    private fun lettered(): List<AppEntry> = ('A'..'H').flatMap { letter ->
        List(8) { n ->
            val label = "${letter}x %02d".format(n)
            AppEntry(AppKey("com.example.$letter$n/.Main", 0), label = label, isSystemApp = false, isHidden = false)
        }
    }

    /** Shows the list; the setting is left unprovided (the default) when [strength] is null. */
    private fun show(apps: List<AppEntry> = apps(), strength: HapticFeedback? = null) {
        compose.setContent { EInkTheme { list(apps, strength) } }
        settle()
    }

    @Composable
    private fun list(apps: List<AppEntry>, strength: HapticFeedback?) {
        val provided = buildList<ProvidedValue<*>> {
            add(LocalHaptics provides haptics)
            if (strength != null) add(LocalHapticFeedbackSetting provides strength)
        }.toTypedArray()
        CompositionLocalProvider(*provided) {
            ProvideLauncherGestures(LauncherGestureActions()) {
                AppListScreen(
                    apps = apps,
                    settings = LauncherSettings(),
                    onLaunch = {},
                    onLongPress = {},
                    onOpenSettings = {},
                    onPageFlip = {},
                    focusSearch = false,
                    onSearchFocused = {},
                    onClose = {},
                )
            }
        }
    }

    private fun settle() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    private fun exists(text: String): Boolean = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** Labels of the app rows on screen matching [pattern], in display order. */
    private fun shownLabels(pattern: Regex = Regex("App \\d\\d")): List<String> =
        compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
            .filter { pattern.matches(it) }
            .distinct()
            .sorted()

    private fun pagesFor(count: Int, rows: Int) = (count + 1 + rows - 1) / rows

    private fun swipePage(gesture: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag(APP_LIST_PAGE_TAG).performTouchInput(gesture)
        settle()
    }

    private fun swipeNext() = swipePage { swipeUp() }

    private fun goToLastPage(count: Int, rows: Int) {
        repeat(pagesFor(count, rows) - 1) { swipeNext() }
    }

    private fun tapLetter(letter: Char) {
        val centre = compose.onNodeWithContentDescription("Jump to letter $letter").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { click(centre) }
        settle()
    }

    private fun typeQuery(query: String) {
        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput(query)
        settle()
    }

    @Test
    fun swipeToTheNextPageTicksOnceAndBackTicksOnce() {
        show()
        val first = shownLabels()
        swipeNext()
        assertFalse(exists("App 00"))
        assertEquals(listOf(light), haptics.performed)
        swipePage { swipeDown() }
        assertEquals(first, shownLabels())
        assertEquals(listOf(light, light), haptics.performed)
    }

    @Test
    fun tappingThePageDotsTicksOncePerChange() {
        show()
        typeQuery("App")
        compose.tapPageDots(::settle)
        assertEquals(listOf(light), haptics.performed)
        compose.tapPageDots(::settle)
        assertEquals(listOf(light, light), haptics.performed)
    }

    @Test
    fun tappingALetterOnAnotherPageTicksOnce() {
        show(lettered())
        tapLetter('H')
        assertFalse(exists("Ax 00"))
        assertEquals(listOf(light), haptics.performed)
    }

    @Test
    fun tappingALetterOnTheCurrentPageDoesNotTick() {
        show(lettered())
        tapLetter('A')
        assertTrue(exists("Ax 00"))
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun openingTheListDoesNotTick() {
        show()
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun swipingUpOnTheLastPageDoesNotTick() {
        show()
        val rows = shownLabels().size
        goToLastPage(40, rows)
        haptics.performed.clear()
        swipeNext()
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun theListClampingToFewerPagesDoesNotTick() {
        var current by mutableStateOf(apps())
        compose.setContent { EInkTheme { list(current, null) } }
        settle()
        val rows = shownLabels().size
        goToLastPage(40, rows)
        haptics.performed.clear()
        current = apps(20)
        settle()
        assertTrue(pagesFor(20, rows) < pagesFor(40, rows))
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun typingAQueryThatResetsThePageDoesNotTick() {
        show()
        swipeNext()
        haptics.performed.clear()
        typeQuery("App")
        assertTrue(exists("App 00"))
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun offStillSwipesButPerformsNothing() {
        show(strength = HapticFeedback.OFF)
        swipeNext()
        assertFalse(exists("App 00"))
        assertEquals(emptyList<Int>(), haptics.performed)
    }

    @Test
    fun strongSwipePerformsTheStrongTick() {
        show(strength = HapticFeedback.STRONG)
        swipeNext()
        assertFalse(exists("App 00"))
        assertEquals(listOf(pageTickFeedback(HapticFeedback.STRONG)), haptics.performed)
    }
}
