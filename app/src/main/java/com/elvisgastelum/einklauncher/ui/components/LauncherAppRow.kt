package com.elvisgastelum.einklauncher.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

const val LAUNCHER_APP_ROW_BADGE_TAG = "launcherAppRowBadge"

/**
 * One app as a single line shared by the home screen and the app list: tap opens it, long-press opens its
 * actions (only when [onLongClick] is set). No icon, ripple or press highlight. At least
 * [com.elvisgastelum.einklauncher.ui.theme.EInkSizes.MinTouchTarget] tall.
 *
 * The row draws only the label: left aligned in [AppRowLayout.LEFT], centred in [AppRowLayout.CENTERED]. The label
 * is one line in [textStyle] (the app list role unless the caller passes another, such as home's favorites role),
 * ellipsized, never wrapped, with [verticalPadding] above and below it.
 *
 * With [fillWidth] (the default, as in the app list) the whole width taps the app. Without it (home's favorites) only
 * the label and its badge do: the target is as wide as they are, placed at the start or centre by [layout], and the
 * space beside it is left to the screen.
 *
 * A non-null [badgeDescription] shows an asterisk badge after the label; the badge is announced as the row's state
 * ([badgeDescription]) alongside the app name, never as "*".
 */
@Composable
fun LauncherAppRow(
    label: String,
    layout: AppRowLayout,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    badgeDescription: String? = null,
    textStyle: TextStyle = EInkTheme.typography.appRow,
    verticalPadding: Dp = EInkTheme.spacing.S,
    fillWidth: Boolean = true,
) {
    val centered = layout == AppRowLayout.CENTERED
    if (fillWidth) {
        AppRowTarget(label, centered, onClick, modifier.fillMaxWidth(), onLongClick, badgeDescription, textStyle, verticalPadding)
    } else {
        Box(modifier.fillMaxWidth(), contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart) {
            AppRowTarget(label, centered, onClick, Modifier, onLongClick, badgeDescription, textStyle, verticalPadding)
        }
    }
}

/** The tappable part of a row: the label and its badge, as wide as [modifier] lets it be. */
@Composable
private fun AppRowTarget(
    label: String,
    centered: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: (() -> Unit)?,
    badgeDescription: String?,
    textStyle: TextStyle,
    verticalPadding: Dp,
) {
    Row(
        modifier
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            .semantics { if (badgeDescription != null) stateDescription = badgeDescription }
            .noMotionClickable(
                role = Role.Button,
                onLongClickLabel = if (onLongClick != null) "Actions" else null,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(vertical = verticalPadding),
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = textStyle,
            color = EInkTheme.colors.content,
            modifier = Modifier.weight(1f, fill = false),
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (badgeDescription != null) Badge(textStyle)
    }
}

@Composable
private fun Badge(style: TextStyle) {
    Text(
        text = "*",
        style = style,
        color = EInkTheme.colors.content,
        modifier = Modifier
            .padding(start = EInkTheme.spacing.XS)
            .testTag(LAUNCHER_APP_ROW_BADGE_TAG)
            .clearAndSetSemantics {},
    )
}
