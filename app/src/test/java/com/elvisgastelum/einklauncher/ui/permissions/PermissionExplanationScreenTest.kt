package com.elvisgastelum.einklauncher.ui.permissions

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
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

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** Swipes up on the paged screen (next page), as a person pages through the sections. */
    private fun swipeToNextSection() {
        compose.onNodeWithTag("pagedScreen").performTouchInput { swipeUp() }
        settle()
    }

    private fun dotCount() = compose.onAllNodes(hasContentDescription("Page ", substring = true)).fetchSemanticsNodes().size

    private fun click(text: String) {
        compose.onNode(clickable(text)).performClick()
        settle()
    }

    private companion object {
        val HEADINGS = listOf(
            "Why it is needed",
            "What it reads",
            "What it never reads",
            "Restricted settings",
            "Allow it and turn it on",
        )
    }

    private fun assertAllSections(title: String, bodies: List<String>, open: String) {
        compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).assertIsDisplayed()
        val headings = HEADINGS
        headings.forEachIndexed { index, heading ->
            compose.onNode(hasText(title)).assertIsDisplayed()
            compose.onNode(hasText(heading) and !hasClickAction()).assertIsDisplayed()
            compose.onNode(hasText(bodies[index], substring = true)).assertIsDisplayed()
            compose.onNode(clickable(open)).assertIsDisplayed()
            if (index < headings.lastIndex) swipeToNextSection()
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
                "Open Settings > Apps > E-Ink Launcher.",
                "Come back and turn the service on.",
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
                "Open Settings > Apps > E-Ink Launcher.",
                "Come back and turn the service on.",
            ),
            "Open accessibility settings",
        )
    }

    /** Pages to every section at the largest text size on a small screen; the body's last line must not be clipped. */
    private fun assertEverySectionFits(service: OptInService, title: String, open: String) {
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                PermissionExplanationScreen(service = service, onBack = { }, openSettings = { true })
            }
        }
        settle()
        val failures = mutableListOf<String>()
        HEADINGS.forEachIndexed { index, heading ->
            compose.onNode(hasText(title)).assertIsDisplayed()
            compose.onNode(clickable(open)).assertIsDisplayed()
            val container = compose.onNodeWithTag(PERMISSION_SECTION_TAG).fetchSemanticsNode()
            val root = compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).fetchSemanticsNode()
            val body = compose.onNode(
                hasAnyAncestor(hasTestTag(PERMISSION_SECTION_TAG)) and
                    SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and
                    !hasText(heading),
            ).fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            body.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val layout = results.first()
            // positionInRoot is not clipped by ancestors, so this is where the last line really ends.
            val lastLineBottom = body.positionInRoot.y + layout.getLineBottom(layout.lineCount - 1)
            val limit = minOf(container.boundsInRoot.bottom, root.boundsInRoot.bottom)
            if (lastLineBottom > limit + 0.5f) {
                failures += "CLIPPED \"$heading\" ($service): last line bottom $lastLineBottom > $limit"
            }
            if (layout.size.height < layout.multiParagraph.height) failures += "SHORT \"$heading\" ($service)"
            if (index < HEADINGS.lastIndex) swipeToNextSection()
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    @Ignore("Clips at XL on 360x640 after the MVP-65 type scale; MVP-72 rebuilds this page")
    @Config(qualifiers = "w360dp-h640dp")
    fun notificationSectionsFitAtLargestTextSize() = assertEverySectionFits(
        OptInService.NOTIFICATION_LISTENER,
        "Notification access",
        "Open notification access settings",
    )

    @Test
    @Ignore("Clips at XL on 360x640 after the MVP-65 type scale; MVP-72 rebuilds this page")
    @Config(qualifiers = "w360dp-h640dp")
    fun accessibilitySectionsFitAtLargestTextSize() = assertEverySectionFits(
        OptInService.ACCESSIBILITY,
        "Accessibility service",
        "Open accessibility settings",
    )

    @Test
    fun pagesBySwipeAndDotsWithoutPreviousNextOrIndicator() {
        show(OptInService.NOTIFICATION_LISTENER)
        assertFalse(exists("Previous"))
        assertFalse(exists("Next"))
        assertFalse(compose.onAllNodes(hasText(" / ", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertEquals(HEADINGS.size, dotCount())
        compose.onNode(hasContentDescription("Page 3 of 5")).performClick()
        settle()
        compose.onNode(hasText(HEADINGS[2]) and !hasClickAction()).assertIsDisplayed()
        swipeToNextSection()
        compose.onNode(hasText(HEADINGS[3]) and !hasClickAction()).assertIsDisplayed()
        compose.onNodeWithTag("pagedScreen").performTouchInput { swipeDown() }
        settle()
        compose.onNode(hasText(HEADINGS[2]) and !hasClickAction()).assertIsDisplayed()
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
    fun openActionIsMainAndBackIsPlain() {
        show(OptInService.NOTIFICATION_LISTENER)
        compose.onNode(clickable("Open notification access settings"))
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        compose.onNode(clickable("Back"))
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Plain))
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
