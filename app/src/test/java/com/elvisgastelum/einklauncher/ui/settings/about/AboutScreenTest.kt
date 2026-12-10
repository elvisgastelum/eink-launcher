package com.elvisgastelum.einklauncher.ui.settings.about

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_SCREEN_TAG
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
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
@Config(sdk = [35])
class AboutScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository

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
                SettingsNavigation(repository = repository, settings = settings, apps = emptyList(), onClose = { })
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

    /** Pages the settings list forward until [text] shows (like SettingsScreenTest.reveal). */
    private fun reveal(text: String) {
        while (existsClickable("Previous")) click("Previous")
        var guard = 0
        while (!exists(text) && existsClickable("Next") && guard++ < 10) click("Next")
    }

    private fun openAbout() {
        reveal("About & licences")
        click("About & licences")
        compose.onNodeWithTag(ABOUT_SCREEN_TAG).assertIsDisplayed()
    }

    private fun openLicence(label: String) {
        while (existsClickable("Previous")) click("Previous")
        var guard = 0
        while (!exists(label) && existsClickable("Next") && guard++ < 10) click("Next")
        click(label)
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

    private fun assertMainListsAllFourLicences(size: TextSize) {
        show(size)
        openAbout()
        val found = mutableSetOf<String>()
        while (existsClickable("Previous")) click("Previous")
        var guard = 0
        while (guard++ < 10) {
            licences.forEach { (label, _) -> if (existsClickable(label)) found += label }
            if (!existsClickable("Next")) break
            click("Next")
        }
        assertEquals("labels at $size", licences.map { it.first }.toSet(), found)
    }

    @Test
    fun mainViewListsAllFourLicences() = assertMainListsAllFourLicences(TextSize.S)

    @Test
    fun mainViewListsAllFourLicencesAtLargestSize() = assertMainListsAllFourLicences(TextSize.XL)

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
            if (!existsClickable("Next")) break
            click("Next")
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
}
