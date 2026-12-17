package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.DeviceNameSource
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.lan.FakeLanSharing
import com.elvisgastelum.einklauncher.ui.lan.LAN_SHARING_TAG
import com.elvisgastelum.einklauncher.ui.lan.LocalLanSharing
import com.elvisgastelum.einklauncher.ui.settings.SETTINGS_ROWS_TAG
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
class LanSectionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository
    private val lan = FakeLanSharing()
    private var phoneName: String? = "Hibreak S"

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
            DeviceNameSource { phoneName },
        )
    }

    @After
    fun tearDown() {
        lan.close()
        runBlocking { job.cancelAndJoin() }
    }

    private fun show() {
        compose.setContent {
            BackHandler { }
            StoredSettings(repository) { settings ->
                EInkTheme(theme = settings.theme, typeface = settings.typeface, textSize = settings.textSize) {
                    CompositionLocalProvider(LocalLanSharing provides lan.deps) {
                        PopUpHost {
                            SettingsNavigation(
                                repository = repository,
                                settings = settings,
                                apps = emptyList(),
                                onClose = { },
                                sections = defaultSettingsSections,
                            )
                        }
                    }
                }
            }
        }
        compose.settleUntilSettingsShow(::settle)
        reveal("LAN sharing")
        compose.onAllNodes(hasText("LAN sharing") and hasClickAction()).onFirst().performClick()
        settle()
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun clickable(text: String) = hasText(text) and hasClickAction()

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** The row [name] showing [value] below it, in one node. */
    private fun shows(name: String, value: String) = hasText(name) and hasText(value)

    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    private fun screenShown() = compose.onAllNodes(hasTestTag(LAN_SHARING_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun openSharing() {
        reveal("LAN sharing")
        compose.onNode(clickable("LAN sharing")).performClick()
        settle()
        compose.onNodeWithTag(LAN_SHARING_TAG).assertIsDisplayed()
    }

    @Test
    fun sectionShowsItsTitleAndBothRowsOffWithoutAccess() {
        lan.access = false
        show()
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
        compose.onNode(hasText("LAN sharing") and !hasAnyAncestor(hasTestTag(SETTINGS_ROWS_TAG))).assertIsDisplayed()
        reveal("Name")
        compose.onNode(clickable("Name")).assertIsDisplayed()
        compose.onNode(shows("LAN sharing", "Off")).assertIsDisplayed()
        reveal("All files access")
        compose.onNode(shows("All files access", "Off")).assertIsDisplayed()
    }

    @Test
    fun allFilesAccessRowReadsOnWhenAccessIsGranted() {
        lan.access = true
        show()
        reveal("All files access")
        compose.onNode(shows("All files access", "On")).assertIsDisplayed()
        // Sharing is off here, so the row reads Off.
        reveal("LAN sharing")
        compose.onNode(shows("LAN sharing", "Off")).assertIsDisplayed()
    }

    @Test
    fun lanSharingRowReadsOnWhileSharingRunsAndOffAfterItStops() {
        show()
        lan.controller.start()
        settle()
        reveal("LAN sharing")
        compose.onNode(shows("LAN sharing", "On")).assertIsDisplayed()
        lan.controller.stop()
        settle()
        reveal("LAN sharing")
        compose.onNode(shows("LAN sharing", "Off")).assertIsDisplayed()
    }

    @Test
    fun allFilesAccessRowReadsAgainOnResume() {
        lan.access = false
        show()
        reveal("All files access")
        compose.onNode(shows("All files access", "Off")).assertIsDisplayed()

        lan.access = true
        compose.runOnUiThread {
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        }
        settle()
        reveal("All files access")
        compose.onNode(shows("All files access", "On")).assertIsDisplayed()
    }

    @Test
    fun tappingLanSharingOpensTheScreenAndSystemBackReturnsToTheList() {
        show()
        openSharing()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
        assertFalse(screenShown())
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
        reveal("LAN sharing")
        compose.onNode(clickable("LAN sharing")).assertIsDisplayed()
    }

    @Test
    fun theScreensBackButtonReturnsToTheList() {
        show()
        openSharing()
        compose.onNode(clickable("Back")).performClick()
        settle()
        assertFalse(screenShown())
        compose.onNodeWithTag(SETTINGS_SECTION_SCREEN_TAG).assertIsDisplayed()
        reveal("LAN sharing")
        compose.onNode(clickable("LAN sharing")).assertIsDisplayed()
    }

    @Test
    fun leavingTheSubPageWhileSharingKeepsSharing() {
        show()
        openSharing()
        compose.onNodeWithText("Start sharing").performClick()
        settle()
        assertTrue(lan.server.isRunning)

        compose.onNode(clickable("Back")).performClick()
        settle()
        assertFalse(screenShown())
        assertTrue(lan.server.isRunning)
        assertEquals(0, lan.server.stops)
    }

    @Test
    fun tappingAllFilesAccessOpensAndroidsPageOnce() {
        show()
        reveal("All files access")
        compose.onNode(clickable("All files access")).performClick()
        settle()
        assertEquals(1, lan.accessPagesOpened)
        assertFalse(screenShown())
    }

    @Test
    fun nameRowReadsThePhonesNameByDefault() {
        show()
        reveal("Name")
        compose.onNode(shows("Name", "hibreak-s.local")).assertIsDisplayed()
    }

    @Test
    fun nameRowReadsEinkLauncherWhenThePhoneHasNoUsableName() {
        phoneName = null
        show()
        reveal("Name")
        compose.onNode(shows("Name", "eink-launcher.local")).assertIsDisplayed()
    }

    @Test
    fun nameRowReadsTheStoredNameAfterItChanges() {
        runBlocking { repository.setLanName("kitchen") }
        show()
        reveal("Name")
        compose.onNode(shows("Name", "kitchen.local")).assertIsDisplayed()
    }

    @Test
    fun tappingNameOpensTheNamePage() {
        show()
        reveal("Name")
        compose.onNode(clickable("Name")).performClick()
        settle()
        compose.onNodeWithText("The address your computer opens.").assertIsDisplayed()
    }
}
