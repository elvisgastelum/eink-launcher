package com.elvisgastelum.einklauncher.ui.settings.about

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class AboutScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository

    private var doubleTaps = 0
    private var leftToRight = 0
    private var rightToLeft = 0

    private val licences = listOf(
        "Apache-2.0 (this app)" to "Apache-2.0.txt",
        "Inter font (OFL)" to "inter-OFL.txt",
        "Public Sans font (OFL)" to "public-sans-OFL.txt",
        "Atkinson Hyperlegible font (OFL)" to "atkinson-hyperlegible-OFL.txt",
    )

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

    private fun show(textSize: TextSize = TextSize.DEFAULT) {
        compose.setContent {
            // Mirrors LauncherNavHost: the host's handler is composed before settings.
            BackHandler { }
            val settings by repository.settings.collectAsState(LauncherSettings(textSize = textSize))
            EInkTheme(theme = settings.theme, typeface = settings.typeface, textSize = textSize) {
                ProvideLauncherGestures(
                    LauncherGestureActions(
                        onSwipeLeftToRight = { leftToRight++ },
                        onSwipeRightToLeft = { rightToLeft++ },
                        onDoubleTap = { doubleTaps++ },
                    ),
                ) {
                    PopUpHost {
                        SettingsNavigation(repository = repository, settings = settings, apps = emptyList(), onClose = { })
                    }
                }
            }
        }
        settle()
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun clickable(text: String) = hasText(text, substring = true) and hasClickAction()

    private fun exists(text: String) =
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun existsClickable(text: String) =
        compose.onAllNodes(clickable(text)).fetchSemanticsNodes().isNotEmpty()

    private fun click(text: String) {
        compose.onNode(clickable(text)).performClick()
        settle()
    }

    /** Pages the settings list (swipe and page dots) until [text] shows (like SettingsScreenTest.reveal). */
    private fun reveal(text: String) {
        compose.revealOnPagedScreen(::settle) { exists(text) }
    }

    private fun openAbout() {
        reveal("About & licences")
        click("About & licences")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
    }

    private fun px(dp: Int): Float = with(compose.density) { dp.dp.toPx() }

    private fun dotCount(): Int = compose.onAllNodesWithTag("pageDots").fetchSemanticsNodes().size

    private fun hasDot(index: Int) = compose.onAllNodesWithTag("pageDot:$index").fetchSemanticsNodes().isNotEmpty()

    private fun swipeUp() {
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            val start = Offset(px(120), px(400))
            swipe(start, start + Offset(0f, -px(120)), durationMillis = 200)
        }
        settle()
    }

    private fun swipeSideways(leftToRight: Boolean) {
        compose.onNodeWithTag("pagedScreen").performTouchInput {
            val start = Offset(px(if (leftToRight) 60 else 240), px(580))
            swipe(start, start + Offset(px(if (leftToRight) 120 else -120), 0f), durationMillis = 200)
        }
        settle()
    }

    /** Double taps at [at] (relative to the node tagged [tag]), a spot with no clickable row. */
    private fun doubleTapEmptySpace(tag: String, at: Offset? = null) {
        compose.onNodeWithTag(tag).performTouchInput { doubleClick(at ?: Offset(px(120), px(560))) }
        settle()
    }

    /** Opens [label] from the About main list, swiping up to its page first when needed. */
    private fun openLicence(label: String) {
        var guard = 0
        while (!existsClickable(label) && dotCount() > 0 && guard++ < 10) swipeUp()
        click(label)
    }

    private fun assertNoOldPagingControls() {
        val indicator = Regex("""\d+ / \d+""")
        assertFalse(exists("Previous"))
        assertFalse(exists("Next"))
        val texts = compose.onAllNodes(hasText("")).fetchSemanticsNodes().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        }
        assertTrue("old indicator in $texts", texts.none { indicator.containsMatchIn(it) })
    }

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun assetText(file: String): String =
        ApplicationProvider.getApplicationContext<Context>().assets.open("licenses/$file")
            .bufferedReader().use { it.readText() }

    private fun pageSlice(): String =
        compose.onNodeWithTag(LICENCE_PAGE_TEXT_TAG).fetchSemanticsNode().config.getOrNull(LicencePageSlice)!!

    private fun pageOverflowed(): Boolean =
        compose.onNodeWithTag(LICENCE_PAGE_TEXT_TAG).fetchSemanticsNode().config.getOrNull(LicencePageOverflow)!!

    @Test
    fun showsVersionAndPrivacyStatements() {
        show()
        openAbout()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
        compose.onNode(hasText("Version $version")).assertIsDisplayed()
        compose.onNode(hasText("No network access", substring = true)).assertIsDisplayed()
        compose.onNode(hasText("No analytics or crash reporting", substring = true)).assertIsDisplayed()
    }

    @Test
    fun apacheAssetIsAByteCopyOfTheRootLicence() {
        val root = listOf(File("../LICENSE"), File("LICENSE")).first { it.isFile }
        val asset = File("src/main/assets/licenses/Apache-2.0.txt").takeIf { it.isFile }
            ?: File("app/src/main/assets/licenses/Apache-2.0.txt")
        assertTrue(asset.isFile)
        assertTrue(root.readBytes().contentEquals(asset.readBytes()))
        assertEquals(root.readText(), assetText("Apache-2.0.txt"))
    }

    private fun assertMainListsPrivacyAndAllFourLicences(size: TextSize) {
        show(size)
        openAbout()
        val found = mutableSetOf<String>()
        var guard = 0
        while (guard++ < 10) {
            (listOf("Privacy") + licences.map { it.first }).forEach { if (existsClickable(it)) found += it }
            if (!hasDot(guard)) break
            swipeUp()
        }
        assertEquals("labels at $size", (listOf("Privacy") + licences.map { it.first }).toSet(), found)
    }

    @Test
    fun mainViewListsPrivacyAndAllFourLicences() = assertMainListsPrivacyAndAllFourLicences(TextSize.S)

    @Test
    fun mainViewListsPrivacyAndAllFourLicencesAtLargestSize() =
        assertMainListsPrivacyAndAllFourLicences(TextSize.XL)

    private fun assertPrivacyFullyReachable(size: TextSize) {
        show(size)
        openAbout()
        openLicence("Privacy")
        val area = compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG)
        val collected = StringBuilder()
        var pages = 0
        while (true) {
            area.assertIsDisplayed()
            assertFalse("clipped line on page $pages of privacy", pageOverflowed())
            collected.append(pageSlice())
            pages++
            if (!hasDot(pages)) break
            swipeUp()
            assertTrue("runaway paging in privacy", pages < 500)
        }
        val text = collected.toString()
        assertEquals("privacy text at $size", PRIVACY_TEXT, text)
        listOf(
            "No network access",
            "No analytics",
            "only to know which apps have notifications and how many",
            "only for Recent apps, Lock screen and the notifications panel",
            "reads no screen content",
        ).forEach { assertTrue("missing '$it'", text.contains(it)) }
    }

    @Test
    fun privacyIsFullyReachableAtDefaultSize() = assertPrivacyFullyReachable(TextSize.DEFAULT)

    @Test
    fun privacyIsFullyReachableAtLargestSize() = assertPrivacyFullyReachable(TextSize.XL)

    @Test
    fun backFromPrivacyReturnsToAboutMainWithNoOldPagingControls() {
        show()
        openAbout()
        openLicence("Privacy")
        compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG).assertIsDisplayed()
        assertNoOldPagingControls()
        click("Back")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertTrue(exists("No network access"))
        assertTrue(existsClickable("Privacy"))
    }

    private fun readAll(label: String, file: String, requirePaging: Boolean) {
        openLicence(label)
        val area = compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG)
        val collected = StringBuilder()
        var pages = 0
        while (true) {
            area.assertIsDisplayed()
            assertFalse("clipped line on page $pages of $file", pageOverflowed())
            collected.append(pageSlice())
            pages++
            if (!hasDot(pages)) break
            swipeUp()
            assertTrue("runaway paging in $file", pages < 500)
        }
        if (requirePaging) assertTrue("expected more than one page for $file", pages > 1)
        assertEquals("text of $file", assetText(file), collected.toString())
        click("Back")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun everyLicenceIsFullyReachableAtDefaultSize() {
        show()
        openAbout()
        licences.forEach { (label, file) -> readAll(label, file, requirePaging = file == "Apache-2.0.txt") }
    }

    @Test
    fun everyLicenceIsFullyReachableAtLargestSize() {
        show(TextSize.XL)
        openAbout()
        licences.forEach { (label, file) -> readAll(label, file, requirePaging = true) }
    }

    @Test
    fun backStepsLicenceToAboutToSettings() {
        show()
        openAbout()
        openLicence("Inter font (OFL)")
        compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG).assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertTrue(exists("Apache-2.0 (this app)"))
        assertTrue(compose.onAllNodes(hasText("No network access", substring = true)).fetchSemanticsNodes().isNotEmpty())
        pressBack()
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun onScreenBackInLicenceReturnsToAboutMain() {
        show()
        openAbout()
        openLicence("Apache-2.0 (this app)")
        click("Back")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertTrue(exists("Apache-2.0 (this app)"))
    }

    @Test
    fun mainViewHasNoPreviousNextOrIndicator() {
        show()
        openAbout()
        assertNoOldPagingControls()
    }

    @Test
    fun licenceViewHasNoPreviousNextOrIndicatorAndShowsDots() {
        show()
        openAbout()
        openLicence("Apache-2.0 (this app)")
        assertNoOldPagingControls()
        assertEquals(1, dotCount())
        assertTrue(hasDot(0))
        assertTrue(hasDot(1))
        assertTrue(Regex("""Page 1 of \d+""").matches(dotDescription(0)))
        swipeUp()
        assertNoOldPagingControls()
        assertTrue(Regex("""Page 2 of \d+""").matches(dotDescription(1)))
    }

    @Test
    fun tappingADotJumpsToThatPage() {
        show()
        openAbout()
        openLicence("Apache-2.0 (this app)")
        val first = pageSlice()
        compose.onNodeWithTag("pageDot:1").performClick()
        settle()
        assertFalse(first == pageSlice())
        compose.onNodeWithTag("pageDot:0").performClick()
        settle()
        assertEquals(first, pageSlice())
    }

    @Test
    fun gesturesReachTheProvidedActionsOnTheMainView() {
        show()
        openAbout()
        doubleTapEmptySpace("pagedScreen")
        assertEquals(1, doubleTaps)
        swipeSideways(leftToRight = true)
        assertEquals(1, leftToRight)
        assertEquals(0, rightToLeft)
        swipeSideways(leftToRight = false)
        assertEquals(1, rightToLeft)
        assertEquals(1, leftToRight)
        assertEquals(1, doubleTaps)
    }

    @Test
    fun gesturesReachTheProvidedActionsOnAnOpenLicence() {
        show()
        openAbout()
        openLicence("Inter font (OFL)")
        doubleTapEmptySpace(LICENCE_TEXT_AREA_TAG, Offset(px(120), px(100)))
        assertEquals(1, doubleTaps)
        swipeSideways(leftToRight = true)
        assertEquals(1, leftToRight)
        assertEquals(0, rightToLeft)
        swipeSideways(leftToRight = false)
        assertEquals(1, rightToLeft)
        assertEquals(1, leftToRight)
        assertEquals(1, doubleTaps)
    }

    @Test
    fun backActionStepsLicenceToMainToSettings() {
        show()
        openAbout()
        openLicence("Inter font (OFL)")
        click("Back")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertTrue(exists("Apache-2.0 (this app)"))
        click("Back")
        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertIsDisplayed()
    }

    private fun dotDescription(index: Int): String =
        compose.onNodeWithTag("pageDot:$index").fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull().orEmpty()
}
