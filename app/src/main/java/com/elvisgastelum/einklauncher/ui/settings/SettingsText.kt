package com.elvisgastelum.einklauncher.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.ui.components.AppRow
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.nomotion.systemBarsAndImeFinalPadding
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Screen title shared by the settings screens. */
@Composable
internal fun SettingsTitle(text: String) {
    Text(text = text, style = EInkTheme.typography.title, color = EInkTheme.colors.content)
}

/** Body-sized status line shared by the settings screens. */
@Composable
internal fun SettingsStatus(text: String) {
    Text(
        text = text,
        style = EInkTheme.typography.body,
        color = EInkTheme.colors.content,
        modifier = Modifier.padding(vertical = EInkTheme.spacing.S),
    )
}

/** An inert, non-clickable row the height of an AppRow, for paging controls with nowhere to go. */
@Composable
internal fun SettingsDisabledRow(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .padding(vertical = EInkTheme.spacing.S),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            style = EInkTheme.typography.title,
            color = EInkTheme.colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * A full-width settings row whose [label] wraps onto as many lines as it needs, so a name and its value
 * are never cut off. Tappable like an AppRow when [onClick] is set, inert otherwise. Its height is
 * [settingsWrappedRowHeightPx], which the paging uses.
 */
@Composable
internal fun SettingsWrappedRow(label: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .then(if (onClick != null) Modifier.noMotionClickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = EInkTheme.spacing.S),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = label, style = EInkTheme.typography.title, color = EInkTheme.colors.content)
    }
}

/** Pixel height [SettingsWrappedRow] lays out for [label] in a row [widthPx] wide: its wrapped text plus padding, at least the touch target. */
@Composable
internal fun settingsWrappedRowHeightPx(measurer: TextMeasurer, label: String, widthPx: Int): Int {
    val density = LocalDensity.current
    val textHeight = measurer.measure(
        text = label,
        style = EInkTheme.typography.title,
        constraints = Constraints(maxWidth = widthPx.coerceAtLeast(0)),
        density = density,
    ).size.height
    return with(density) {
        maxOf(EInkTheme.sizes.MinTouchTarget.roundToPx(), textHeight + 2 * EInkTheme.spacing.S.roundToPx())
    }
}

/**
 * Pixel width [TextAction] lays out for [text]: its uppercase label on one line in the action style plus
 * horizontal padding on both sides, at least the touch target. Keep in step with TextAction's layout.
 */
@Composable
internal fun settingsTextActionWidthPx(measurer: TextMeasurer, text: String): Int {
    val density = LocalDensity.current
    val textWidth = measurer.measure(
        text = text.uppercase(),
        style = EInkTheme.typography.action,
        maxLines = 1,
        softWrap = false,
        density = density,
    ).size.width
    return with(density) {
        maxOf(EInkTheme.sizes.MinTouchTarget.roundToPx(), textWidth + 2 * EInkTheme.spacing.S.roundToPx())
    }
}

/**
 * Splits rows of [heightsPx] into pages that each fit [areaHeightPx], in order. A row taller than the
 * area (only on a screen too short for one wrapped row) still gets a page of its own, so paging always
 * reaches every row.
 */
internal fun settingsPages(heightsPx: List<Int>, areaHeightPx: Int): List<List<Int>> {
    val pages = mutableListOf<List<Int>>()
    var page = mutableListOf<Int>()
    var used = 0
    heightsPx.forEachIndexed { index, height ->
        if (page.isNotEmpty() && used + height > areaHeightPx) {
            pages += page
            page = mutableListOf()
            used = 0
        }
        page += index
        used += height
    }
    if (page.isNotEmpty()) pages += page
    return pages
}

/**
 * The paging and exit controls at the top of a settings screen: "Previous" and "Next" when there is more
 * than one page (inert at either end), then [exitLabel]. They share one line when every label fits its
 * share of the width on a single line, otherwise each takes a full-width line, so no label is ever cut off.
 */
@Composable
internal fun SettingsHeader(
    pageCount: Int,
    current: Int,
    onPageChange: (Int) -> Unit,
    exitLabel: String,
    onExit: () -> Unit,
) {
    val labels = if (pageCount > 1) listOf("Previous", "Next", exitLabel) else listOf(exitLabel)
    val measurer = rememberTextMeasurer()
    val style = EInkTheme.typography.title
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slotPx = constraints.maxWidth / labels.size
        val oneLine = labels.all { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= slotPx }
        val controls: @Composable (Modifier) -> Unit = { slot ->
            if (pageCount > 1) {
                if (current > 0) {
                    AppRow(label = "Previous", onClick = { onPageChange(current - 1) }, modifier = slot)
                } else {
                    SettingsDisabledRow("Previous", slot)
                }
                if (current < pageCount - 1) {
                    AppRow(label = "Next", onClick = { onPageChange(current + 1) }, modifier = slot)
                } else {
                    SettingsDisabledRow("Next", slot)
                }
            }
            AppRow(label = exitLabel, onClick = onExit, modifier = slot)
        }
        if (oneLine) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { controls(Modifier.weight(1f)) }
        } else {
            Column(Modifier.fillMaxWidth()) { controls(Modifier.fillMaxWidth()) }
        }
    }
}

/**
 * The top bar of a settings screen: [title] (wrapping, never ellipsized) with the [exitLabel] text action
 * at the end, which calls [onExit].
 */
@Composable
internal fun SettingsTopBar(title: String, exitLabel: String, onExit: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SettingsTitle(title) }
        TextAction(text = exitLabel, onClick = onExit)
    }
}

/**
 * The shared look of paged settings screens: a [SettingsTopBar], an optional [status], and the [rows] of the
 * current page, paged by swipe up/down and page dots (the gestures cover the whole screen). The caller
 * measures the row area through [onAreaSizeChanged] and computes [pageCount] from it.
 */
@Composable
internal fun SettingsPagedLayout(
    title: String,
    exitLabel: String,
    onExit: () -> Unit,
    pageCount: Int,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    onAreaSizeChanged: (IntSize) -> Unit,
    modifier: Modifier = Modifier,
    status: @Composable ColumnScope.() -> Unit = {},
    rows: @Composable ColumnScope.(page: Int) -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        PagedScreen(pageCount, currentPage, onPageChange) { page ->
            Column(
                Modifier
                    .fillMaxSize()
                    .systemBarsAndImeFinalPadding()
                    .padding(EInkTheme.spacing.M),
            ) {
                SettingsTopBar(title, exitLabel, onExit)
                status()
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .onSizeChanged(onAreaSizeChanged),
                ) {
                    Column { rows(page) }
                }
            }
        }
    }
}
