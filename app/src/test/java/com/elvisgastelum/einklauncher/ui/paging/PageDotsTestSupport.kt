package com.elvisgastelum.einklauncher.ui.paging

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/*
 * Shared helpers for the page dots. The strip tagged PAGE_DOTS_TAG holds one tap band per shown dot and says the open
 * page as "Page n of N". Each band opens its own dot's page and is spoken "Page k of N". The drawn dots are tagged
 * pageDotTag.
 */

private val PAGE_DESCRIPTION = Regex("""^Page (\d+) of (\d+)$""")
private const val PAGE_DOT_PREFIX = "pageDot:"

private val isPageDot = SemanticsMatcher("a drawn page dot") { node ->
    node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(PAGE_DOT_PREFIX) == true
}

private fun SemanticsNode.pageDotIndex(): Int =
    config[SemanticsProperties.TestTag].removePrefix(PAGE_DOT_PREFIX).toInt()

/** Whether the page dots are shown. */
internal fun SemanticsNodeInteractionsProvider.hasPageDots(): Boolean =
    onAllNodesWithTag(PAGE_DOTS_TAG).fetchSemanticsNodes().isNotEmpty()

/** The current page (0-based) and the page count, as the dots say them; (0, 1) when no dots are shown. */
internal fun SemanticsNodeInteractionsProvider.pageDotsPosition(): Pair<Int, Int> {
    val strip = onAllNodesWithTag(PAGE_DOTS_TAG).fetchSemanticsNodes().firstOrNull() ?: return 0 to 1
    val description = strip.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull().orEmpty()
    val match = PAGE_DESCRIPTION.find(description) ?: error("The page dots say \"$description\", not \"Page n of N\"")
    return (match.groupValues[1].toInt() - 1) to match.groupValues[2].toInt()
}

/** Asserts the dots say [page] (0-based) of [count] is shown. */
internal fun SemanticsNodeInteractionsProvider.assertPageDotsShow(page: Int, count: Int) {
    assertEquals("page and page count the dots say", page to count, pageDotsPosition())
}

/** The pages whose dots are drawn, in order: all of them, or the window around the current page. */
internal fun SemanticsNodeInteractionsProvider.shownPageDots(): List<Int> =
    onAllNodes(isPageDot, useUnmergedTree = true).fetchSemanticsNodes().map { it.pageDotIndex() }.sorted()

/** Whether the dot for the 0-based [page] is drawn. */
internal fun SemanticsNodeInteractionsProvider.hasPageDot(page: Int): Boolean =
    onAllNodesWithTag(pageDotTag(page), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

/**
 * Taps the drawn dot of the 0-based [page] at its centre, as a finger does, then runs [settle]; the dot must be shown.
 */
internal fun SemanticsNodeInteractionsProvider.tapPageDot(page: Int, settle: () -> Unit) {
    val dots = onAllNodesWithTag(pageDotTag(page), useUnmergedTree = true)
    assertTrue("the dot of page $page is shown", dots.fetchSemanticsNodes().isNotEmpty())
    val dotCentre = dots.onFirst().fetchSemanticsNode().boundsInRoot.center
    val stripTopLeft = onNodeWithTag(PAGE_DOTS_TAG).fetchSemanticsNode().boundsInRoot.topLeft
    onNodeWithTag(PAGE_DOTS_TAG).performTouchInput { click(dotCentre - stripTopLeft) }
    settle()
}

/**
 * Taps the dot of the page after the current one, then runs [settle]; on the last page it taps the first dot shown (the
 * first page's when every dot is shown). Each dot opens its own page.
 */
internal fun SemanticsNodeInteractionsProvider.tapPageDots(settle: () -> Unit) {
    val (page, count) = pageDotsPosition()
    tapPageDot(if (page + 1 < count) page + 1 else shownPageDots().first(), settle)
}

/**
 * Opens the page the way a person does with the dots: taps its dot, or, when only a window of dots is shown and the
 * page is outside it, the shown dot closest to it until its dot shows; then asserts it is open.
 */
internal fun SemanticsNodeInteractionsProvider.goToPageWithDots(page: Int, settle: () -> Unit) {
    val count = pageDotsPosition().second
    assertTrue("page $page is one of the $count pages", page in 0 until count)
    var taps = 0
    while (pageDotsPosition().first != page && taps < count) {
        tapPageDot(shownPageDots().minBy { abs(it - page) }, settle)
        taps++
    }
    assertEquals("page after $taps taps on the dots", page, pageDotsPosition().first)
}

/**
 * Asserts no text overlaps the page dots: every text level with the dots' strip ends where the strip begins, and at
 * least [minGap] before the drawn dots. Returns how many texts were level with the strip, so a caller can check the
 * assertion had text to check; 0 when no dots are shown.
 */
internal fun ComposeTestRule.assertTextClearsPageDots(minGap: Dp = 15.dp): Int {
    val strip = onAllNodesWithTag(PAGE_DOTS_TAG).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return 0
    val dotsLeft = onAllNodes(isPageDot, useUnmergedTree = true).fetchSemanticsNodes().minOf { it.boundsInRoot.left }
    val gapPx = with(density) { minGap.toPx() }
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter { it.boundsInRoot.top < strip.bottom && it.boundsInRoot.bottom > strip.top && !it.boundsInRoot.isEmpty }
    texts.forEach { node ->
        val text = node.config[SemanticsProperties.Text].joinToString()
        val right = node.boundsInRoot.right
        assertTrue("\"$text\" ends at $right px, past the dots' strip at ${strip.left} px", right <= strip.left + 0.5f)
        assertTrue("\"$text\" ends ${dotsLeft - right} px before the dots, under $gapPx px", dotsLeft - right >= gapPx - 0.5f)
    }
    return texts.size
}
