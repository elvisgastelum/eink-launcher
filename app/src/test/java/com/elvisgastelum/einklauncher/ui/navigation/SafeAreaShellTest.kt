package com.elvisgastelum.einklauncher.ui.navigation

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.domain.model.AppEntry
import com.elvisgastelum.einklauncher.domain.model.AppKey
import com.elvisgastelum.einklauncher.ui.actions.ACTION_SHEET_TAG
import com.elvisgastelum.einklauncher.ui.components.POP_UP_TAG
import com.elvisgastelum.einklauncher.ui.components.POP_UP_VEIL_TAG
import com.elvisgastelum.einklauncher.ui.home.HOME_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.home.HOME_SHARING_SIGN_TAG
import com.elvisgastelum.einklauncher.ui.lan.FakeLanSharing
import com.elvisgastelum.einklauncher.ui.lan.LocalLanSharing
import com.elvisgastelum.einklauncher.ui.list.APP_LIST_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.paging.PAGE_DOTS_TAG
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.shownPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.search.SEARCH_FIELD_TAG
import com.elvisgastelum.einklauncher.data.tasks.TasksRepository
import com.elvisgastelum.einklauncher.ui.tasks.testTasksRepository
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** The app shell pads every screen once by the safe area; overlays still cover the whole window. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class SafeAreaShellTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository
    private lateinit var tasksRepository: TasksRepository
    private lateinit var navigator: LauncherNavigator
    private var composeView: View? = null

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false)
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        tasksRepository = testTasksRepository(job, tmp.root)
        navigator = LauncherNavigator(SavedStateHandle())
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun key(name: String) = AppKey("com.example.$name/.Main", 0)

    private fun app(name: String, label: String = "App $name") =
        AppEntry(key(name), label = label, isSystemApp = false, isHidden = false)

    private fun show(apps: List<AppEntry>, favorites: List<AppKey>, lan: FakeLanSharing? = null) {
        compose.setContent {
            composeView = LocalView.current
            val host = @Composable {
                EInkTheme {
                    LauncherNavHost(
                        navigator = navigator,
                        settings = LauncherSettings(firstRunDone = true),
                        apps = apps,
                        favorites = favorites,
                        repository = repository,
                        tasksRepository = tasksRepository,
                        onLaunch = {},
                        onRefreshEvent = {},
                        onFlash = {},
                    )
                }
            }
            if (lan == null) host() else CompositionLocalProvider(LocalLanSharing provides lan.deps) { host() }
        }
        settle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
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
        val insets = WindowInsetsCompat.Builder()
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
            .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(composeView!!, insets) }
        settle()
    }

    private fun hiBreak(imeBottom: Int = 0) =
        dispatch(statusTop = 60, gestureBottom = 55, gestureSides = 51, imeBottom = imeBottom)

    /** Pixel distances of the node from the root's (left, top, right, bottom) edges. */
    private fun offsets(tag: String): List<Int> {
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val node = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        return with(compose.density) {
            listOf(
                (node.left - root.left).roundToPx(),
                (node.top - root.top).roundToPx(),
                (root.right - node.right).roundToPx(),
                (root.bottom - node.bottom).roundToPx(),
            )
        }
    }

    /** Pixel (left, top) of the first text node showing [text], relative to the root. */
    private fun textBounds(text: String): List<Int> {
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val node = compose.onAllNodesWithText(text).onFirst().getUnclippedBoundsInRoot()
        return with(compose.density) { listOf((node.left - root.left).roundToPx(), (node.top - root.top).roundToPx()) }
    }

    /** Home's page dots: what they say, such as "Page 2 of 3", and the pages whose dots are drawn. */
    private fun homePageDots(): Pair<String, List<Int>> {
        val strip = compose.onAllNodes(hasTestTag(PAGE_DOTS_TAG) and hasAnyAncestor(hasTestTag(HOME_SCREEN_TAG)))
            .fetchSemanticsNodes()
            .single()
        return strip.config[SemanticsProperties.ContentDescription].single() to compose.shownPageDots()
    }

    /** The favorites home shows on its current page, top to bottom. */
    private fun homeFavorites(): List<String> =
        compose.onAllNodes(hasText("Fav ", substring = true) and hasAnyAncestor(hasTestTag(HOME_SCREEN_TAG)))
            .fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].joinToString { it.text } }

    private fun showHome() = show(listOf(app("a"), app("b"), app("c")), listOf(key("a"), key("b")))

    @Test
    fun `home sits inside the status bar and the bottom gesture strip but not the side gesture zones`() {
        showHome()
        hiBreak()
        assertEquals(listOf(0, 60, 0, 55), offsets(HOME_SCREEN_TAG))
    }

    @Test
    fun `a three-button navigation bar is cleared`() {
        showHome()
        dispatch(statusTop = 60, navBottom = 126)
        assertEquals(126, offsets(HOME_SCREEN_TAG)[3])
    }

    @Test
    fun `left and right margins are equal`() {
        showHome()
        dispatch(statusTop = 60, cutoutLeft = 80, navRight = 40, gestureBottom = 55)
        val offsets = offsets(HOME_SCREEN_TAG)
        assertEquals(80, offsets[0])
        assertEquals(80, offsets[2])
    }

    @Test
    fun `content moves by each inset exactly once`() {
        val letters = ('A'..'Z').toList()
        val apps = letters.flatMap { letter -> (1..3).map { app("$letter$it", "$letter app $it") } }
        show(apps, apps.take(2).map { it.key })
        dispatch()
        val homeBase = textBounds("A app 1")
        dispatch(statusTop = 60, cutoutLeft = 80, gestureBottom = 55, gestureSides = 51)
        val homeMoved = textBounds("A app 1")
        assertEquals(80, homeMoved[0] - homeBase[0])
        assertEquals(60, homeMoved[1] - homeBase[1])

        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeLeft() }
        settle()
        dispatch()
        val listBase = textBounds("A app 1")
        dispatch(statusTop = 60, cutoutLeft = 80, gestureBottom = 55, gestureSides = 51)
        val listMoved = textBounds("A app 1")
        assertEquals(80, listMoved[0] - listBase[0])
        assertEquals(60, listMoved[1] - listBase[1])
    }

    @Test
    fun `the app list and its search field sit above the keyboard`() {
        showHome()
        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeLeft() }
        settle()
        hiBreak(imeBottom = 300)
        val list = offsets(APP_LIST_SCREEN_TAG)
        assertEquals(60, list[1])
        assertEquals(300, list[3])
        // The field is the list's first child: the list's bottom padding keeps it and every row above the keyboard.
        val field = offsets(SEARCH_FIELD_TAG)
        assertTrue("search field ends ${field[3]} px above the bottom", field[3] >= 300)
    }

    @Test
    fun `home keeps its pages and favorites while the rename sheet has the keyboard up`() {
        val apps = (1..20).map { app("F%02d".format(it), "Fav %02d".format(it)) }
        show(apps, apps.map { it.key })
        hiBreak()
        compose.tapPageDots(::settle)
        val dots = homePageDots()
        val shown = homeFavorites()
        val (page, count) = compose.pageDotsPosition()
        assertTrue("home has more than one page: $dots", count > 1)
        assertEquals("home shows its second page: $dots", 1, page)

        navigator.openActions(apps.first { it.label == shown.first() }.key)
        settle()
        compose.onNodeWithText("Rename").performClick()
        settle()
        hiBreak(imeBottom = 300)
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val field = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        val fieldGap = with(compose.density) { (root.bottom - field.bottom).roundToPx() }
        assertTrue("rename field ends $fieldGap px above the bottom", fieldGap >= 300)
        assertEquals(dots, homePageDots())
        assertEquals(shown, homeFavorites())
        assertEquals(55, offsets(HOME_SCREEN_TAG)[3])

        navigator.closeActions()
        settle()
        hiBreak()
        assertEquals(dots, homePageDots())
        assertEquals(shown, homeFavorites())
    }

    @Test
    fun `home keeps its pages, favorites and sharing sign while the rename sheet has the keyboard up`() {
        val lan = FakeLanSharing()
        try {
            lan.controller.start()
            val apps = (1..20).map { app("F%02d".format(it), "Fav %02d".format(it)) }
            show(apps, apps.map { it.key }, lan)
            hiBreak()
            // Like the test above, read home only after a page tap: bottom-anchored placements (the footer, the
            // sign) reach the semantics tree a pass after the insets change in this harness.
            compose.tapPageDots(::settle)
            val dots = homePageDots()
            val shown = homeFavorites()
            val (page, count) = compose.pageDotsPosition()
            assertTrue("home has more than one page: $dots", count > 1)
            assertEquals("home shows its second page: $dots", 1, page)
            compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).assertIsDisplayed()
            val sign = compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).getUnclippedBoundsInRoot()
            val home = compose.onNodeWithTag(HOME_SCREEN_TAG).getUnclippedBoundsInRoot()
            assertTrue("the sign $sign is inside home $home", sign.top >= home.top && sign.bottom <= home.bottom)

            navigator.openActions(apps.first { it.label == shown.first() }.key)
            settle()
            compose.onNodeWithText("Rename").performClick()
            settle()
            hiBreak(imeBottom = 300)
            val root = compose.onRoot().getUnclippedBoundsInRoot()
            val field = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
            val fieldGap = with(compose.density) { (root.bottom - field.bottom).roundToPx() }
            assertTrue("rename field ends $fieldGap px above the bottom", fieldGap >= 300)
            assertEquals(dots, homePageDots())
            assertEquals(shown, homeFavorites())
            assertEquals(55, offsets(HOME_SCREEN_TAG)[3])
            assertEquals("the sign stays put under the keyboard", sign, compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).getUnclippedBoundsInRoot())

            navigator.closeActions()
            settle()
            hiBreak()
            assertEquals(dots, homePageDots())
            assertEquals(shown, homeFavorites())
            assertEquals("and after it closes", sign, compose.onNodeWithTag(HOME_SHARING_SIGN_TAG).getUnclippedBoundsInRoot())
        } finally {
            lan.close()
        }
    }

    @Test
    fun `the app menu still covers the whole screen`() {
        showHome()
        hiBreak()
        navigator.openActions(key("a"))
        settle()
        assertEquals(listOf(0, 0, 0, 0), offsets(ACTION_SHEET_TAG))
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val cancel = compose.onNodeWithText("Cancel").getUnclippedBoundsInRoot()
        val gap = with(compose.density) { (root.bottom - cancel.bottom).roundToPx() }
        assertTrue("last action ends $gap px above the bottom", gap >= 55)
    }

    /** Opens settings from home, opens its Display section and taps its "Text size" row, which opens the choice pop-up. */
    private fun openTextSizePopUp() {
        showHome()
        hiBreak()
        navigator.openSettings()
        repeat(4) { settle() }
        compose.onNode(hasText("Display") and hasClickAction()).performClick()
        repeat(2) { settle() }
        compose.onNode(hasText("Text size") and hasClickAction()).performClick()
        repeat(2) { settle() }
    }

    @Test
    fun `the choice pop-up covers the whole screen`() {
        openTextSizePopUp()
        assertEquals(listOf(0, 0, 0, 0), offsets(POP_UP_VEIL_TAG))
        val box = offsets(POP_UP_TAG)
        assertTrue("pop-up top ${box[1]} px below the root top", box[1] >= 60)
        assertTrue("pop-up bottom ${box[3]} px above the root bottom", box[3] >= 55)
    }

    @Test
    fun `a pop-up closes when the screen changes`() {
        openTextSizePopUp()
        compose.onNodeWithTag(POP_UP_TAG).assertExists()
        navigator.back()
        // One frame is enough: the pop-up is never drawn over the new screen.
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag(POP_UP_TAG).assertDoesNotExist()
    }

    @Test
    fun `page dots and the index sit at the right edge of the safe area`() {
        val letters = ('A'..'Z').toList()
        val apps = letters.flatMap { letter -> (1..3).map { app("$letter$it", "$letter app $it") } }
        show(apps, apps.take(20).map { it.key })
        hiBreak()
        assertEquals(0, offsets(PAGE_DOTS_TAG)[2])

        compose.onNodeWithTag(HOME_SCREEN_TAG).performTouchInput { swipeLeft() }
        settle()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val letter = compose.onNode(hasContentDescription("Jump to letter A")).getUnclippedBoundsInRoot()
        with(compose.density) {
            assertEquals(0, (root.right - letter.right).roundToPx())
            val top = (letter.top - root.top).roundToPx()
            assertTrue("index top $top", top >= 60)
        }
        val list = offsets(APP_LIST_SCREEN_TAG)
        assertEquals(0, list[0])
        assertEquals(55, list[3])
    }
}
