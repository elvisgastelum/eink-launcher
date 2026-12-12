package com.elvisgastelum.einklauncher.ui.permissions

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import com.elvisgastelum.einklauncher.R
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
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
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elvisgastelum.einklauncher.data.settings.TextSize
import com.elvisgastelum.einklauncher.ui.components.TextActionStyle
import com.elvisgastelum.einklauncher.ui.components.TextActionStyleKey
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.elvisgastelum.einklauncher.ui.paging.assertTextClearsPageDots
import com.elvisgastelum.einklauncher.ui.paging.goToPageWithDots
import com.elvisgastelum.einklauncher.ui.paging.hasPageDots
import com.elvisgastelum.einklauncher.ui.paging.tapPageDots
import com.elvisgastelum.einklauncher.ui.paging.pageDotsPosition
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

    /** The page count N, read from the "Page 1 of N" description (the dots show only a window of them). */
    private fun dotCount(): Int {
        return compose.pageDotsPosition().second
    }

    private fun click(text: String) {
        compose.onNode(clickable(text)).performClick()
        settle()
    }

    private companion object {
        val HEADINGS = listOf(
            "WHY IT IS NEEDED",
            "WHAT IT READS",
            "WHAT IT NEVER READS",
            "RESTRICTED SETTINGS",
            "ALLOW IT AND TURN IT ON",
        )
        const val OPEN = "Open settings"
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
                "Titles, text, senders, images or any other content. Nothing it reads leaves the phone; the app never " +
                    "connects to the internet.",
                "Open Settings > Apps > E-Ink Launcher.",
                "Come back and turn the service on.",
            ),
            OPEN,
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
                "What is on screen, what you type, or any app events. The app never connects to the internet.",
                "Open Settings > Apps > E-Ink Launcher.",
                "Come back and turn the service on.",
            ),
            OPEN,
        )
    }

    private fun fixed(text: String) = text.trim().split(Regex("\\s+")).joinToString(" ")

    private fun bodyIds(service: OptInService): List<Int> = listOf(
        if (service == OptInService.NOTIFICATION_LISTENER) R.string.permission_notification_why else R.string.permission_accessibility_why,
        if (service == OptInService.NOTIFICATION_LISTENER) R.string.permission_notification_reads else R.string.permission_accessibility_reads,
        if (service == OptInService.NOTIFICATION_LISTENER) R.string.permission_notification_never else R.string.permission_accessibility_never,
        R.string.permission_restricted_steps,
        R.string.permission_service_on_steps,
    )

    /** Pages to every section at the largest text size on a small screen; the body's last line must not be clipped. */
    private fun assertEverySectionFits(service: OptInService, title: String, open: String) {
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                PermissionExplanationScreen(service = service, onBack = { }, openSettings = { true })
            }
        }
        settle()
        val failures = mutableListOf<String>()
        val pageCount = dotCount()
        val slices = mutableListOf<Pair<String, String>>()
        repeat(pageCount) { index ->
            val headingNode = compose.onNode(
                hasAnyAncestor(hasTestTag(PERMISSION_SECTION_TAG)) and
                    SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
            ).fetchSemanticsNode()
            val heading = headingNode.config[SemanticsProperties.Text].joinToString("") { it.text }
            compose.onNode(hasText(title)).assertIsDisplayed()
            compose.onNode(clickable(open)).assertIsDisplayed()
            val container = compose.onNodeWithTag(PERMISSION_SECTION_TAG).fetchSemanticsNode()
            val root = compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).fetchSemanticsNode()
            val body = compose.onNode(
                hasAnyAncestor(hasTestTag(PERMISSION_SECTION_TAG)) and
                    SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and
                    !SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
            ).fetchSemanticsNode()
            slices += heading to body.config[SemanticsProperties.Text].joinToString("") { it.text }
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
            val button = compose.onNode(clickable(open)).fetchSemanticsNode()
            compose.onNode(clickable(open)).assertIsDisplayed()
            val buttonResults = mutableListOf<TextLayoutResult>()
            button.config.getOrElseNullable(SemanticsActions.GetTextLayoutResult) { null }?.action?.invoke(buttonResults)
            val buttonLayout = buttonResults.firstOrNull()
            if (buttonLayout == null) {
                failures += "NO TEXT LAYOUT for \"$open\" ($service) on \"$heading\""
            } else {
                // hasVisualOverflow is true for every node under Robolectric, so judge by the real signals.
                val tooWide = (0 until buttonLayout.lineCount).any { buttonLayout.getLineRight(it) > buttonLayout.size.width + 0.5f }
                val tooShort = buttonLayout.size.height < buttonLayout.multiParagraph.height
                if (tooWide || tooShort || buttonLayout.multiParagraph.didExceedMaxLines) {
                    failures += "OVERFLOW \"$open\" ($service) on \"$heading\": tooWide=$tooWide tooShort=$tooShort"
                }
                if ((0 until buttonLayout.lineCount).any { buttonLayout.isLineEllipsized(it) }) {
                    failures += "ELLIPSIZED \"$open\" ($service) on \"$heading\""
                }
            }
            if (button.boundsInRoot.bottom > root.boundsInRoot.bottom + 0.5f) {
                failures += "CUT OFF \"$open\" ($service) on \"$heading\": bottom ${button.boundsInRoot.bottom} > ${root.boundsInRoot.bottom}"
            }
            if (index < pageCount - 1) swipeToNextSection()
        }
        val expected = bodyIds(service).map { fixed(compose.activity.getString(it)) }
        HEADINGS.forEachIndexed { index, heading ->
            val joined = fixed(slices.filter { it.first == heading }.joinToString(" ") { it.second })
            if (slices.none { it.first == heading }) failures += "MISSING heading \"$heading\" ($service)"
            else if (joined != expected[index]) failures += "LOST OR DUPLICATED text under \"$heading\" ($service): \"$joined\" != \"${expected[index]}\""
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun sectionTextEndsClearOfThePageDotsOnEveryPageAtEveryTextSize() {
        var size by mutableStateOf(TextSize.S)
        var service by mutableStateOf(OptInService.NOTIFICATION_LISTENER)
        compose.setContent {
            EInkTheme(textSize = size) {
                PermissionExplanationScreen(service = service, onBack = { }, openSettings = { true })
            }
        }
        settle()
        for (current in OptInService.entries) for (currentSize in TextSize.entries) {
            service = current
            size = currentSize
            settle()
            assertTrue("$current at $currentSize shows page dots", compose.hasPageDots())
            compose.goToPageWithDots(0, ::settle)
            val pages = dotCount()
            assertTrue("$current at $currentSize has at least two pages, not $pages", pages >= 2)
            repeat(pages) {
                compose.assertTextClearsPageDots()
                compose.tapPageDots(::settle)
            }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun notificationSectionsFitAtLargestTextSize() = assertEverySectionFits(
        OptInService.NOTIFICATION_LISTENER,
        "Notification access",
        OPEN,
    )

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun accessibilitySectionsFitAtLargestTextSize() = assertEverySectionFits(
        OptInService.ACCESSIBILITY,
        "Accessibility service",
        OPEN,
    )

    @Test
    // 312 dp keeps the text area at 280 dp (the 360 dp screen used to lose 48 dp to the page dots),
    // so "WHAT IT READS" still spills onto a second page now that the dots sit inside the margin.
    @Config(qualifiers = "w312dp-h640dp")
    fun longSectionContinuesOnTheNextPageUnderTheSameHeading() {
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                PermissionExplanationScreen(service = OptInService.NOTIFICATION_LISTENER, onBack = { }, openSettings = { true })
            }
        }
        settle()
        val pageCount = dotCount()
        assertTrue("pages $pageCount", pageCount > HEADINGS.size)
        val headings = (0 until pageCount).map { index ->
            val node = compose.onNode(
                hasAnyAncestor(hasTestTag(PERMISSION_SECTION_TAG)) and
                    SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
            ).fetchSemanticsNode()
            node.config[SemanticsProperties.Text].joinToString("") { it.text }.also {
                if (index < pageCount - 1) swipeToNextSection()
            }
        }
        val first = headings.indexOf("WHAT IT READS")
        assertTrue("headings $headings", first >= 0 && headings[first + 1] == "WHAT IT READS")
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun pageKeepsItsSectionWhenTheUnavailableHintAppears() {
        compose.setContent {
            EInkTheme(textSize = TextSize.XL) {
                PermissionExplanationScreen(service = OptInService.NOTIFICATION_LISTENER, onBack = { }, openSettings = { false })
            }
        }
        settle()
        repeat(dotCount() - 1) { swipeToNextSection() }
        val headingMatcher = hasAnyAncestor(hasTestTag(PERMISSION_SECTION_TAG)) and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onNode(headingMatcher).assert(hasText("ALLOW IT AND TURN IT ON"))
        val pagesBefore = dotCount()
        click(OPEN)
        // The hint takes room from the paged area, so the sections re-split into more pages.
        assertTrue("the hint did not re-split the pages", dotCount() > pagesBefore)
        compose.onNode(headingMatcher).assert(hasText("ALLOW IT AND TURN IT ON"))
        val body = compose.onNode(
            hasAnyAncestor(hasTestTag(PERMISSION_SECTION_TAG)) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and
                !SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
        ).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
        val full = compose.activity.getString(R.string.permission_service_on_steps)
        assertTrue("\"$body\" is not part of \"$full\"", fixed(full).contains(fixed(body)))
    }

    @Test
    fun pagesBySwipeAndDotsWithoutPreviousNextOrIndicator() {
        show(OptInService.NOTIFICATION_LISTENER)
        assertFalse(exists("Previous"))
        assertFalse(exists("Next"))
        assertFalse(compose.onAllNodes(hasText(" / ", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertEquals(HEADINGS.size, dotCount())
        compose.goToPageWithDots(2, ::settle)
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
        click(OPEN)
        assertEquals(listOf(OptInService.NOTIFICATION_LISTENER), opened)
    }

    @Test
    fun openRowPassesTheAccessibilityService() {
        show(OptInService.ACCESSIBILITY)
        click(OPEN)
        assertEquals(listOf(OptInService.ACCESSIBILITY), opened)
    }

    @Test
    fun openActionIsMainAndBackIsPlain() {
        show(OptInService.NOTIFICATION_LISTENER)
        compose.onNode(clickable(OPEN))
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        compose.onNode(clickable("Back"))
            .assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Plain))
    }

    private fun assertOpenIsMainAtTheBottomCentre() {
        val root = compose.onNodeWithTag(PERMISSION_EXPLANATION_TAG).fetchSemanticsNode().boundsInRoot
        val section = compose.onNodeWithTag(PERMISSION_SECTION_TAG).fetchSemanticsNode().boundsInRoot
        val node = compose.onNode(clickable(OPEN))
        node.assert(SemanticsMatcher.expectValue(TextActionStyleKey, TextActionStyle.Main))
        val bounds = node.fetchSemanticsNode().boundsInRoot
        val dp = compose.onNode(clickable(OPEN)).fetchSemanticsNode().layoutInfo.density.density
        assertEquals("centre x", (root.left + root.right) / 2f, (bounds.left + bounds.right) / 2f, dp)
        assertTrue("bottom ${bounds.bottom} vs root ${root.bottom}", bounds.bottom <= root.bottom + 0.5f)
        assertTrue("bottom ${bounds.bottom} within 17dp of ${root.bottom}", bounds.bottom >= root.bottom - 17f * dp)
        assertTrue("top ${bounds.top} below section ${section.bottom}", bounds.top >= section.bottom - 0.5f)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun openSettingsIsMainAtTheBottomCentre() {
        show(OptInService.NOTIFICATION_LISTENER)
        assertOpenIsMainAtTheBottomCentre()
        repeat(HEADINGS.size - 1) { swipeToNextSection() }
        compose.onNode(hasText(HEADINGS.last()) and !hasClickAction()).assertIsDisplayed()
        assertOpenIsMainAtTheBottomCentre()
    }

    @Test
    fun sectionHeadingIsAnUppercaseHeaderAboveTheBody() {
        show(OptInService.NOTIFICATION_LISTENER)
        val heading = compose.onNode(hasText("WHY IT IS NEEDED") and !hasClickAction())
        heading.assertIsDisplayed()
        heading.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        heading.assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Why it is needed")))
        val node = heading.fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertEquals(16.sp, results.first().layoutInput.style.fontSize)
        val body = compose.onNode(hasText("shows how many notifications", substring = true)).fetchSemanticsNode()
        assertTrue(
            "body top ${body.boundsInRoot.top} below heading bottom ${node.boundsInRoot.bottom}",
            body.boundsInRoot.top >= node.boundsInRoot.bottom - 0.5f,
        )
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
        click(OPEN)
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
