package com.elvisgastelum.einklauncher.ui.settings

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp

/** Shared paging helpers for the settings screens, which page by swipe and page dots (no Previous/Next). */

private const val PAGED_SCREEN_TAG = "pagedScreen"
private const val PAGE_DOT_PREFIX = "pageDot:"
private val PAGE_DESCRIPTION = Regex("""Page (\d+) of (\d+)""")
private const val PAGE_GUARD = 60

private val selectedDot = SemanticsMatcher("selected page dot") { node ->
    node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(PAGE_DOT_PREFIX) == true &&
        node.config.getOrNull(SemanticsProperties.Selected) == true
}

/** The current page (0-based) and the page count, read from the selected dot; (0, 1) when there are no dots. */
internal fun ComposeTestRule.pagePosition(): Pair<Int, Int> {
    val dot = onAllNodes(selectedDot).fetchSemanticsNodes().firstOrNull() ?: return 0 to 1
    val description = dot.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull().orEmpty()
    val match = PAGE_DESCRIPTION.find(description) ?: return 0 to 1
    return (match.groupValues[1].toInt() - 1) to match.groupValues[2].toInt()
}

/** Swipes up on the paged screen (next page), then runs [settle]. */
internal fun ComposeTestRule.swipeToNextPage(settle: () -> Unit) {
    onNodeWithTag(PAGED_SCREEN_TAG).performTouchInput { swipeUp() }
    settle()
}

/** Swipes down on the paged screen (previous page), then runs [settle]. */
internal fun ComposeTestRule.swipeToPreviousPage(settle: () -> Unit) {
    onNodeWithTag(PAGED_SCREEN_TAG).performTouchInput { swipeDown() }
    settle()
}

/** Swipes down until the first page is shown. */
internal fun ComposeTestRule.toFirstPage(settle: () -> Unit) {
    var guard = 0
    while (pagePosition().first > 0 && guard++ < PAGE_GUARD) swipeToPreviousPage(settle)
}

/** Goes to the first page, then swipes up until [shown] holds or the last page is reached. */
internal fun ComposeTestRule.revealOnPagedScreen(settle: () -> Unit, shown: () -> Boolean) {
    toFirstPage(settle)
    var guard = 0
    while (!shown()) {
        val (page, count) = pagePosition()
        if (page >= count - 1 || guard++ >= PAGE_GUARD) break
        swipeToNextPage(settle)
    }
}
