package com.elvisgastelum.einklauncher.ui.permissions

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PermissionExplanationScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var backCalls = 0
    private val opened = mutableListOf<OptInService>()
    private var openResult = true

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    private fun show(service: OptInService) {
        compose.setContent {
            EInkTheme {
                PermissionExplanationScreen(
                    service = service,
                    onBack = { backCalls++ },
                    openSettings = {
                        opened += it
                        openResult
                    },
                )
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

    private fun click(text: String) {
        compose.onNode(clickable(text)).performClick()
        settle()
    }

    private fun assertAllSections(title: String, bodies: List<String>, open: String) {
        compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()
        val headings = listOf("Why it is needed", "What it reads", "What it never reads", "Allow restricted settings")
        headings.forEachIndexed { index, heading ->
            compose.onNode(hasText(title)).assertIsDisplayed()
            compose.onNode(hasText(heading) and !hasClickAction()).assertIsDisplayed()
            compose.onNode(hasText(bodies[index], substring = true)).assertIsDisplayed()
            compose.onNode(clickable(open)).assertIsDisplayed()
            if (index < headings.lastIndex) click("Next")
        }
    }

    @Test
    fun notificationVariantShowsEverySection() {
        show(OptInService.NOTIFICATION_LISTENER)
        assertAllSections(
            "Notification access",
            listOf(
                "shows how many notifications",
                "Only which app posted a notification",
                "Titles, text, senders, images",
                "Open the menu (three dots)",
            ),
            "Open notification access settings",
        )
    }

    @Test
    fun accessibilityVariantShowsEverySection() {
        show(OptInService.ACCESSIBILITY)
        assertAllSections(
            "Accessibility service",
            listOf(
                "open recent apps, lock the screen",
                "Nothing. It only performs",
                "What is on screen, what you type",
                "Open the menu (three dots)",
            ),
            "Open accessibility settings",
        )
    }

    @Test
    fun openRowPassesTheMatchingService() {
        show(OptInService.NOTIFICATION_LISTENER)
        click("Open notification access settings")
        assertEquals(listOf(OptInService.NOTIFICATION_LISTENER), opened)
    }

    @Test
    fun openRowPassesTheAccessibilityService() {
        show(OptInService.ACCESSIBILITY)
        click("Open accessibility settings")
        assertEquals(listOf(OptInService.ACCESSIBILITY), opened)
    }

    @Test
    fun backCallsOnBack() {
        show(OptInService.ACCESSIBILITY)
        click("Back")
        assertEquals(1, backCalls)
    }

    @Test
    fun unavailableMessageAppearsWhenSettingsCannotOpen() {
        openResult = false
        show(OptInService.NOTIFICATION_LISTENER)
        assertTrue(
            compose.onAllNodes(hasText("This device has no settings screen", substring = true))
                .fetchSemanticsNodes().isEmpty(),
        )
        click("Open notification access settings")
        compose.onNode(hasText("This device has no settings screen for this. Open Settings and search for it."))
            .assertIsDisplayed()
    }

    @Test
    fun settingsIntentActionsPerVariant() {
        val notification = settingsIntent(OptInService.NOTIFICATION_LISTENER)
        val accessibility = settingsIntent(OptInService.ACCESSIBILITY)
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, notification.action)
        assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS, accessibility.action)
        assertTrue(notification.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(accessibility.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun openServiceSettingsReturnsFalseWhenNoActivityResolves() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).checkActivities(true)
        OptInService.entries.forEach { assertFalse(openServiceSettings(app, it)) }
    }
}
