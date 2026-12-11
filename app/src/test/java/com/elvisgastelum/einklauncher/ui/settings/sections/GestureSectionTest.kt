package com.elvisgastelum.einklauncher.ui.settings.sections

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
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
class GestureSectionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val tmp = TemporaryFolder()

    private val job = Job()
    private lateinit var repository: SettingsRepository

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        repository = SettingsRepository(
            SettingsDataStore.create(CoroutineScope(Dispatchers.IO + job), File(tmp.root, "settings.preferences_pb")),
        )
        compose.setContent {
            BackHandler { }
            val settings by repository.settings.collectAsState(LauncherSettings())
            EInkTheme {
                SettingsNavigation(repository = repository, settings = settings, apps = emptyList(), onClose = { })
            }
        }
        settle()
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun exists(text: String, substring: Boolean = false) =
        compose.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()

    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    @Test
    fun threeGestureRowsShowTheirDefaultActions() {
        listOf("Double tap: Refresh screen", "Swipe left to right: Search", "Swipe right to left: App list").forEach {
            reveal(it)
            assertTrue("missing row $it", exists(it))
            assertTrue(compose.onAllNodes(hasText(it) and hasClickAction()).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test
    fun thereIsNoRowForLongPressAndTheHomeButtonRowIsOnlyTheHomeSectionOne() {
        // Page through the whole list: no row mentions long press, and the home button appears once, from the home section.
        compose.revealOnPagedScreen(::settle) { exists("Long", substring = true) }
        assertFalse(exists("Long", substring = true))
        val homeButtonRows = {
            compose.onAllNodes(hasText("Home button", substring = true)).fetchSemanticsNodes().size
        }
        compose.revealOnPagedScreen(::settle) { exists("Home button", substring = true) }
        assertEquals(1, homeButtonRows())
    }
}
