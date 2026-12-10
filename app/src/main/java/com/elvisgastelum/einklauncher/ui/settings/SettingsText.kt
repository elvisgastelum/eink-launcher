package com.elvisgastelum.einklauncher.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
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
