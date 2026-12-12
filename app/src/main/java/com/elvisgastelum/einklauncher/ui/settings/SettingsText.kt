package com.elvisgastelum.einklauncher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.elvisgastelum.einklauncher.ui.components.TextAction
import com.elvisgastelum.einklauncher.ui.components.textActionSizePx
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.paging.PagedScreen
import com.elvisgastelum.einklauncher.ui.paging.pagedText
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/** Test tag of the area a settings page lays its rows out in; rows outside it are clipped. */
const val SETTINGS_ROWS_TAG = "settings_rows"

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

/**
 * A full-width settings row whose [label] wraps onto as many lines as it needs, so a name and its value
 * are never cut off. Tappable when [onClick] is set, inert otherwise. Its height is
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

/** Pixel height of [text] in [style] wrapped to [widthPx]. */
@Composable
private fun wrappedTextHeightPx(measurer: TextMeasurer, text: String, style: TextStyle, widthPx: Int): Int =
    measurer.measure(
        text = text,
        style = style,
        constraints = Constraints(maxWidth = widthPx.coerceAtLeast(0)),
        density = LocalDensity.current,
    ).size.height

/**
 * A section header: [header] in uppercase over the rows of its group. Its height is [settingsHeaderHeightPx], which
 * includes the M gap above it; without [gapAbove] it drops that gap and is shorter by it.
 */
@Composable
internal fun SettingsHeader(header: String, modifier: Modifier = Modifier, gapAbove: Boolean = true) {
    Text(
        text = header.uppercase(),
        style = EInkTheme.typography.sectionHeader,
        color = EInkTheme.colors.content,
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
            .padding(top = if (gapAbove) EInkTheme.spacing.M else EInkTheme.spacing.None, bottom = EInkTheme.spacing.XS),
    )
}

/** Pixel height [SettingsHeader] lays out for [header] in a row [widthPx] wide. */
@Composable
internal fun settingsHeaderHeightPx(measurer: TextMeasurer, header: String, widthPx: Int): Int {
    val textHeight = wrappedTextHeightPx(measurer, header.uppercase(), EInkTheme.typography.sectionHeader, widthPx)
    return with(LocalDensity.current) { EInkTheme.spacing.M.roundToPx() + textHeight + EInkTheme.spacing.XS.roundToPx() }
}

/**
 * A setting row: [name] with its [value] (when not null) below it, both wrapping and never cut off. Tappable when
 * [onClick] is set. Its height is [settingsNameValueRowHeightPx].
 */
@Composable
internal fun SettingsNameValueRow(name: String, value: String?, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = nameValueRowMinHeight(value))
            .then(if (onClick != null) Modifier.noMotionClickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = nameValueRowPadding(value)),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = name, style = EInkTheme.typography.settingName, color = EInkTheme.colors.content)
        if (value != null) Text(text = value, style = EInkTheme.typography.value, color = EInkTheme.colors.content)
    }
}

/**
 * The least height of a [SettingsNameValueRow]. A row with only its name, such as a section on the Settings screen,
 * follows the measured row pitch (1.3 x the name's size, never shorter than its line height); a row with a [value] below
 * is at least the touch target.
 */
@Composable
@ReadOnlyComposable
private fun nameValueRowMinHeight(value: String?): Dp =
    if (value == null) EInkTheme.rowPitch(EInkTheme.typography.settingName) else EInkTheme.sizes.MinTouchTarget

/**
 * The padding above and below a [SettingsNameValueRow]: for a row with only its name, what the pitch adds to one line,
 * so a name that wraps sits as far from its neighbours as one-line rows do, and it is 0 where the line height sets the
 * pitch; for a row with a [value], the S gap. Both scale with the text size.
 */
@Composable
@ReadOnlyComposable
private fun nameValueRowPadding(value: String?): Dp =
    if (value == null) EInkTheme.rowPadding(EInkTheme.typography.settingName) else EInkTheme.spacing.S

/**
 * Pixel height [SettingsNameValueRow] lays out in a row [widthPx] wide: both texts plus padding, at least
 * [nameValueRowMinHeight].
 */
@Composable
internal fun settingsNameValueRowHeightPx(measurer: TextMeasurer, name: String, value: String?, widthPx: Int): Int {
    val typography = EInkTheme.typography
    val textHeight = wrappedTextHeightPx(measurer, name, typography.settingName, widthPx) +
        (if (value != null) wrappedTextHeightPx(measurer, value, typography.value, widthPx) else 0)
    val minHeight = nameValueRowMinHeight(value)
    val padding = nameValueRowPadding(value)
    return with(LocalDensity.current) { maxOf(minHeight.roundToPx(), textHeight + 2 * padding.roundToPx()) }
}

/** A grey line of [text] that cannot be tapped. Its height is [settingsNoteRowHeightPx]. */
@Composable
internal fun SettingsNoteRow(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .padding(vertical = EInkTheme.spacing.S),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = text, style = EInkTheme.typography.value, color = EInkTheme.colors.divider)
    }
}

/** Pixel height [SettingsNoteRow] lays out for [text] in a row [widthPx] wide. */
@Composable
internal fun settingsNoteRowHeightPx(measurer: TextMeasurer, text: String, widthPx: Int): Int {
    val textHeight = wrappedTextHeightPx(measurer, text, EInkTheme.typography.value, widthPx)
    return with(LocalDensity.current) {
        maxOf(EInkTheme.sizes.MinTouchTarget.roundToPx(), textHeight + 2 * EInkTheme.spacing.S.roundToPx())
    }
}

/**
 * The flash-interval row: [name], then "−", [value] and "+" on one line below, left aligned. Each button is only
 * as wide as its text (at least the touch target). Its height is [settingsStepperRowHeightPx].
 */
@Composable
internal fun SettingsStepperRow(
    name: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            text = name,
            style = EInkTheme.typography.settingName,
            color = EInkTheme.colors.content,
            modifier = Modifier.padding(top = EInkTheme.spacing.S),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction(STEPPER_MINUS, onMinus, Modifier.semantics { contentDescription = "Fewer page turns" })
            Text(
                text = value,
                style = EInkTheme.typography.value,
                color = EInkTheme.colors.content,
                modifier = Modifier.weight(1f, fill = false),
            )
            TextAction(STEPPER_PLUS, onPlus, Modifier.semantics { contentDescription = "More page turns" })
        }
    }
}

private const val STEPPER_MINUS = "\u2212"
private const val STEPPER_PLUS = "+"

/** Pixel height [SettingsStepperRow] lays out in a row [widthPx] wide: top padding, the name, then the line of buttons and value. */
@Composable
internal fun settingsStepperRowHeightPx(measurer: TextMeasurer, name: String, value: String, widthPx: Int): Int {
    val minus = textActionSizePx(measurer, STEPPER_MINUS)
    val plus = textActionSizePx(measurer, STEPPER_PLUS)
    val typography = EInkTheme.typography
    val valueHeight = wrappedTextHeightPx(measurer, value, typography.value, widthPx - minus.width - plus.width)
    val lineHeight = maxOf(minus.height, plus.height, valueHeight)
    return with(LocalDensity.current) {
        EInkTheme.spacing.S.roundToPx() + wrappedTextHeightPx(measurer, name, typography.settingName, widthPx) + lineHeight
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
                    .padding(EInkTheme.sizes.Margin),
            ) {
                SettingsTopBar(title, exitLabel, onExit)
                status()
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .pagedText()
                        .testTag(SETTINGS_ROWS_TAG)
                        .onSizeChanged(onAreaSizeChanged),
                ) {
                    Column { rows(page) }
                }
            }
        }
    }
}
