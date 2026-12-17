package com.elvisgastelum.einklauncher.ui.settings.about

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.elvisgastelum.einklauncher.ui.gestures.LauncherGestureActions
import com.elvisgastelum.einklauncher.ui.gestures.ProvideLauncherGestures
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.paging.assertTextClearsPageDots
import com.elvisgastelum.einklauncher.ui.paging.goToPageWithDots
import com.elvisgastelum.einklauncher.ui.paging.hasPageDot
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SECTION_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.settings.StoredSettings
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.settings.settleUntilSettingsShow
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
import org.robolectric.annotation.GraphicsMode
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

    private val licences = listOf(
        "E-Ink Launcher \u00B7 Apache-2.0" to "Apache-2.0.txt",
        "Inter \u00B7 OFL" to "inter-OFL.txt",
        "Public Sans \u00B7 OFL" to "public-sans-OFL.txt",
        "Atkinson Hyperlegible \u00B7 OFL" to "atkinson-hyperlegible-OFL.txt",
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
            StoredSettings(repository) { settings ->
                EInkTheme(theme = settings.theme, typeface = settings.typeface, textSize = textSize) {
                    ProvideLauncherGestures(
                        LauncherGestureActions(
                            onDoubleTap = { doubleTaps++ },
                        ),
                    ) {
                        PopUpHost {
                            SettingsNavigation(repository = repository, settings = settings, apps = emptyList(), onClose = { })
                        }
                    }
                }
            }
        }
        compose.settleUntilSettingsShow(::settle)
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
        reveal("More")
        click("More")
        reveal("About & licences")
        click("About & licences")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
    }

    private fun px(dp: Int): Float = with(compose.density) { dp.dp.toPx() }

    private fun dotCount(): Int = if (compose.hasPageDots()) 1 else 0

    private fun hasDot(index: Int) = compose.hasPageDot(index)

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
        compose.onNode(hasText("E-Ink Launcher \u00B7 Version $version")).assertIsDisplayed()
        compose.onNode(
            hasText(
                "No internet access. LAN sharing uses your Wi-Fi only until you stop it or 30 minutes pass " +
                    "with no computer connected. No analytics or crash reporting.",
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun aboutPageHasTitleBackVersionLineAndSections() {
        show()
        openAbout()
        compose.onNode(hasText("About")).assertIsDisplayed()
        assertTrue(existsClickable("Back"))
        assertTrue(exists("E-Ink Launcher \u00B7 Version "))
        compose.onNode(hasText("READ")).assertIsDisplayed()
        // The Licences header is paged together with its first row; reveal it by paging.
        var guard = 0
        while (!exists("LICENCES") && dotCount() > 0 && guard++ < 10) swipeUp()
        assertTrue(exists("LICENCES"))
        assertTrue(existsClickable("E-Ink Launcher \u00B7 Apache-2.0"))
    }

    @Test
    fun tappingTheApacheRowOpensItsTextWithBackAtTheTop() {
        show()
        openAbout()
        openLicence("E-Ink Launcher \u00B7 Apache-2.0")
        compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG).assertIsDisplayed()
        assertTrue(exists("Apache-2.0 licence"))
        assertTrue(existsClickable("Back"))
    }

    /** Every text node in the About list area on the current page, with its bounds. */
    private fun listNodes() = compose.onAllNodes(
        hasAnyAncestor(hasTestTag(ABOUT_LIST_AREA_TAG)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
    ).fetchSemanticsNodes().map { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text } to node.boundsInRoot
    }

    /** Each text under [tag] (unmerged tree) with whether its layout overflowed its height, i.e. a line was cut. */
    private fun textOverflows(tag: String): List<Pair<String, Boolean>> = compose.onAllNodes(
        hasAnyAncestor(hasTestTag(tag)) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().map { node ->
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        layout.layoutInput.text.text to layout.didOverflowHeight
    }

    private fun assertListPagesFit(size: TextSize) {
        show(size)
        openAbout()
        var page = 0
        var seenRows = 0
        while (page < 10) {
            val nodes = listNodes()
            val texts = nodes.map { it.first }
            seenRows += nodes.size
            val overflows = textOverflows(ABOUT_LIST_AREA_TAG)
            assertTrue("no texts found at $size page $page", overflows.isNotEmpty())
            // A Column squeezes a row that does not fit, so a cut row is seen as a text with an overflowing layout.
            overflows.filter { it.second }.let { assertTrue("cut text ${it.map { t -> t.first }} at $size page $page", it.isEmpty()) }
            if ("READ" in texts) assertTrue("Privacy with READ at $size page $page", "Privacy" in texts)
            if ("LICENCES" in texts) {
                assertTrue("row with LICENCES at $size page $page", "E-Ink Launcher \u00B7 Apache-2.0" in texts)
            }
            page++
            if (!hasDot(page)) break
            swipeUp()
        }
        assertTrue("no rows found at $size", seenRows > 0)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun everyAboutPageFitsItsAreaAndKeepsHeadersWithTheirRowAtSmallestSize() = assertListPagesFit(TextSize.S)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun everyAboutPageFitsItsAreaAndKeepsHeadersWithTheirRowAtDefaultSize() = assertListPagesFit(TextSize.DEFAULT)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun everyAboutPageFitsItsAreaAndKeepsHeadersWithTheirRowAtLargestSize() = assertListPagesFit(TextSize.XL)

    @Test
    fun aboutRowsAreNotChoicesSoTheyCarryNoSelectedState() {
        show()
        openAbout()
        listOf("Privacy").forEach { label ->
            val node = compose.onNode(clickable(label)).fetchSemanticsNode()
            assertFalse("$label has Selected", node.config.contains(SemanticsProperties.Selected))
        }
        openLicenceRowSelectedCheck()
    }

    private fun openLicenceRowSelectedCheck() {
        val label = "E-Ink Launcher \u00B7 Apache-2.0"
        var guard = 0
        while (!existsClickable(label) && dotCount() > 0 && guard++ < 10) swipeUp()
        val node = compose.onNode(clickable(label)).fetchSemanticsNode()
        assertFalse("licence row has Selected", node.config.contains(SemanticsProperties.Selected))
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
            "on this phone only",
            "tasks",
            "never connects to the internet",
            "no analytics or crash reporting",
            "only while sharing is on, behind a PIN that changes every time",
            "It keeps running when the phone locks or you leave its screen",
            "It stops when you tap Stop sharing, after 30 minutes with no computer connected, or when the phone loses Wi-Fi.",
            "never uses mobile data",
            "The connection is not encrypted (plain HTTP), so share only on a Wi-Fi you trust.",
            "With the PIN, a computer can browse, download, upload, create folders, rename, move and delete files " +
                "anywhere in the phone's shared storage, see how many tasks are open and due today and how many " +
                "habits are left today, read, add, change and delete the tasks of Simple list, Shopping, " +
                "Checklist, To-do and Development projects, read, add, change and delete the epics of Development " +
                "projects and see their stats, and see each " +
                "habit's days and tick or untick its past days, and nothing else. Android's internet permission is there only so " +
                "the phone can accept these connections.",
            "All files access, which is off until you turn it on",
            "On Android 17 and later, Start sharing also asks for Android's Nearby devices permission",
            "only to know which apps have notifications and how many",
            "may ask for location access with Android's own dialog",
            "only to show the Wi-Fi network's name on that screen",
            "The launcher reads no location, and never stores or sends the name.",
        ).forEach { assertTrue("missing '$it'", text.contains(it)) }
    }

    @Test
    fun privacyIsFullyReachableAtDefaultSize() = assertPrivacyFullyReachable(TextSize.DEFAULT)

    @Test
    fun privacyIsFullyReachableAtLargestSize() = assertPrivacyFullyReachable(TextSize.XL)

    @Test
    fun privacyTextNamesNoDevice() {
        assertTrue(PRIVACY_TEXT.contains("answers for its name, such as e-ink.local, on that Wi-Fi."))
        assertFalse(PRIVACY_TEXT.contains("hibreak", ignoreCase = true))
    }

    @Test
    fun backFromPrivacyReturnsToAboutMainWithNoOldPagingControls() {
        show()
        openAbout()
        openLicence("Privacy")
        compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG).assertIsDisplayed()
        assertNoOldPagingControls()
        click("Back")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertTrue(exists("No internet access"))
        assertTrue(existsClickable("Privacy"))
    }

    /** Opens [label] from About and walks every page with the dots; on each, no text overlaps the dots. */
    private fun assertDocumentClearsTheDots(label: String, size: TextSize) {
        openLicence(label)
        assertTrue("$label at $size shows page dots", compose.hasPageDots())
        val pages = compose.pageDotsPosition().second
        assertTrue("$label at $size has at least two pages, not $pages", pages >= 2)
        repeat(pages) {
            compose.assertTextClearsPageDots()
            compose.tapPageDots(::settle)
        }
        click("Back")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
    }

    private fun assertDocumentsClearTheDots(size: TextSize) {
        show(size)
        openAbout()
        assertDocumentClearsTheDots("Privacy", size)
        assertDocumentClearsTheDots(licences.first().first, size)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun privacyAndLicenceTextClearThePageDotsAtSizeS() = assertDocumentsClearTheDots(TextSize.S)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun privacyAndLicenceTextClearThePageDotsAtSizeM() = assertDocumentsClearTheDots(TextSize.M)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun privacyAndLicenceTextClearThePageDotsAtSizeL() = assertDocumentsClearTheDots(TextSize.L)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun privacyAndLicenceTextClearThePageDotsAtSizeXL() = assertDocumentsClearTheDots(TextSize.XL)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    // The HiBreak S, where the phone check found page 3 running to 2 px from the dots.
    @Config(qualifiers = "w417dp-h762dp-276dpi")
    fun privacyPage3AtTextSizeMEndsClearOfThePageDots() {
        show(TextSize.M)
        openAbout()
        openLicence("Privacy")
        assertTrue("privacy shows page dots", compose.hasPageDots())
        assertTrue("privacy has at least 3 pages", compose.pageDotsPosition().second >= 3)
        compose.goToPageWithDots(2, ::settle)
        assertTrue("page 3 has text level with the dots", compose.assertTextClearsPageDots() > 0)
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
        openLicence("Inter \u00B7 OFL")
        compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG).assertIsDisplayed()
        pressBack()
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertTrue(exists("E-Ink Launcher \u00B7 Apache-2.0"))
        assertTrue(compose.onAllNodes(hasText("No internet access", substring = true)).fetchSemanticsNodes().isNotEmpty())
        pressBack()
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun onScreenBackInLicenceReturnsToAboutMain() {
        show()
        openAbout()
        openLicence("E-Ink Launcher \u00B7 Apache-2.0")
        click("Back")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertTrue(exists("E-Ink Launcher \u00B7 Apache-2.0"))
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
        openLicence("E-Ink Launcher \u00B7 Apache-2.0")
        assertNoOldPagingControls()
        assertEquals(1, dotCount())
        assertTrue(hasDot(0))
        assertTrue(hasDot(1))
        assertTrue(compose.pageDotsPosition().second > 1)
        assertEquals(0, compose.pageDotsPosition().first)
        swipeUp()
        assertNoOldPagingControls()
        assertEquals(1, compose.pageDotsPosition().first)
    }

    @Test
    fun tappingTheDotsOpensTheNextPage() {
        show()
        openAbout()
        openLicence("E-Ink Launcher \u00B7 Apache-2.0")
        val first = pageSlice()
        compose.tapPageDots(::settle)
        assertEquals(1, compose.pageDotsPosition().first)
        assertFalse(first == pageSlice())
        compose.goToPageWithDots(0, ::settle)
        assertEquals(first, pageSlice())
    }

    @Test
    fun gesturesReachTheProvidedActionsOnTheMainView() {
        show()
        openAbout()
        doubleTapEmptySpace("pagedScreen")
        assertEquals(1, doubleTaps)
        swipeSideways(leftToRight = false)
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertEquals(1, doubleTaps)
        swipeSideways(leftToRight = true)
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
        assertEquals(1, doubleTaps)
    }

    @Test
    fun gesturesReachTheProvidedActionsOnAnOpenLicence() {
        show()
        openAbout()
        openLicence("Inter \u00B7 OFL")
        doubleTapEmptySpace(LICENCE_TEXT_AREA_TAG, Offset(px(120), px(100)))
        assertEquals(1, doubleTaps)
        swipeSideways(leftToRight = false)
        compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG).assertIsDisplayed()
        assertEquals(1, doubleTaps)
        swipeSideways(leftToRight = true)
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(LICENCE_TEXT_AREA_TAG).assertDoesNotExist()
        assertEquals(1, doubleTaps)
    }

    @Test
    fun backActionStepsLicenceToMainToSettings() {
        show()
        openAbout()
        openLicence("Inter \u00B7 OFL")
        click("Back")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
        assertTrue(exists("E-Ink Launcher \u00B7 Apache-2.0"))
        click("Back")
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
    }

    @Test
    fun privacyTextMentionsNoAccessibilityServiceAndEndsWithNotificationAccess() {
        assertFalse(PRIVACY_TEXT.contains("accessibility", ignoreCase = true))
        assertFalse(PRIVACY_TEXT.contains("Recent apps"))
        assertFalse(PRIVACY_TEXT.contains("Lock screen"))
        assertTrue(
            PRIVACY_TEXT.endsWith(
                "Notification access is optional and off until you turn it on. It is used only to know which apps " +
                    "have notifications and how many. The launcher never reads a notification's title, text or " +
                    "contents, and keeps the count only in memory. Nothing it reads leaves the phone.",
            ),
        )
    }
}
