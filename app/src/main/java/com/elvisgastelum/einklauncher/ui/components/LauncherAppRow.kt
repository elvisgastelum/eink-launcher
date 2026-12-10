package com.elvisgastelum.einklauncher.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.data.settings.AppRowLayout
import com.elvisgastelum.einklauncher.domain.monogram.monogram
import com.elvisgastelum.einklauncher.ui.nomotion.noMotionClickable
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

const val LAUNCHER_APP_ROW_MONOGRAM_TAG = "launcherAppRowMonogram"
const val LAUNCHER_APP_ROW_BADGE_TAG = "launcherAppRowBadge"

/**
 * One app as a single line shared by the home screen and the app list: tap opens it, long-press opens its
 * actions (only when [onLongClick] is set). No icon, ripple or press highlight. At least
 * [com.elvisgastelum.einklauncher.ui.theme.EInkSizes.MinTouchTarget] tall.
 *
 * [AppRowLayout.LEFT_WITH_CIRCLES] draws a hairline circle holding the app's monogram, then the label, left aligned.
 * [AppRowLayout.CENTERED] draws only the label, centred. The label is one line and ellipsized, never wrapped.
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
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .heightIn(min = EInkTheme.sizes.MinTouchTarget)
        .semantics { if (badgeDescription != null) stateDescription = badgeDescription }
        .noMotionClickable(
            role = Role.Button,
            onLongClickLabel = if (onLongClick != null) "Actions" else null,
            onLongClick = onLongClick,
            onClick = onClick,
        )
        .padding(vertical = EInkTheme.spacing.S)
    when (layout) {
        AppRowLayout.LEFT_WITH_CIRCLES -> Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
            val diameter = with(LocalDensity.current) { (EInkTheme.typography.label.lineHeight * 1.75f).toDp() }
            Box(
                Modifier
                    .testTag(LAUNCHER_APP_ROW_MONOGRAM_TAG)
                    .size(diameter)
                    .border(EInkTheme.sizes.Hairline, EInkTheme.colors.content, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                    Text(
                        text = monogram(label),
                        style = EInkTheme.typography.label.copy(fontWeight = FontWeight.Bold),
                        color = EInkTheme.colors.content,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.width(EInkTheme.spacing.M))
            Text(
                text = label,
                style = EInkTheme.typography.appRow,
                color = EInkTheme.colors.content,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badgeDescription != null) Badge()
        }

        AppRowLayout.CENTERED -> Row(
            rowModifier,
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = EInkTheme.typography.appRow,
                color = EInkTheme.colors.content,
                modifier = Modifier.weight(1f, fill = false),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badgeDescription != null) Badge()
        }
    }
}

@Composable
private fun Badge() {
    Text(
        text = "*",
        style = EInkTheme.typography.appRow,
        color = EInkTheme.colors.content,
        modifier = Modifier
            .padding(start = EInkTheme.spacing.XS)
            .testTag(LAUNCHER_APP_ROW_BADGE_TAG)
            .clearAndSetSemantics {},
    )
}
