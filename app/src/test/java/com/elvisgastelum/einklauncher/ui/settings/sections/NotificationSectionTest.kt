package com.elvisgastelum.einklauncher.ui.settings.sections

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.LauncherSettings
import com.elvisgastelum.einklauncher.data.settings.SettingsDataStore
import com.elvisgastelum.einklauncher.data.settings.SettingsRepository
import com.elvisgastelum.einklauncher.ui.permissions.PERMISSION_EXPLANATION_TAG
import com.elvisgastelum.einklauncher.ui.components.PopUpHost
import com.elvisgastelum.einklauncher.ui.settings.SettingsNavigation
import com.elvisgastelum.einklauncher.ui.settings.revealOnPagedScreen
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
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
class NotificationSectionTest {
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
    }

    @After
    fun tearDown() {
        runBlocking { job.cancelAndJoin() }
    }

    private fun show() {
        compose.setContent {
            BackHandler { }
            val settings by repository.settings.collectAsState(LauncherSettings())
            EInkTheme(theme = settings.theme, typeface = settings.typeface, textSize = settings.textSize) {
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
        settle()
        reveal("Notifications")
        compose.onAllNodes(hasText("Notifications") and hasClickAction()).onFirst().performClick()
        settle()
    }

    private fun settle() {
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun current() = runBlocking { repository.settings.first() }

    private fun await(condition: (LauncherSettings) -> Boolean) {
        val deadline = System.currentTimeMillis() + 5000
        while (!condition(current()) && System.currentTimeMillis() < deadline) Thread.sleep(20)
        settle()
        settle()
    }

    private fun clickable(text: String) = hasText(text) and hasClickAction()

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** The row [name] showing [value] below it, in one node. */
    private fun shows(name: String, value: String) = hasText(name) and hasText(value)

    private fun reveal(text: String) = compose.revealOnPagedScreen(::settle) { exists(text) }

    private fun tap(prefix: String, condition: (LauncherSettings) -> Boolean) {
        reveal(prefix)
        compose.onNode(clickable(prefix)).performClick()
        await(condition)
    }

    @Test
    fun countToggleFlipsAndPersistsWithoutTouchingBadges() {
        show()
        reveal("Count on home")
        compose.onNode(shows("Count on home", "On")).assertIsDisplayed()
        assertTrue(current().showNotificationCount)
        tap("Count on home") { !it.showNotificationCount }
        compose.onNode(shows("Count on home", "Off")).assertIsDisplayed()
        assertFalse(current().showNotificationCount)
        assertTrue(current().showNotificationBadges)
        tap("Count on home") { it.showNotificationCount }
        assertTrue(current().showNotificationCount)
    }

    @Test
    fun badgesToggleFlipsAndPersistsWithoutTouchingCount() {
        show()
        tap("Badges on favorites") { !it.showNotificationBadges }
        compose.onNode(shows("Badges on favorites", "Off")).assertIsDisplayed()
        assertFalse(current().showNotificationBadges)
        assertTrue(current().showNotificationCount)
        tap("Badges on favorites") { it.showNotificationBadges }
        assertTrue(current().showNotificationBadges)
    }

    @Test
    fun accessRowIsOffByDefaultAndOnAfterGrantAndResume() {
        show()
        reveal("Notification access")
        compose.onNode(shows("Notification access", "Off")).assertIsDisplayed()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkg = context.packageName
        Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            "$pkg/com.elvisgastelum.einklauncher.notifications.LauncherNotificationListener",
        )
        compose.runOnUiThread {
            compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        }
        settle()
        reveal("Notification access")
        compose.onNode(shows("Notification access", "On")).assertIsDisplayed()
    }

    @Test
    fun accessRowOpensTheExplanationPageAndBackReturns() {
        show()
        reveal("Notification access")
        compose.onNode(clickable("Notification access")).performClick()
        settle()
        compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()
        compose.onNode(clickable("Back")).performClick()
        settle()
        assertEquals(0, compose.onAllNodes(hasText("", substring = true) and androidx.compose.ui.test.hasTestTag(PERMISSION_EXPLANATION_TAG)).fetchSemanticsNodes().size)
        reveal("Notification access")
        compose.onNode(clickable("Notification access")).assertIsDisplayed()
    }
}
