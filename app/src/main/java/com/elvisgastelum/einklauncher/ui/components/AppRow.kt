package com.elvisgastelum.einklauncher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.elvisgastelum.einklauncher.ui.theme.EInkTheme

/**
 * One app as a single line of text: tap opens it, long-press opens its actions. No icon, ripple
 * or press highlight. At least [com.elvisgastelum.einklauncher.ui.theme.EInkSizes.MinTouchTarget] tall.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = EInkTheme.sizes.MinTouchTarget)
            // No interaction source and no indication: nothing animates on press.
            .combinedClickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onLongClick = onLongClick,
                onClick = onClick,
            )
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
