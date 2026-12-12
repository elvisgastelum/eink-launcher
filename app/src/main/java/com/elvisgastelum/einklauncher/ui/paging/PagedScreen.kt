package com.elvisgastelum.einklauncher.ui.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einklauncher.domain.paging.Paging
import com.elvisgastelum.einklauncher.ui.gestures.launcherGestures
import com.elvisgastelum.einklauncher.ui.haptics.rememberPageTick
import com.elvisgastelum.einklauncher.ui.theme.EInkSizes
import com.elvisgastelum.einklauncher.ui.theme.EInkSpacing

/**
 * A screen of [pageCount] pages showing [content] for [currentPage] with [PageDots] at the end edge: the right edge,
 * or the left in a right-to-left language.
 * State is hoisted: [onPageChange] is called once per real change. Page turns go through the
 * `launcherGestures` arbiter, which asks `resolveSwipe` what each swipe means on the screen: swipe up is
 * the next page and swipe down the previous one, never past either end. A tap on the dots opens the next
 * page, and on the last page the first. A long-press on empty space runs [onLongPress] when it is not null,
 * else the screen's own long-press or Settings, as `launcherGestures` resolves it.
 *
 * Each page change the user makes this way gives one haptic tick ([rememberPageTick]) once the screen shows another
 * page. A swipe past either end asks for nothing, a page the caller refuses (home while a favorite is moving) does not
 * tick, and neither does a page the screen moves to by itself (the caller's own changes, a clamp), which never comes
 * through here.
 *
 * The content always fills the whole screen, with one page or several. The dots' strip is drawn over its
 * end edge, centred on its height; the dots add no insets of their own: the app shell keeps every screen
 * inside the safe area, so they sit at its edge. The content marks its paged text with [pagedText],
 * which ends that text where the strip begins. The dots then stay level with that text: when the group,
 * centred on the screen, would reach above or below it (a title bar, the buttons under a list), a window
 * around the current page is shown instead, so the strip never covers them.
 */
@Composable
fun PagedScreen(
    pageCount: Int,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    content: @Composable BoxScope.(page: Int) -> Unit,
) {
    val page = Paging.clampPage(currentPage, pageCount)
    val turnTo = rememberPageTurn(page, onPageChange)
    Layout(
        contents = listOf(
            { Box(Modifier.fillMaxSize()) { content(page) } },
            { if (pageCount > 1) PageDots(page, pageCount, onPageSelected = turnTo) },
        ),
        modifier = modifier
            .fillMaxSize()
            .testTag("pagedScreen")
            .launcherGestures(
                onNextPage = { if (page < pageCount - 1) turnTo(page + 1) },
                onPreviousPage = { if (page > 0) turnTo(page - 1) },
                onLongPress = onLongPress,
                isFirstPage = { page == 0 },
            ),
    ) { (contentMeasurables, dotsMeasurables), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val content = contentMeasurables.map { it.measure(constraints) }
        val dotsHeight = dotsHeight(content.firstOrNull(), height, EInkSizes.MinTouchTarget.roundToPx())
        val dots = dotsMeasurables.map { it.measure(Constraints(maxWidth = width, maxHeight = dotsHeight)) }
        layout(width, height) {
            content.forEach { it.placeRelative(0, 0) }
            // Placed last, so the strip is drawn over the content and takes the taps that land on it. At the end
            // edge, like the text's end inset: the left edge in a right-to-left language.
            dots.forEach { it.placeRelative(width - it.width, (height - it.height) / 2) }
        }
    }
}

/**
 * Turns from [page] to another page the user chose: asks [onPageChange] for it, and gives one page tick in the next
 * composition when the screen then shows a page other than [page]. Waiting for that composition is what keeps a refused
 * page silent; the request is cleared in the same composition, so it can never tick later for a page the screen moves to
 * by itself.
 */
@Composable
private fun rememberPageTurn(page: Int, onPageChange: (Int) -> Unit): (Int) -> Unit {
    val tick = rememberPageTick()
    // The page the user turned from, until the next composition shows whether the screen left it.
    var turnedFrom by remember { mutableStateOf<Int?>(null) }
    val from = turnedFrom
    SideEffect {
        if (from != null) {
            if (page != from) tick()
            turnedFrom = null
        }
    }
    return { target ->
        if (target != page) {
            turnedFrom = page
            onPageChange(target)
        }
    }
}

/**
 * Marks [PagedScreen] content as its paged text, for a text area inside the screen's side margin
 * (`EInkTheme.spacing.M`): it ends the area [PagedTextEndInset] earlier, 48 dp from the screen's end edge where the
 * page dots' strip begins, and keeps the dots level with the area.
 */
fun Modifier.pagedText(): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(
            placeable.width,
            placeable.height,
            mapOf(PagedTextTop to 0, PagedTextBottom to placeable.height),
        ) { placeable.place(0, 0) }
    }
    .padding(end = PagedTextEndInset)

/**
 * How much [pagedText] narrows a text area that sits inside the screen's side margin: the page dots' strip, as wide as
 * the touch minimum, less that margin (48 - 16 = 32 dp).
 */
val PagedTextEndInset: Dp = EInkSizes.MinTouchTarget - EInkSpacing.M

/** The top and bottom of the content's paged text, from [pagedText]; several areas give the highest top and lowest bottom. */
private val PagedTextTop = HorizontalAlignmentLine { a, b -> minOf(a, b) }
private val PagedTextBottom = HorizontalAlignmentLine { a, b -> maxOf(a, b) }

/**
 * The height the dots may take in a screen [height] px tall: all of it, or, when the content marks its paged text, as
 * much as stays level with that text while the dots are centred on the screen, but never less than the strip's
 * [minimum] (the touch minimum), so a short text area still gets a strip that can be tapped.
 */
private fun dotsHeight(content: Placeable?, height: Int, minimum: Int): Int {
    val top = content?.get(PagedTextTop) ?: AlignmentLine.Unspecified
    val bottom = content?.get(PagedTextBottom) ?: AlignmentLine.Unspecified
    if (top == AlignmentLine.Unspecified || bottom == AlignmentLine.Unspecified) return height
    val centre = height / 2
    return (2 * minOf(centre - top, bottom - centre)).coerceIn(minOf(minimum, height), height)
}
